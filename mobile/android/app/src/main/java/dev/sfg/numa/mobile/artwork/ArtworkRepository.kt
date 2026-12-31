/*
 * Copyright (C) 2026 SFG545
 *
 * This file is part of Numa.
 *
 * Numa is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option) any
 * later version.
 *
 * Numa is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR
 * A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Numa. If not, see <https://www.gnu.org/licenses/>.
 */

package dev.sfg.numa.mobile.artwork

import dev.sfg.numa.mobile.network.awaitResponse
import kotlinx.coroutines.CancellationException

import android.util.Log
import dev.sfg.numa.mobile.model.BrowseDetail
import dev.sfg.numa.mobile.model.ArtworkSource
import dev.sfg.numa.mobile.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class TrackArtwork(
    val trackId: String,
    val staticUrl: String = "",
    val videoUrl: String = "",
    val videoUrlVertical: String = "",
    val resolving: Boolean = false,
) {
    val preferredVideoUrl: String get() = videoUrlVertical.ifBlank { videoUrl }
}

/**
 * Native port of Numa desktop's ordered animated-artwork provider chain.
 *
 * Responses are accepted only when their title/artist/album identify the active
 * track. Provider errors are isolated so ordinary catalog artwork always wins
 * as a safe fallback. HLS URLs stay remote and are consumed by Media3 directly.
 */
class ArtworkRepository(
    http: OkHttpClient,
    private val spotifyCanvas: dev.sfg.numa.mobile.spotify.SpotifyCanvasRepository? = null,
    private val validatedConnection: () -> Long? = { 0L },
    private val sourceOrder: () -> List<ArtworkSource> = { ArtworkSource.entries },
) {
    private val client: OkHttpClient = http.newBuilder()
        // The lookup only upgrades artwork after the fact, so it can afford to wait
        // for a cold provider instead of falling back to the song's video thumbnail.
        // fetch() blocks on an OkHttp call, so these, not any coroutine timeout, are what
        // actually bound a slow provider. The still cover is already on screen while we wait.
        .callTimeout(2_500, java.util.concurrent.TimeUnit.MILLISECONDS)
        .connectTimeout(2_000, java.util.concurrent.TimeUnit.MILLISECONDS)
        .readTimeout(2_000, java.util.concurrent.TimeUnit.MILLISECONDS)
        .build()

    private data class Provider(val id: String, val baseUrl: String)
    private data class CachedArtwork(val result: TrackArtwork?, val connection: Long)
    private val cache = artworkCache<CachedArtwork>()
    private val staticCoverCache = artworkCache<List<String>>()

    /** Null means the providers have not resolved this track yet. */
    fun cachedMotionArtwork(track: Track): Boolean? {
        val key = cacheKey(track, orderedSources())
        return synchronized(cache) {
            cache[key]?.takeIf { it.result.hasMotion() || it.connection == validatedConnection() }
                ?.let { it.result.hasMotion() }
        }
    }

    suspend fun artwork(track: Track): TrackArtwork? = withContext(Dispatchers.IO) {
        if (track.title.isBlank() || track.artist.isBlank()) return@withContext null
        val order = orderedSources()
        val key = cacheKey(track, order)
        if (key.startsWith("::")) return@withContext null
        val connection = validatedConnection()
        synchronized(cache) {
            cache[key]?.takeIf { it.result.hasMotion() || it.connection == connection }?.let {
                return@withContext it.result?.copy(trackId = track.id)
            }
        }
        if (connection == null) return@withContext null
        val resolved = orderedArtwork(track, order)
        synchronized(cache) {
            if (resolved.hasMotion() || (validatedConnection() == connection && !cache[key]?.result.hasMotion())) {
                cache[key] = CachedArtwork(resolved, connection)
            }
        }
        resolved
    }

    suspend fun staticCoverUrls(track: Track): List<String> = withContext(Dispatchers.IO) {
        if (track.title.isBlank() || track.artist.isBlank()) return@withContext emptyList()
        // Spotify Canvas provides motion only. Keep every still cover in preference order
        // so callers can try the next one if the preferred image fails to load.
        val order = orderedSources().filter(providers::containsKey)
        val key = cacheKey(track, order)
        if (key.startsWith("::")) return@withContext emptyList()
        synchronized(staticCoverCache) { staticCoverCache[key]?.let { return@withContext it } }
        val covers = coroutineScope {
            order.map { source -> async { fetch(providers.getValue(source), track)?.staticUrl } }
                .mapNotNull { it.await()?.takeIf(String::isNotBlank) }
                .distinct()
        }
        if (covers.isNotEmpty()) synchronized(staticCoverCache) { staticCoverCache[key] = covers }
        covers
    }

    private fun orderedSources(): List<ArtworkSource> = (sourceOrder() + ArtworkSource.entries).distinct()

    private fun cacheKey(track: Track, order: List<ArtworkSource>): String =
        "${normalize(track.title)}::${normalize(track.artist)}::${normalize(track.album)}::${order.joinToString()}"

    private fun <T> artworkCache() = object : LinkedHashMap<String, T>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>?): Boolean = size > 128
    }

    private suspend fun orderedArtwork(track: Track, order: List<ArtworkSource>): TrackArtwork? = coroutineScope {
        val attempts = order.associateWith { source ->
            async {
                if (source == ArtworkSource.SPOTIFY) {
                    // Canvas carries Spotify's id; consumers match the playing YouTube id.
                    runCatching { spotifyCanvas?.getCanvas(track.title, track.artist) }.getOrNull()
                        ?.copy(trackId = track.id)
                } else {
                    providers.getValue(source).let { fetch(it, track) }
                }
            }
        }
        var still: TrackArtwork? = null
        for (source in order) {
            val candidate = attempts.getValue(source).await()
            if (candidate.hasMotion()) {
                attempts.values.forEach { it.cancel() }
                return@coroutineScope candidate
            }
            if (still == null) still = candidate
        }
        still
    }

    suspend fun artwork(detail: BrowseDetail): TrackArtwork? = withContext(Dispatchers.IO) {
        if (detail.title.isBlank()) return@withContext null
        // detail.subtitle is the descriptive line ("Album", "Playlist"), not the performer, so
        // querying with it missed every time and cost the full timeout on the slow providers.
        val artist = detail.artist.takeIf { it.isNotBlank() }
            ?: detail.tracks.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty()

        val albumQuery = Track(
            id = detail.id,
            title = detail.title,
            artist = artist,
            album = detail.title,
        )
        val titleTrack = detail.tracks.firstOrNull { it.title.equals(detail.title, ignoreCase = true) }
            ?: detail.tracks.firstOrNull()

        // Both lookups start together, but the album answer is taken as soon as it has motion;
        // waiting on the fallback as well meant a hung second request cost the whole read timeout
        // even when the album query had already succeeded.
        coroutineScope {
            val albumArt = async { artwork(albumQuery) }
            val fallback = async {
                titleTrack?.let { artwork(it.copy(album = it.album.ifBlank { detail.title })) }
            }

            val direct = albumArt.await()
            if (direct.hasMotion()) {
                fallback.cancel()
                direct
            } else {
                val trackArt = fallback.await()
                if (trackArt.hasMotion()) trackArt!!.copy(trackId = detail.id) else direct
            }
        }
    }

    private fun TrackArtwork?.hasMotion(): Boolean =
        this != null && (videoUrl.isNotBlank() || videoUrlVertical.isNotBlank())

    private suspend fun fetch(provider: Provider, track: Track): TrackArtwork? = runCatching {
        val url = providerUrl(provider, track) ?: return null
        client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).awaitResponse().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body.string()
            val root = runCatching { JSONObject(text) }.getOrElse {
                val values = JSONArray(text)
                values.optJSONObject(0) ?: return null
            }
            val artwork = normalizeResponse(provider.id, root, track) ?: return null
            if (provider.id == "boidu" && !verifyBoiduAlbum(root.cleanString("albumId"), track.album)) {
                return null
            }
            artwork
        }
    }.onFailure {
        if (it is CancellationException) throw it
        Log.w(TAG, "Artwork provider ${provider.id} failed", it)
    }.getOrNull()

    /** Boidu searches by song; Apple identifies the album behind its numeric albumId. */
    private suspend fun verifyBoiduAlbum(albumId: String, expectedAlbum: String): Boolean {
        if (albumId.isBlank() || expectedAlbum.isBlank()) return true
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", albumId)
            .build()
        return runCatching {
            client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).awaitResponse().use { response ->
                if (!response.isSuccessful) return@use true
                val collection = JSONObject(response.body.string())
                    .optJSONArray("results")?.optJSONObject(0)?.cleanString("collectionName").orEmpty()
                // An unavailable lookup cannot prove a mismatch; keep the song-keyed result.
                collection.isBlank() || editionlessMatch(collection, expectedAlbum)
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(true)
    }

    private fun providerUrl(provider: Provider, track: Track): okhttp3.HttpUrl? {
        val base = provider.baseUrl.toHttpUrl().newBuilder()
        return when (provider.id) {
            "m8tec" -> {
                if (track.album.isBlank()) return null
                base.addPathSegments("api/v1/artwork/search")
                    .addQueryParameter("artist", track.artist)
                    .addQueryParameter("album", track.album)
                    .apply {
                        if (track.title.isNotBlank()) addQueryParameter("title", track.title)
                    }
                    .build()
            }
            else -> base
                .addQueryParameter("s", track.title)
                .addQueryParameter("a", track.artist)
                .build()
        }
    }

    internal fun normalizeResponse(providerId: String, root: JSONObject, track: Track): TrackArtwork? {
        if (root.has("error")) return null
        val accepted = if (providerId == "m8tec") {
            looseMatch(root.cleanString("artist"), track.artist) &&
                editionlessMatch(root.cleanString("album"), track.album)
        } else {
            (editionlessMatch(root.cleanString("name"), track.title) ||
                (track.album.isNotBlank() && editionlessMatch(root.cleanString("name"), track.album))) &&
                looseMatch(root.cleanString("artist"), track.artist)
        }
        if (!accepted) return null
        val staticUrl = root.cleanString("static")
        val videoUrl = if (providerId == "m8tec") {
            root.cleanString("url").ifBlank { root.cleanString("animated") }
        } else {
            root.cleanString("animated").ifBlank { root.cleanString("videoUrl") }.ifBlank { root.cleanString("url") }
        }
        val videoUrlVertical = if (providerId == "m8tec") {
            root.cleanString("url_tall").ifBlank { root.cleanString("animatedVertical") }
        } else {
            root.cleanString("animatedVertical").ifBlank { root.cleanString("videoUrlVertical") }.ifBlank { root.cleanString("url_tall") }
        }
        if (staticUrl.isBlank() && videoUrl.isBlank() && videoUrlVertical.isBlank()) return null
        return TrackArtwork(track.id, staticUrl, videoUrl, videoUrlVertical)
    }

    private fun JSONObject.cleanString(key: String): String {
        if (isNull(key)) return ""
        val value = optString(key).trim()
        return if (value.equals("null", ignoreCase = true)) "" else value
    }

    private fun editionlessMatch(left: String, right: String): Boolean {
        fun stripEdition(value: String): String {
            val stripped = normalize(value.replace(BRACKETED, "").replace(EDITION_SUFFIX, ""))
            // A bracket-only title still needs a name to compare. (Untitled) is trying its best.
            return stripped.ifBlank { normalize(value) }
        }
        val normalized = stripEdition(left)
        return normalized.isNotBlank() && normalized == stripEdition(right)
    }

    private fun looseMatch(left: String, right: String): Boolean {
        val first = normalize(left)
        val second = normalize(right)
        return first.isNotBlank() && second.isNotBlank() &&
            (first == second || first.contains(second) || second.contains(first))
    }

    private fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace("&", " and ")
        .replace(NON_ALPHANUMERIC, " ")
        .trim()
        .replace(MULTIPLE_SPACES, " ")

    private companion object {
        val providers = mapOf(
            ArtworkSource.M8TEC to Provider("m8tec", "https://artwork.m8tec.top/"),
            ArtworkSource.BOIDU to Provider("boidu", "https://artwork.boidu.dev/"),
        )
        val NON_ALPHANUMERIC = Regex("[^\\p{L}\\p{N}\\s]+")
        val MULTIPLE_SPACES = Regex("\\s+")
        val BRACKETED = Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]")
        val EDITION_SUFFIX = Regex(
            "\\s+-\\s+[^-]*\\b(single|ep|deluxe|edition|version|remaster(ed)?|expanded|anniversary|bonus)\\b.*$",
            RegexOption.IGNORE_CASE,
        )
        const val USER_AGENT = "Numa Android/2.0"
        const val TAG = "ArtworkRepository"
    }
}

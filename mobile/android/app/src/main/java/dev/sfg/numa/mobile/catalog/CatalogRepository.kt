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

package dev.sfg.numa.mobile.catalog

import dev.sfg.numa.mobile.auth.YouTubeSessionProvider
import dev.sfg.numa.mobile.model.Artist
import dev.sfg.numa.mobile.model.BrowseDetail
import dev.sfg.numa.mobile.model.CatalogItem
import dev.sfg.numa.mobile.model.CatalogKind
import dev.sfg.numa.mobile.model.CatalogSection
import dev.sfg.numa.mobile.model.HomeFeed
import dev.sfg.numa.mobile.model.SearchResults
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.youtube.YouTubeProvider
import dev.sfg.numa.mobile.youtube.mapObjects
import dev.sfg.numa.mobile.youtube.providerDetail
import dev.sfg.numa.mobile.youtube.providerItem
import dev.sfg.numa.mobile.youtube.providerJson
import dev.sfg.numa.mobile.youtube.providerSearch
import dev.sfg.numa.mobile.youtube.providerSections
import dev.sfg.numa.mobile.youtube.providerTrack
import dev.sfg.numa.mobile.youtube.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.last
import org.json.JSONObject

/** The desktop YouTube provider's catalog, mapped onto app models for state holders. */
class CatalogRepository(
    private val provider: YouTubeProvider,
    private val sessions: YouTubeSessionProvider,
) {
    private fun payload() = JSONObject().put("session", sessions.session().providerJson())

    suspend fun home(): HomeFeed = withContext(Dispatchers.Default) {
        val result = provider.invoke("catalog.home", payload())
        HomeFeed(
            sections = result.optJSONArray("sections").providerSections("home"),
            artists = result.optJSONArray("artists").mapObjects { it.providerItem() }
                .filterIsInstance<CatalogItem.Performer>().map { it.artist },
        )
    }

    /** [filter] is one of all, songs, videos, albums, artists or playlists. */
    suspend fun search(query: String, filter: String = "all", guest: Boolean = false): SearchResults = withContext(Dispatchers.Default) {
        if (query.isBlank()) return@withContext SearchResults()
        val request = payload().put("query", query.trim()).put("filter", filter)
        // Guest searches stay out of the account's YouTube search history.
        if (guest) request.put("guest", true)
        provider.invoke("catalog.search", request).providerSearch()
    }

    suspend fun browse(id: String): BrowseDetail = browsePages(id).last()

    private val artistSearchCache = android.util.LruCache<String, Artist>(64)
    private val artistSearchGate = kotlinx.coroutines.sync.Semaphore(2)

    internal suspend fun findArtist(credit: Artist): Artist? {
        val name = credit.name.trim()
        if (name.isEmpty()) return null
        val key = "${credit.id}:${name.lowercase(java.util.Locale.ROOT)}"
        artistSearchCache.get(key)?.let { return it }
        return artistSearchGate.withPermit {
            artistSearchCache.get(key)?.let { return@withPermit it }
            val matches = kotlinx.coroutines.withTimeoutOrNull(5_000) {
                search(name, "artists", guest = true).artists.filter { it.name.trim().equals(name, ignoreCase = true) }
            }.orEmpty()
            val match = matches.firstOrNull { it.id == credit.id } ?: matches.singleOrNull()
            match?.also { artistSearchCache.put(key, it) }
        }
    }

    internal suspend fun artistBrowseId(credit: Artist): String =
        if (kindOf(credit.id) == CatalogKind.ARTIST) credit.id else try {
            findArtist(credit)?.id.orEmpty()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ""
        }

    private val artistArtworkCache = android.util.LruCache<String, String>(64)

    internal suspend fun artistArtwork(credit: Artist): String {
        val id = credit.id
        if (kindOf(id) != CatalogKind.ARTIST) return ""
        val key = "$id:${credit.name.trim().lowercase(java.util.Locale.ROOT)}"
        artistArtworkCache.get(key)?.let { return it }
        val result = kotlinx.coroutines.withTimeoutOrNull(5_000) {
            provider.invoke("catalog.artist", payload().put("browseId", id))
        } ?: return ""
        if (!result.text("title").equals(credit.name.trim(), ignoreCase = true)) return ""
        val artwork = result.text("thumbnail")
        if (artwork.isBlank()) return ""

        // A Topic page can use the cover of one of its releases as the header image.
        fun JSONObject.artworkKey() = text("thumbnail").substringBefore('?').substringBeforeLast('=')
        val releases = result.optJSONArray("sections").mapObjects { it }
            .flatMap { section -> section.optJSONArray("items").mapObjects { it } }
        val tracks = result.optJSONArray("tracks").mapObjects { it }
        if ((tracks.asSequence() + releases.asSequence()).any { it.artworkKey() == result.artworkKey() }) return ""
        artistArtworkCache.put(key, artwork)
        return artwork
    }

    /** A collection as it fills in: the first page at once, then a fuller copy per continuation. */
    fun browsePages(id: String): Flow<BrowseDetail> = flow {
        val browseId = defaultPlaylistBrowseId(id.substringBefore(":"))
        val params = id.substringAfter(":", "")
        when (val kind = kindOf(browseId)) {
            CatalogKind.ALBUM, CatalogKind.ARTIST -> {
                val method = if (kind == CatalogKind.ALBUM) "catalog.album" else "catalog.artist"
                emit(provider.invoke(method, payload().put("browseId", browseId)).providerDetail(id, kind))
            }
            CatalogKind.PLAYLIST -> if (params.isEmpty() && isPlaylist(browseId)) {
                emitAll(playlistPages(id, browseId))
            } else {
                val page = provider.invoke("catalog.browse", payload().put("browseId", browseId).put("params", params))
                emit(page.providerDetail(id, CatalogKind.PLAYLIST))
            }
            CatalogKind.TRACK -> error("Tracks are not browsable")
        }
    }.flowOn(Dispatchers.Default).buffer(0)

    private fun playlistPages(id: String, browseId: String): Flow<BrowseDetail> = flow {
        val first = provider.invoke("catalog.playlist", payload().put("browseId", browseId))
        val detail = first.providerDetail(id, CatalogKind.PLAYLIST)
        emit(detail)
        val tracks = detail.tracks.toMutableList()
        var continuation = first.text("continuation")
        var pages = 0
        val budget = pageBudget(browseId)
        while (continuation.isNotEmpty() && pages < budget) {
            // A failed page is not worth losing the rows already shown.
            val page = runCatching {
                provider.invoke("catalog.playlist.more", payload()
                    .put("continuation", continuation).put("startIndex", tracks.size))
            }.getOrNull() ?: break
            page.optJSONArray("tracks").mapObjects { it.providerTrack() }
                .mapTo(tracks) { if (it.artworkUrl.isEmpty()) it.copy(artworkUrl = detail.artworkUrl) else it }
            emit(detail.copy(tracks = tracks.toList()))
            val next = page.text("continuation")
            if (next == continuation) break
            continuation = next
            pages++
        }
    }

    /** Radio continuation for a seed track, used to keep the queue from running dry. */
    suspend fun upNext(videoId: String): List<Track> {
        if (videoId.isBlank()) return emptyList()
        return provider.invokeArray("catalog.upNext", payload().put("videoId", videoId))
            .mapObjects { it.providerTrack() }
    }

    /** Repairs artist credits missing from old or restored queue entries. */
    suspend fun trackArtists(videoId: String): List<Artist> {
        if (videoId.isBlank()) return emptyList()
        return provider.invoke("catalog.track", payload().put("videoId", videoId)).providerTrack()?.artists.orEmpty()
    }

    private val trackCoverCache = android.util.LruCache<String, String>(128)

    /** Look up the exact song when saved artwork and the thumbnail CDN cannot supply a cover. */
    suspend fun trackCover(videoId: String): String {
        if (videoId.isBlank()) return ""
        trackCoverCache.get(videoId)?.let { return it }
        val cover = provider.invoke("catalog.track", payload().put("videoId", videoId))
            .providerTrack()?.artworkUrl.orEmpty()
        trackCoverCache.put(videoId, cover)
        return cover
    }

    suspend fun setArtistSubscription(channelId: String, subscribed: Boolean) {
        provider.invoke("library.artist.subscribe", payload().put("channelId", channelId).put("subscribed", subscribed))
    }

    suspend fun likedSongs(): BrowseDetail = browse(LIKED_MUSIC)

    /** Every item behind a shelf's "more" link, continuations included. */
    suspend fun sectionItems(browseId: String, params: String = ""): List<CatalogItem> {
        if (browseId.isBlank()) return emptyList()
        return provider.invoke("catalog.browse", payload().put("browseId", browseId).put("params", params))
            .optJSONArray("sections").providerSections(browseId)
            .flatMap(CatalogSection::items)
            .distinctBy(CatalogItem::stableId)
    }

    /** Saved artists, albums, songs and playlists, keyed like desktop's library view. */
    suspend fun library(): List<CatalogSection> =
        provider.invoke("catalog.library", payload()).optJSONArray("sections").mapObjects { section ->
            val key = section.text("key")
            CatalogSection(
                id = "library-$key",
                title = key.replaceFirstChar(Char::titlecase),
                items = section.optJSONArray("items").mapObjects { it.providerItem() },
            )
        }

    /** The listener's saved and created playlists. */
    suspend fun playlists(): List<CatalogItem> =
        provider.invokeArray("catalog.playlists", payload()).mapObjects { it.providerItem() }

    internal companion object {
        const val LIKED_MUSIC = "VLLM"
        /** 100 rows per page, so this covers playlists up to 5000 tracks. */
        const val MAX_TRACK_PAGES = 50
        /** Mixes never run out of continuations; enough to play for hours. */
        const val MAX_MIX_PAGES = 3

        internal fun pageBudget(id: String): Int =
            if (id.removePrefix("VL").startsWith("RD")) MAX_MIX_PAGES else MAX_TRACK_PAGES

        internal fun kindOf(browseId: String): CatalogKind = when {
            browseId.startsWith("UC") || browseId.startsWith("FEmusic_library_privately_owned_artist") -> CatalogKind.ARTIST
            browseId.startsWith("MPRE") || browseId.startsWith("FEmusic_library_privately_owned_release") -> CatalogKind.ALBUM
            else -> CatalogKind.PLAYLIST
        }

        private fun isPlaylist(browseId: String): Boolean =
            listOf("VL", "PL", "RD", "OLAK", "LM").any(browseId::startsWith)
    }
}

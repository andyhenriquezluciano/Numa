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

package dev.sfg.numa.mobile.download

import dev.sfg.numa.mobile.model.Track
import org.json.JSONObject

/** Lifecycle status for an offline download request. */
enum class DownloadStatus {
    QUEUED,
    WAITING_FOR_WIFI,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    PAUSED,
}

/** Active or completed download task state. */
data class DownloadItem(
    val track: Track,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val filePath: String = "",
    val mimeType: String = "audio/webm",
    /** Cache-backed URI for the downloaded landscape/square motion cover, if available. */
    val cachedAnimatedArtworkUrl: String = "",
    /** Cache-backed URI for the downloaded portrait motion cover, if available. */
    val cachedAnimatedArtworkVerticalUrl: String = "",
    val animatedArtworkBytesDownloaded: Long = 0L,
    val downloadedAtMs: Long = 0L,
    val errorMessage: String = "",
    val sourceVideoId: String = "",
) {
    val isFinished: Boolean get() = status == DownloadStatus.COMPLETED
    val isDownloading: Boolean get() = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED ||
        status == DownloadStatus.WAITING_FOR_WIFI

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("artistId", track.artistId)
        put("album", track.album)
        put("albumId", track.albumId)
        put("artworkUrl", track.artworkUrl)
        put("animatedArtworkUrl", track.animatedArtworkUrl)
        put("animatedArtworkVerticalUrl", track.animatedArtworkVerticalUrl)
        put("durationMs", track.durationMs)
        put("status", status.name)
        put("bytesDownloaded", bytesDownloaded)
        put("totalBytes", totalBytes)
        put("filePath", filePath)
        put("mimeType", mimeType)
        put("cachedAnimatedArtworkUrl", cachedAnimatedArtworkUrl)
        put("cachedAnimatedArtworkVerticalUrl", cachedAnimatedArtworkVerticalUrl)
        put("animatedArtworkBytesDownloaded", animatedArtworkBytesDownloaded)
        put("downloadedAtMs", downloadedAtMs)
        put("errorMessage", errorMessage)
        put("sourceVideoId", sourceVideoId)
    }

    companion object {
        fun fromJson(json: JSONObject): DownloadItem {
            val track = Track(
                id = json.optString("id"),
                title = json.optString("title"),
                artist = json.optString("artist"),
                artistId = json.optString("artistId"),
                album = json.optString("album"),
                albumId = json.optString("albumId"),
                artworkUrl = json.optString("artworkUrl"),
                animatedArtworkUrl = json.optString("animatedArtworkUrl"),
                animatedArtworkVerticalUrl = json.optString("animatedArtworkVerticalUrl"),
                durationMs = json.optLong("durationMs"),
            )
            val statusStr = json.optString("status", DownloadStatus.COMPLETED.name)
            val status = runCatching { DownloadStatus.valueOf(statusStr) }.getOrDefault(DownloadStatus.COMPLETED)
            return DownloadItem(
                track = track,
                status = status,
                progress = 1.0f,
                bytesDownloaded = json.optLong("bytesDownloaded"),
                totalBytes = json.optLong("totalBytes"),
                filePath = json.optString("filePath"),
                mimeType = json.optString("mimeType", "audio/webm"),
                cachedAnimatedArtworkUrl = json.optString("cachedAnimatedArtworkUrl"),
                cachedAnimatedArtworkVerticalUrl = json.optString("cachedAnimatedArtworkVerticalUrl"),
                animatedArtworkBytesDownloaded = json.optLong("animatedArtworkBytesDownloaded"),
                downloadedAtMs = json.optLong("downloadedAtMs"),
                errorMessage = json.optString("errorMessage"),
                sourceVideoId = json.optString("sourceVideoId"),
            )
        }
    }
}

/** Only active downloads can move between Wi-Fi wait and the ready queue. */
internal fun DownloadItem.onNetworkChange(allowed: Boolean): DownloadItem? = when {
    allowed && status == DownloadStatus.WAITING_FOR_WIFI -> copy(status = DownloadStatus.QUEUED)
    !allowed && (status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING) ->
        copy(status = DownloadStatus.WAITING_FOR_WIFI)
    else -> null
}

/** An explicit resume/cancel can recover audio saved before the extras finished. */
internal fun DownloadItem.acceptsUpdate(next: DownloadItem, restoreCompleted: Boolean): Boolean = when {
    this == next || track.id != next.track.id -> false
    status == DownloadStatus.PAUSED -> restoreCompleted && next.isFinished
    status == DownloadStatus.WAITING_FOR_WIFI && next.status == DownloadStatus.DOWNLOADING -> false
    else -> true
}

/** State used by the ID sets and batch counters, independent of byte progress or artwork. */
internal fun DownloadItem.sameDownloadState(other: DownloadItem): Boolean =
    status == other.status && (status != DownloadStatus.COMPLETED || filePath.isBlank() == other.filePath.isBlank())

internal fun unusedArtworkUrls(removed: Collection<DownloadItem>, remaining: Collection<DownloadItem>): Set<String> {
    val urls = mutableSetOf<String>()
    for (item in removed) {
        if (item.cachedAnimatedArtworkUrl.isNotBlank()) urls.add(item.cachedAnimatedArtworkUrl)
        if (item.cachedAnimatedArtworkVerticalUrl.isNotBlank()) urls.add(item.cachedAnimatedArtworkVerticalUrl)
    }
    for (item in remaining) {
        if (urls.isEmpty()) break
        urls.remove(item.cachedAnimatedArtworkUrl)
        urls.remove(item.cachedAnimatedArtworkVerticalUrl)
    }
    return urls
}

internal fun downloadCandidates(
    tracks: List<Track>,
    current: Map<String, DownloadItem>,
): List<Track> {
    val seen = HashSet<String>()
    return tracks.filter { track ->
        if (track.id.isBlank() || track.isLocal || !seen.add(track.id)) return@filter false
        val item = current[track.id]
        item == null || (!item.isDownloading && item.completedFileOrNull() == null)
    }
}

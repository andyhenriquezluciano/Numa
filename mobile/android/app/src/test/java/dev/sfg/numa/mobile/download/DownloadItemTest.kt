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
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadItemTest {

    @Test
    fun jsonRoundTripPreservesFields() {
        val track = Track(
            id = "track_123",
            title = "Test Song",
            artist = "Test Artist",
            album = "Test Album",
            albumId = "album_456",
            artistId = "artist_789",
            artworkUrl = "https://example.com/art.jpg",
            animatedArtworkUrl = "https://example.com/art.m3u8",
            animatedArtworkVerticalUrl = "https://example.com/art-vertical.mp4",
            durationMs = 180000L,
        )

        val item = DownloadItem(
            track = track,
            status = DownloadStatus.COMPLETED,
            progress = 1.0f,
            bytesDownloaded = 5242880L,
            totalBytes = 5242880L,
            filePath = "/path/to/downloaded/track.opus",
            mimeType = "audio/opus",
            cachedAnimatedArtworkUrl = "https://example.com/art-1080p.m3u8",
            cachedAnimatedArtworkVerticalUrl = "https://example.com/art-vertical.mp4",
            animatedArtworkBytesDownloaded = 7340032L,
            downloadedAtMs = 1700000000000L,
            errorMessage = "saved error",
            sourceVideoId = "source_456",
        )

        assertEquals(item, DownloadItem.fromJson(item.toJson()))
    }
}

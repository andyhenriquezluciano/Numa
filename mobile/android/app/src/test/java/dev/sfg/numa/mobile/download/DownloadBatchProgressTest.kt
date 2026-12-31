package dev.sfg.numa.mobile.download

import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.playback.QueueEditor
import dev.sfg.numa.mobile.ui.screens.DownloadSections
import org.junit.Assert.*
import org.junit.Test

class DownloadBatchProgressTest {
    private fun item(id: String, status: DownloadStatus) = DownloadItem(Track(id = id, title = id, artist = "Artist"), status)

    @Test fun `counts only songs in the requested batch`() {
        val map = listOf(item("old", DownloadStatus.COMPLETED), item("one", DownloadStatus.COMPLETED),
            item("two", DownloadStatus.DOWNLOADING), item("three", DownloadStatus.QUEUED)).associateBy { it.track.id }
        assertEquals(DownloadBatchProgress(1, 3, 0, 2), downloadBatchProgress(setOf("one", "two", "three"), map))
    }

    @Test fun `failed and cancelled songs are not counted as downloaded`() {
        val map = listOf(item("one", DownloadStatus.COMPLETED), item("two", DownloadStatus.FAILED)).associateBy { it.track.id }
        val result = downloadBatchProgress(setOf("one", "two", "cancelled"), map)
        assertEquals(DownloadBatchProgress(1, 2, 1, 0), result)
        assertFalse(result.active)
    }

    @Test fun `items waiting for wifi stay pending without keeping the foreground batch active`() {
        val track = item("one", DownloadStatus.WAITING_FOR_WIFI)
        val restored = DownloadItem.fromJson(track.toJson())
        val progress = downloadBatchProgress(setOf("one"), mapOf("one" to restored))
        assertTrue(restored.isDownloading)
        assertEquals(1, progress.pending)
        assertEquals(1, progress.waitingForWifi)
        assertFalse(progress.active)
    }

    @Test fun progressDoesNotInvalidateMembershipOrOverridePause() {
        val running = item("a", DownloadStatus.DOWNLOADING)
        val next = running.copy(progress = 0.6f, bytesDownloaded = 100)
        val paused = running.copy(status = DownloadStatus.PAUSED)
        val complete = running.copy(status = DownloadStatus.COMPLETED, filePath = "audio")
        assertTrue(running.sameDownloadState(next))
        assertFalse(running.sameDownloadState(complete))
        assertFalse(complete.sameDownloadState(complete.copy(filePath = "")))
        assertFalse(paused.acceptsUpdate(next, false))
        assertFalse(paused.acceptsUpdate(next, true))
        assertFalse(paused.acceptsUpdate(complete, false))
        assertTrue(paused.acceptsUpdate(complete, true))
        assertFalse(running.copy(status = DownloadStatus.WAITING_FOR_WIFI).acceptsUpdate(next, false))
        assertTrue(running.acceptsUpdate(next, false))
        assertFalse(next.acceptsUpdate(next, false))
    }

    @Test fun batchRemovalPreservesSharedCoversAcrossOrientations() {
        val one = item("one", DownloadStatus.COMPLETED).copy(
            cachedAnimatedArtworkUrl = "shared", cachedAnimatedArtworkVerticalUrl = "old",
        )
        val two = item("two", DownloadStatus.COMPLETED).copy(cachedAnimatedArtworkUrl = "old")
        val kept = item("kept", DownloadStatus.COMPLETED).copy(cachedAnimatedArtworkVerticalUrl = "shared")
        assertEquals(setOf("old"), unusedArtworkUrls(listOf(one, two), listOf(kept)))
        assertEquals(emptySet<String>(), unusedArtworkUrls(listOf(two), listOf(one)))
    }

    @Test fun downloadGroupsPreserveOrderAndCountOnlyVisibleRows() {
        val items = DownloadStatus.entries.map { item(it.name, it) }
        val sections = DownloadSections(items)
        assertEquals(listOf(DownloadStatus.QUEUED, DownloadStatus.WAITING_FOR_WIFI, DownloadStatus.DOWNLOADING),
            sections.active.map(DownloadItem::status))
        assertEquals(listOf(DownloadStatus.COMPLETED), sections.completed.map(DownloadItem::status))
        assertEquals(listOf(DownloadStatus.FAILED), sections.failed.map(DownloadItem::status))
        assertEquals(DownloadBatchProgress(1, 6, 1, 3, 1),
            downloadBatchProgress(items.map { it.track.id }.toSet(), items.associateBy { it.track.id }))
    }

    @Test fun choosingTheSecondDownloadKeepsPlaybackOrderAndSkipsUnfinishedItems() {
        val first = item("b", DownloadStatus.COMPLETED)
        val second = item("c", DownloadStatus.COMPLETED)
        val third = item("a", DownloadStatus.COMPLETED)
        val sections = DownloadSections(listOf(
            first, item("pending", DownloadStatus.QUEUED), second,
            item("failed", DownloadStatus.FAILED), third,
        ))
        val launches = mutableListOf<QueueEditor.Result>()

        sections.playCompleted(1) { tracks, index ->
            launches.add(QueueEditor.replaceAndPlay(tracks, index))
        }

        assertEquals(listOf(QueueEditor.Result(listOf(first.track, second.track, third.track), 1)), launches)
    }
}

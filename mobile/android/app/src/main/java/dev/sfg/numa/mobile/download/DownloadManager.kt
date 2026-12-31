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

import android.content.Context
import android.util.Log
import dev.sfg.numa.mobile.artwork.TrackArtwork
import dev.sfg.numa.mobile.model.LyricLine
import dev.sfg.numa.mobile.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

internal fun DownloadItem.completedFileOrNull(): File? {
    if (status != DownloadStatus.COMPLETED || filePath.isBlank()) return null
    return File(filePath).takeIf { it.exists() && it.length() > 0L }
}

/**
 * Application-scoped download queue controller supporting concurrent background downloads,
 * cancellation, deletion, and reactive state flows.
 */
class DownloadManager(
    context: Context,
    private val http: OkHttpClient,
    private val scope: CoroutineScope,
    /** Supplied lazily: the resolver also reads finished downloads back from this manager. */
    streams: () -> dev.sfg.numa.mobile.playback.YouTubeStreamResolver,
    private val artworkResolver: suspend (Track) -> TrackArtwork? = { null },
    private val downloadAnimatedArtworkProvider: () -> Boolean = { false },
    useSdCardProvider: () -> Boolean = { false },
    downloadStore: DownloadStore? = null,
    private val lyricsResolver: suspend (Track) -> List<LyricLine>? = { null },
    private val lyricIdentity: (Track) -> String = { dev.sfg.numa.mobile.lyrics.lyricCacheIdentity(it) },
    private val lyricTranslationResolver: suspend (Track, List<LyricLine>) -> List<String?>? = { _, _ -> null },
    private val downloadAllowed: StateFlow<Boolean> = MutableStateFlow(true),
    downloadQualityProvider: () -> dev.sfg.numa.mobile.model.AudioQuality = { dev.sfg.numa.mobile.model.AudioQuality.HIGH },
    private val playbackBuffering: StateFlow<Boolean> = MutableStateFlow(false),
) {
    private val context = context.applicationContext
    val store: DownloadStore = downloadStore ?: DownloadStore(context, useSdCard = useSdCardProvider)
    private val downloader: TrackDownloader =
        TrackDownloader(http, store, streams, downloadQualityProvider)

    private val mutableDownloads = MutableStateFlow<Map<String, DownloadItem>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadItem>> = mutableDownloads.asStateFlow()

    private val mutableDownloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedTrackIds: StateFlow<Set<String>> = mutableDownloadedIds.asStateFlow()

    private val mutableDownloadingIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingTrackIds: StateFlow<Set<String>> = mutableDownloadingIds.asStateFlow()

    private val mutableTotalBytesUsed = MutableStateFlow(0L)
    val totalBytesUsedFlow: StateFlow<Long> = mutableTotalBytesUsed.asStateFlow()

    // Keep only IDs in flight. A reconnect must not append another copy of
    // every pending track or revive metadata from before a cancel/retry.
    private val downloadQueue = Channel<String>(Channel.UNLIMITED)
    private val scheduled = ConcurrentHashMap.newKeySet<String>()

    private fun scheduleDownload(id: String) {
        if (scheduled.add(id) && downloadQueue.trySend(id).isFailure) scheduled.remove(id)
    }

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val stateLock = Any()
    private val batchIds = mutableSetOf<String>()
    private val mutableBatchProgress = MutableStateFlow(DownloadBatchProgress())
    val batchProgress: StateFlow<DownloadBatchProgress> = mutableBatchProgress.asStateFlow()

    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val initialized = scope.async(Dispatchers.IO) {
        val initial = store.loadAll()
        synchronized(stateLock) {
            mutableDownloads.value = initial
            batchIds.addAll(initial.values.filter { it.status == DownloadStatus.WAITING_FOR_WIFI }.map { it.track.id })
            updateDerivedStates(initial)
        }
        refreshTotalBytesUsed()
    }

    private fun command(work: suspend () -> Unit) {
        commands.trySend(work).getOrThrow()
    }

    init {
        scope.launch(Dispatchers.IO) {
            initialized.await()
            for (work in commands) {
                try { work() }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { Log.w(TAG, "Download operation failed", error) }
            }
        }
        scope.launch(Dispatchers.IO) {
            downloadAllowed.collect { allowed -> command { updateDownloadAvailability(allowed) } }
        }
        // Start worker coroutines for queued downloads
        repeat(MAX_CONCURRENT_DOWNLOADS) {
            scope.launch(Dispatchers.IO) {
                initialized.await()
                for (videoId in downloadQueue) {
                    coroutineScope {
                        val job = launch(start = CoroutineStart.LAZY) { processDownload(videoId) }
                        synchronized(stateLock) {
                            scheduled.remove(videoId)
                            if (!downloadAllowed.value || mutableDownloads.value[videoId]?.status != DownloadStatus.QUEUED || activeJobs.containsKey(videoId)) {
                                job.cancel()
                                return@coroutineScope
                            }
                            activeJobs[videoId] = job
                        }
                        try {
                            job.start()
                            job.join()
                        } finally {
                            // Wi-Fi can return while a worker is giving up its slot.
                            // Another worker may already have skipped the retried ID as active.
                            if (activeJobs.remove(videoId, job) && downloadAllowed.value &&
                                mutableDownloads.value[videoId]?.status == DownloadStatus.QUEUED
                            ) scheduleDownload(videoId)
                        }
                    }
                }
            }
        }
    }

    fun downloadTrack(track: Track) = downloadTracks(listOf(track))

    fun downloadTracks(tracks: List<Track>) = command { enqueueTracks(tracks) }

    private fun enqueueTracks(tracks: List<Track>, keepBatch: Boolean = false) {
        // Verify completed files on the IO dispatcher, outside the state lock. A missing
        // file can be requested again, even if the index still says COMPLETED.
        val snapshot = mutableDownloads.value
        val candidates = downloadCandidates(tracks, snapshot)
        if (candidates.isEmpty()) return

        val status = if (downloadAllowed.value) DownloadStatus.QUEUED else DownloadStatus.WAITING_FOR_WIFI
        val queued = mutableListOf<DownloadItem>()
        val startService = synchronized(stateLock) {
            val current = mutableDownloads.value
            val updated = current.toMutableMap()
            for (track in candidates) {
                if (current[track.id] != snapshot[track.id]) continue
                val item = DownloadItem(track = track, status = status)
                updated[track.id] = item
                queued.add(item)
            }
            if (queued.isEmpty()) return
            val start = !mutableBatchProgress.value.active
            if (!keepBatch && mutableBatchProgress.value.pending == 0) batchIds.clear()
            queued.mapTo(batchIds) { it.track.id }
            mutableDownloads.value = updated
            updateDerivedStates(updated)
            start
        }
        if (status == DownloadStatus.WAITING_FOR_WIFI) {
            store.saveAll(queued)
        } else {
            if (startService) startDownloadService()
            queued.forEach { scheduleDownload(it.track.id) }
        }
    }

    private fun startDownloadService() {
        runCatching {
            androidx.core.content.ContextCompat.startForegroundService(context,
                android.content.Intent(context, DownloadForegroundService::class.java))
        }.onFailure { Log.w(TAG, "Could not start download foreground service", it) }
    }

    private suspend fun updateDownloadAvailability(allowed: Boolean) {
        if (allowed != downloadAllowed.value) return
        val changed = synchronized(stateLock) {
            val current = mutableDownloads.value
            val items = current.values.mapNotNull { it.onNetworkChange(allowed) }
            if (items.isNotEmpty()) {
                val updated = current.toMutableMap()
                items.associateByTo(updated) { it.track.id }
                if (allowed) items.mapTo(batchIds) { it.track.id }
                mutableDownloads.value = updated
                updateDerivedStates(updated)
            }
            items
        }
        if (allowed) {
            if (changed.isNotEmpty()) startDownloadService()
            // Also re-submit queued rows that a worker skipped after connectivity changed.
            mutableDownloads.value.values.forEach {
                if (it.status == DownloadStatus.QUEUED) scheduleDownload(it.track.id)
            }
            return
        }

        val waiting = changed
        val jobs = waiting.mapNotNull { item -> activeJobs[item.track.id]?.let { item.track.id to it } }
        jobs.forEach { (_, job) -> job.cancel() }
        jobs.forEach { (id, job) ->
            job.join()
            activeJobs.remove(id, job)
        }
        val saved = store.loadAll()
        val pending = waiting.filter { item ->
            val completed = saved[item.track.id]?.takeIf { it.completedFileOrNull() != null }
            if (completed != null) updateItemState(completed)
            completed == null && mutableDownloads.value[item.track.id]?.status == DownloadStatus.WAITING_FOR_WIFI
        }
        if (pending.isNotEmpty()) store.saveAll(pending)
    }

    fun cancelDownload(videoId: String) = command {
        if (mutableDownloads.value[videoId]?.status != DownloadStatus.COMPLETED)
            removeItems(listOf(videoId))
    }

    fun pauseDownloads() {
        val jobs = synchronized(stateLock) {
            val running = activeJobs.toList()
            running.forEach { (_, job) -> job.cancel() }
            val paused = mutableDownloads.value.mapValues { (_, item) ->
                if (item.isDownloading) item.copy(status = DownloadStatus.PAUSED) else item
            }
            mutableDownloads.value = paused
            updateDerivedStates(paused)
            running
        }
        command {
            jobs.forEach { (id, job) ->
                job.join()
                activeJobs.remove(id, job)
            }
            val saved = store.loadAll()
            val waiting = mutableListOf<String>()
            for (item in mutableDownloads.value.values) {
                if (item.status != DownloadStatus.PAUSED) continue
                if (saved[item.track.id]?.status == DownloadStatus.WAITING_FOR_WIFI) waiting.add(item.track.id)
                else store.removeTemp(item.track.id)
            }
            if (waiting.isNotEmpty()) store.removeAll(waiting)
        }
    }

    fun resumeDownloads() = command {
        val saved = store.loadAll()
        val paused = mutableDownloads.value.values.filter { it.status == DownloadStatus.PAUSED }
        val retry = paused.mapNotNull { item ->
            val completed = saved[item.track.id]?.takeIf { it.completedFileOrNull() != null }
            if (completed != null) updateItemState(completed, restoreCompleted = true)
            if (completed == null) item.track else null
        }
        enqueueTracks(retry, keepBatch = true)
    }

    fun cancelPendingDownloads() = command {
        val (pending, jobs) = synchronized(stateLock) {
            val items = mutableDownloads.value.values.filter { it.isDownloading || it.status == DownloadStatus.PAUSED }
            val ids = items.map { it.track.id }
            val running = ids.mapNotNull(activeJobs::get)
            running.forEach { it.cancel() }
            val paused = mutableDownloads.value.toMutableMap()
            items.forEach { paused[it.track.id] = it.copy(status = DownloadStatus.PAUSED) }
            mutableDownloads.value = paused
            updateDerivedStates(paused)
            ids to running
        }
        jobs.forEach { it.join() }
        val saved = store.loadAll()
        val (completed, cancelled) = pending.partition { saved[it]?.completedFileOrNull() != null }
        removeItems(cancelled)
        completed.forEach { id ->
            saved[id]?.let { updateItemState(it, restoreCompleted = true) }
        }
    }

    fun removeDownload(videoId: String) = command { removeItems(listOf(videoId)) }

    fun removeAllDownloads() = command {
        removeItems(mutableDownloads.value.keys.toList())
        runCatching { AnimatedArtworkCache.clear(context) }
            .onFailure { Log.w(TAG, "Could not clear animated artwork cache", it) }
        refreshTotalBytesUsed()
    }

    fun removeDownloads(videoIds: List<String>) = command { removeItems(videoIds) }

    private suspend fun removeItems(videoIds: List<String>) {
        val removed = synchronized(stateLock) {
            val updated = mutableDownloads.value.toMutableMap()
            val removed = videoIds.mapNotNull { updated.remove(it) }
            mutableDownloads.value = updated
            updateDerivedStates(updated)
            removed
        }
        val jobs = videoIds.mapNotNull { activeJobs[it] }
        jobs.forEach { it.cancel() }
        jobs.forEach { it.join() }
        store.removeAll(videoIds)
        releaseUnusedAnimatedArtwork(removed, mutableDownloads.value.values)
        refreshTotalBytesUsed()
    }

    /** Check if a track is downloaded and verified on disk. */
    fun isDownloaded(videoId: String): Boolean = downloadedTrackIds.value.contains(videoId)

    /** Check if all tracks in a list are downloaded. */
    fun areTracksDownloaded(tracks: List<Track>): Boolean {
        if (tracks.isEmpty()) return false
        val downloaded = downloadedTrackIds.value
        return tracks.all { downloaded.contains(it.id) }
    }

    /** Total storage bytes consumed by completed downloads. */
    fun totalBytesUsed(): Long = store.totalBytesUsed() + AnimatedArtworkCache.bytesUsed(context)

    /** Returns the local file for a downloaded track, or null if not downloaded. */
    fun getDownloadedFile(videoId: String): File? {
        val item = mutableDownloads.value[videoId] ?: return null
        return item.completedFileOrNull()
    }

    fun artworkUri(track: Track): String {
        OfflineArtwork.localUri(context, track.id)?.let { return it }
        val saved = mutableDownloads.value[track.id]?.track?.artworkUrl.orEmpty()
        val candidate = OfflineArtwork.usableArtworkUrl(track.artworkUrl)
            .ifBlank { OfflineArtwork.usableArtworkUrl(saved) }
        if (candidate.startsWith("http") && isDownloaded(track.id)) {
            refreshTrackArtwork(listOf(track.copy(artworkUrl = candidate)))
        }
        return candidate
    }

    fun refreshTrackArtwork(tracks: List<Track>, resolveMissing: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            val byId = tracks.filter { it.id.isNotBlank() && it.artworkUrl.isNotBlank() }.associateBy { it.id }
            val snapshot = mutableDownloads.value.values.filter { it.status == DownloadStatus.COMPLETED }
            for (item in snapshot) {
                val id = item.track.id
                if (OfflineArtwork.localUri(context, id) != null) continue
                val remote = OfflineArtwork.usableArtworkUrl(byId[id]?.artworkUrl.orEmpty())
                    .ifBlank { OfflineArtwork.usableArtworkUrl(item.track.artworkUrl) }
                    .ifBlank {
                        if (resolveMissing || byId.isEmpty()) runCatching { artworkResolver(item.track)?.staticUrl.orEmpty() }
                            .onFailure { if (it is CancellationException) throw it }.getOrDefault("")
                        else ""
                    }
                if (remote.isBlank()) continue
                val saved = runCatching {
                    OfflineArtwork.save(context, http, item.track.copy(artworkUrl = remote))
                }.onFailure { if (it is CancellationException) throw it }.getOrNull() ?: remote
                val current = mutableDownloads.value[id] ?: continue
                if (current.status == DownloadStatus.COMPLETED && current.track.artworkUrl != saved) {
                    val updated = current.copy(track = current.track.copy(artworkUrl = saved))
                    store.save(updated)
                    updateItemState(updated)
                }
            }
        }
    }

    suspend fun artworkBytes(track: Track): ByteArray? = OfflineArtwork.bytes(context, track)

    private suspend fun processDownload(videoId: String) {
        // Give the audio buffer a head start without stopping in-progress transfers.
        withTimeoutOrNull(4_000) {
            playbackBuffering.first { !it }
        }
        val downloadingItem = synchronized(stateLock) {
            val queuedItem = mutableDownloads.value[videoId] ?: return
            if (!downloadAllowed.value || queuedItem.status != DownloadStatus.QUEUED) return
            queuedItem.copy(status = DownloadStatus.DOWNLOADING).also { updateItemState(it) }
        }

        var result = downloadingItem
        for (attempt in 0 until MAX_DOWNLOAD_ATTEMPTS) {
            val updates = DownloadProgressGate()
            result = downloader.download(result.copy(status = DownloadStatus.DOWNLOADING)) { bytesDownloaded, totalBytes, progress ->
                if (updates.publish(System.nanoTime(), progress >= 1f)) {
                    val progressItem = downloadingItem.copy(
                        bytesDownloaded = bytesDownloaded,
                        totalBytes = totalBytes,
                        progress = progress,
                    )
                    updateItemState(progressItem)
                }
            }
            if (result.status == DownloadStatus.COMPLETED) break
            if (attempt < MAX_DOWNLOAD_ATTEMPTS - 1) {
                Log.w(TAG, "Retrying download $videoId after attempt ${attempt + 1}: ${result.errorMessage}")
                delay(RETRY_BASE_DELAY_MS * (attempt + 1))
            }
        }

        if (result.status == DownloadStatus.COMPLETED) {
            // Audio is already available. Keep it if Wi-Fi drops while fetching extras.
            store.save(result)
            result = coroutineScope {
                val motion = async {
                    if (downloadAnimatedArtworkProvider()) downloadAnimatedArtwork(result) else result
                }
                val cover = async {
                    runCatching { OfflineArtwork.save(context, http, result.track) }
                        .onFailure { if (it is CancellationException) throw it }.getOrNull()
                }
                val lyrics = async { downloadLyrics(result.track) }
                val enriched = motion.await()
                val localCover = cover.await()
                lyrics.await()
                val finalCover = localCover ?: OfflineArtwork.usableArtworkUrl(enriched.track.artworkUrl)
                enriched.copy(track = enriched.track.copy(artworkUrl = finalCover))
            }
        }

        currentCoroutineContext().ensureActive()
        store.save(result)
        if (result.status == DownloadStatus.COMPLETED) refreshTotalBytesUsed()
        updateItemState(result)
    }

    private suspend fun downloadLyrics(track: Track) {
        val videoId = track.id
        if (videoId.isBlank()) return
        runCatching {
            val lines = lyricsResolver(track)
            if (!lines.isNullOrEmpty()) {
                val language = dev.sfg.numa.mobile.settings.NumaLanguage.language.value
                val translations = lyricTranslationResolver(track, lines).orEmpty().takeIf { language == dev.sfg.numa.mobile.settings.NumaLanguage.language.value }.orEmpty()
                store.saveLyrics(videoId, lines, translations, timingIdentity = lyricIdentity(track), translationTarget = language)
                Log.d(TAG, "Saved offline lyrics for $videoId (${lines.size} lines)")
            } else {
                Log.d(TAG, "No lyrics found for offline track $videoId")
            }
        }.onFailure { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "Failed to download offline lyrics for $videoId", e)
        }
    }

    /** Motion-cover failures never turn a successfully downloaded song into a failed download. */
    private suspend fun downloadAnimatedArtwork(item: DownloadItem): DownloadItem {
        val original = item.track
        val resolved = if (
            original.animatedArtworkUrl.isNotBlank() ||
            original.animatedArtworkVerticalUrl.isNotBlank()
        ) {
            TrackArtwork(
                trackId = original.id,
                videoUrl = original.animatedArtworkUrl,
                videoUrlVertical = original.animatedArtworkVerticalUrl,
            )
        } else {
            try {
                artworkResolver(original)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Could not resolve animated artwork for ${original.id}", error)
                null
            }
        } ?: return item

        suspend fun cache(source: String): CachedAnimatedArtwork? {
            if (source.isBlank()) return null
            return try {
                AnimatedArtworkCache.download(context, http, source)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Could not download animated artwork for ${original.id}", error)
                null
            }
        }

        val (wide, vertical) = coroutineScope {
            val wide = async { cache(resolved.videoUrl) }
            val vertical = async {
                when {
                    resolved.videoUrlVertical.isBlank() -> null
                    resolved.videoUrlVertical == resolved.videoUrl -> wide.await()
                    else -> cache(resolved.videoUrlVertical)
                }
            }
            wide.await() to vertical.await()
        }
        if (wide == null && vertical == null) return item

        return item.copy(
            track = original.copy(
                animatedArtworkUrl = wide?.playbackUrl ?: original.animatedArtworkUrl,
                animatedArtworkVerticalUrl = vertical?.playbackUrl ?: original.animatedArtworkVerticalUrl,
            ),
            cachedAnimatedArtworkUrl = wide?.playbackUrl.orEmpty(),
            cachedAnimatedArtworkVerticalUrl = vertical?.playbackUrl.orEmpty(),
            animatedArtworkBytesDownloaded = listOfNotNull(wide, vertical)
                .distinctBy(CachedAnimatedArtwork::playbackUrl)
                .sumOf(CachedAnimatedArtwork::bytes),
        )
    }

    private fun releaseUnusedAnimatedArtwork(
        removed: Collection<DownloadItem>,
        remaining: Collection<DownloadItem>,
    ) {
        val releasedUrls = unusedArtworkUrls(removed, remaining)
        if (releasedUrls.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            releasedUrls.forEach { url ->
                runCatching { AnimatedArtworkCache.remove(context, http, url) }
                    .onFailure { Log.w(TAG, "Could not remove cached animated artwork", it) }
            }
            refreshTotalBytesUsed()
        }
    }

    private fun refreshTotalBytesUsed() {
        runCatching { mutableTotalBytesUsed.value = totalBytesUsed() }
            .onFailure { Log.w(TAG, "Could not calculate download storage", it) }
    }

    private fun updateItemState(item: DownloadItem, restoreCompleted: Boolean = false) {
        synchronized(stateLock) {
            val current = mutableDownloads.value[item.track.id] ?: return
            if (!current.acceptsUpdate(item, restoreCompleted)) return
            val map = mutableDownloads.value.toMutableMap()
            map[item.track.id] = item
            mutableDownloads.value = map
            if (!current.sameDownloadState(item)) updateDerivedStates(map)
        }
    }

    /** Called while holding stateLock, once for each batch or status transition. */
    private fun updateDerivedStates(map: Map<String, DownloadItem>) {
        mutableBatchProgress.value = downloadBatchProgress(batchIds, map)
        val downloaded = mutableSetOf<String>()
        val downloading = mutableSetOf<String>()
        for (item in map.values) {
            if (item.isDownloading) downloading.add(item.track.id)
            else if (item.isFinished && item.filePath.isNotBlank()) downloaded.add(item.track.id)
        }
        mutableDownloadedIds.value = downloaded
        mutableDownloadingIds.value = downloading
    }

    companion object {
        private const val TAG = "DownloadManager"
        // Enough parallelism to beat per-connection throttling without a request storm.
        private const val MAX_CONCURRENT_DOWNLOADS = 3
        private const val MAX_DOWNLOAD_ATTEMPTS = 6
        private const val RETRY_BASE_DELAY_MS = 750L
    }
}

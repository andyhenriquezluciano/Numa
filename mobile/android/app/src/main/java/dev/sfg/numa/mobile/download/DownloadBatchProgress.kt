package dev.sfg.numa.mobile.download

data class DownloadBatchProgress(val completed: Int = 0, val total: Int = 0, val failed: Int = 0, val pending: Int = 0, val waitingForWifi: Int = 0) {
    val active: Boolean get() = pending > waitingForWifi
}

internal fun downloadBatchProgress(ids: Set<String>, downloads: Map<String, DownloadItem>): DownloadBatchProgress {
    var completed = 0
    var total = 0
    var failed = 0
    var pending = 0
    var waiting = 0
    for (id in ids) {
        val item = downloads[id] ?: continue
        total++
        when (item.status) {
            DownloadStatus.COMPLETED -> completed++
            DownloadStatus.FAILED -> failed++
            DownloadStatus.WAITING_FOR_WIFI -> waiting++
            else -> Unit
        }
        if (item.isDownloading) pending++
    }
    return DownloadBatchProgress(completed, total, failed, pending, waiting)
}

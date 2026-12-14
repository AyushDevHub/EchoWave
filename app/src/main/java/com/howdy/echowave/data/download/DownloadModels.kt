package com.howdy.echowave.data.download

/** Progress of a single download, observed by the UI via StateFlow. */
data class DownloadProgress(
    val key: String,
    val title: String,
    val artist: String,
    val progressPercent: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val isWaitingForConnection: Boolean = false,
    val isFinished: Boolean = false,
    val error: String? = null,
    val artworkUrl: String? = null,
    /** Non-null while this is a temporary auto-cache entry. */
    val cacheExpiresAtMs: Long? = null,
    val isCache: Boolean = cacheExpiresAtMs != null,
)

/** Terminal state of a download. */
enum class DownloadState {
    IDLE, DOWNLOADING, COMPLETED, FAILED, CANCELLED
}

/** Result of attempting to download a track. */
sealed class DownloadResult {
    data class Downloaded(val trackKey: String, val filePath: String) : DownloadResult()
    data class Failed(val trackKey: String, val reason: String) : DownloadResult()
    data class AlreadyDownloaded(val trackKey: String) : DownloadResult()
    data class Cancelled(val trackKey: String) : DownloadResult()
}

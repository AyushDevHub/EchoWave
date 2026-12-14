package com.howdy.echowave.data.download

import android.util.Log
import com.howdy.echowave.data.local.DownloadedTrackDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Removes permanent downloads that have not been played for 14 days.
 * Temporary cache is handled by [CacheExpiryCleaner] and is excluded here.
 */
class StaleDownloadCleaner(
    private val downloadedTrackDao: DownloadedTrackDao,
    private val applicationScope: CoroutineScope,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    companion object {
        private const val TAG = "StaleDownloadCleaner"
        const val RETENTION_DAYS: Int = 14
    }

    /** Run once at startup. Fire-and-forget. */
    fun runStartupCleanup() {
        applicationScope.launch(Dispatchers.IO) {
            try {
                cleanupNow()
            } catch (e: Exception) {
                Log.e(TAG, "Stale download cleanup failed", e)
            }
        }
    }

    /** Deletes permanent downloads whose last play is older than 14 days. */
    suspend fun cleanupNow(activeFilePath: String? = null) {
        val cutoffMs = nowMillis() - TimeUnit.DAYS.toMillis(RETENTION_DAYS.toLong())
        val active = activeFilePath?.let { runCatching { File(it).canonicalPath }.getOrNull() }

        val stale = downloadedTrackDao.findStaleDownloads(cutoffMs)
        for (entity in stale) {
            val file = File(entity.filePath)
            val canonical = runCatching { file.canonicalPath }.getOrNull()
            if (active != null && canonical == active) {
                Log.d(TAG, "Deferring removal of currently playing download: ${entity.trackKey}")
                continue
            }
            val deleted = if (file.exists()) file.delete() else true
            if (deleted) {
                downloadedTrackDao.deleteByTrackKey(entity.trackKey)
                Log.d(TAG, "Removed stale download: ${entity.title} by ${entity.artist}")
            } else {
                Log.w(TAG, "Could not delete file for stale download: ${entity.trackKey}")
            }
        }
    }
}

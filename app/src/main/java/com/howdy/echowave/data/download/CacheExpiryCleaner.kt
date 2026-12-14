package com.howdy.echowave.data.download

import android.util.Log
import com.howdy.echowave.data.local.DownloadedTrackDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Removes temporary auto-cache entries that have passed their 24-hour expiry.
 *
 * Cache lifetime is independent of whether auto-cache is still enabled: an
 * entry created while the feature was on must still expire. Permanent
 * downloads have `cacheExpiresAtMs = null` and are never touched here.
 */
class CacheExpiryCleaner(
    private val downloadedTrackDao: DownloadedTrackDao,
    private val applicationScope: CoroutineScope,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    companion object {
        private const val TAG = "CacheExpiryCleaner"
    }

    /** Run once at startup. Fire-and-forget. */
    fun runStartupCleanup() {
        applicationScope.launch(Dispatchers.IO) {
            try {
                cleanupNow()
            } catch (e: Exception) {
                Log.e(TAG, "Cache expiry cleanup failed", e)
            }
        }
    }

    /**
     * Deletes expired cache rows/files. [activeFilePath] is skipped so an
     * expiry occurring mid-playback cannot pull the file out from under
     * ExoPlayer.
     */
    suspend fun cleanupNow(activeFilePath: String? = null) {
        val cutoffMs = nowMillis()
        val active = activeFilePath?.let { runCatching { File(it).canonicalPath }.getOrNull() }

        val expired = downloadedTrackDao.findExpiredCache(cutoffMs)
        for (entity in expired) {
            val file = File(entity.filePath)
            val canonical = runCatching { file.canonicalPath }.getOrNull()
            if (active != null && canonical == active) {
                Log.d(TAG, "Deferring expiry of currently playing cache: ${entity.trackKey}")
                continue
            }
            val deleted = if (file.exists()) file.delete() else true
            if (deleted) {
                downloadedTrackDao.deleteByTrackKey(entity.trackKey)
                Log.d(TAG, "Removed expired cache: ${entity.title} by ${entity.artist}")
            } else {
                Log.w(TAG, "Could not delete file for expired cache: ${entity.trackKey}")
            }
        }
    }
}

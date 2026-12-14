package com.howdy.echowave.domain.usecase

import android.util.Log
import com.howdy.echowave.data.local.DownloadedTrackDao
import com.howdy.echowave.data.download.TrackDownloadManager
import com.howdy.echowave.data.local.SettingsRepository
import com.howdy.echowave.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Auto-caches a catalog track on first play so it can play fully even if the
 * network cuts mid-song. Temporary cache entries expire after 1 day and are
 * removed by [CacheExpiryCleaner].
 *
 * Unlike [AutoDownloadOrchestrator] (which downloads after a full listen and
 * keeps the file permanently), this caches on first play and removes after
 * 24 hours.
 */
class AutoCacheOrchestrator(
    private val settings: SettingsRepository,
    private val downloadManager: TrackDownloadManager,
    private val downloadedTrackDao: DownloadedTrackDao,
    private val applicationScope: CoroutineScope,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    companion object {
        private const val TAG = "AutoCacheOrchestrator"

        /** 24 hours in milliseconds. */
        private const val CACHE_EXPIRY_MS: Long = 24 * 60 * 60 * 1000
    }

    /** Called by the playback controller when a track starts. Fire-and-forget. */
    fun onTrackStarted(track: Track) {
        applicationScope.launch(Dispatchers.IO) {
            try {
                runCacheIfEligible(track)
            } catch (e: Exception) {
                Log.e(TAG, "Auto-cache failed for ${track.title} by ${track.artist}", e)
            }
        }
    }

    private suspend fun runCacheIfEligible(track: Track) {
        // 1. Feature must be enabled.
        val enabled = settings.autoCacheEnabled.first()
        if (!enabled) return

        // 2. Skip if already downloaded or cached (file still present).
        if (downloadManager.isTrackDownloaded(track.title, track.artist)) return

        // 3. Skip if a download for this track is already in flight.
        if (downloadManager.isDownloading(track.title, track.artist)) return

        // 4. Auto-cache pauses once the offline storage budget is full.
        //    Manual downloads are never blocked by this check.
        val capBytes = settings.autoDownloadCapBytes.first()
        if (capBytes > 0L && downloadManager.managedStorageBytes() >= capBytes) {
            Log.d(TAG, "Auto-cache paused: storage cap reached")
            return
        }

        // 5. Set expiry: now + 24 hours.
        val expiresAt = nowMillis() + CACHE_EXPIRY_MS

        // 6. Delegate to the existing download manager with cache expiry.
        downloadManager.downloadTrack(
            title = track.title,
            artist = track.artist,
            trackId = track.id,
            album = track.album,
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
            cacheExpiresAtMs = expiresAt,
        )
    }
}

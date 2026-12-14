package com.howdy.echowave.domain.usecase

import android.util.Log
import com.howdy.echowave.data.download.TrackDownloadManager
import com.howdy.echowave.data.local.SettingsRepository
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.repository.LocalAudioRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Called when a track reaches its natural end.
 *
 * The first play created a temporary cache; completion promotes that same
 * file to a permanent download. No second download is started. If the cache
 * is still being written, the manager remembers the promotion and applies it
 * when the file is registered.
 *
 * Automatic promotion pauses while the offline storage budget is full.
 * Manual downloads bypass the budget.
 */
class AutoDownloadOrchestrator(
    private val settings: SettingsRepository,
    private val downloadManager: TrackDownloadManager,
    private val applicationScope: CoroutineScope,
) {
    companion object {
        private const val TAG = "AutoDownloadOrchestrator"
    }

    /** Called by the playback controller when a track ends naturally. */
    fun onTrackCompleted(track: Track) {
        if (track.title.isBlank() || track.artist.isBlank()) return
        applicationScope.launch(Dispatchers.IO) {
            try {
                runPromotionIfEligible(track)
            } catch (e: Exception) {
                Log.e(TAG, "Completed-track promotion failed for ${track.title} by ${track.artist}", e)
            }
        }
    }

    private suspend fun runPromotionIfEligible(track: Track) {
        val capBytes = settings.autoDownloadCapBytes.first()
        if (capBytes > 0L && downloadManager.managedStorageBytes() >= capBytes) {
            Log.d(TAG, "Auto-download paused at cap; completed song remains cached")
            return
        }

        // A local-audio ID cannot be resolved online. It can only be an
        // already-cached file, so promote it if present / in flight.
        if (track.id.startsWith(LocalAudioRepository.TRACK_ID_PREFIX)) {
            downloadManager.requestPromotion(track.title, track.artist)
            return
        }

        // Promotes an existing cache in place, or downloads once if the cache
        // never finished. The manager collapses duplicate in-flight requests.
        downloadManager.downloadOrPromote(
            title = track.title,
            artist = track.artist,
            trackId = track.id,
            album = track.album,
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
        )
    }
}

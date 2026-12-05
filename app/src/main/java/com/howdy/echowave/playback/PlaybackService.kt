package com.howdy.echowave.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.CommandButton
import com.howdy.echowave.EchoWaveApp
import com.howdy.echowave.data.playback.ChunkedDataSource
import com.howdy.echowave.data.playback.DressedDataSource
import com.howdy.echowave.data.playback.MediaCacheManager
import com.howdy.echowave.data.playback.LocalAwareDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionError
import com.howdy.echowave.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.ExoPlayer
import com.howdy.echowave.domain.model.Track
import androidx.media3.common.Player

/**
 * Background playback + notification + lock-screen come from this service.
 * Media bytes go through [DressedDataSource]: per-URL client dressing
 * (donor PlayerClient rule) + safe fetch diagnostics.
 *
 * A MediaStyle notification exposes play/pause, previous, next and a
 * Like / Unlike action on the lock screen and notification shade. Tapping
 * Like / Unlike toggles the track in [LibraryRepository] via the container
 * and refreshes the notification so the heart state stays consistent.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
    private var currentTrackId: String? = null
    private var currentIsLiked = false
    private val favoriteToggleInFlight = mutableSetOf<String>()

    /** Custom session command code for toggling the favorite from the lock screen. */
    private val COMMAND_LIKE = "com.howdy.echowave.session.LIKE"

    override fun onCreate() {
        super.onCreate()
        val container = (applicationContext as EchoWaveApp).container
        val dressed = DressedDataSource.Factory()
        val chunked = ChunkedDataSource.Factory(dressed, onRefused = { url ->
            container.streamRegistry.onRefused(url)
        })
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val cached = MediaCacheManager.createCacheDataSourceFactory(this, chunked)
        val routedDataSource = LocalAwareDataSource.Factory(
            remoteFactory = cached,
            localFactory = DefaultDataSource.Factory(this),
        )
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000,
                60_000,
                1_000,
                1_500,
            )
            .build()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(routedDataSource))
            .setLoadControl(loadControl)
            .setAudioAttributes(audio, true)
            .build()
        val routed = QueueRoutingPlayer(player)
        session = MediaSession.Builder(this, routed)
            .setCallback(sessionCallback)
            .build()
        session?.player?.addListener(sessionPlayerListener)
        serviceScope.launch {
            container.libraryRepo.observeFavoriteIds().collect { favoriteIds ->
                val item = session?.player?.currentMediaItem ?: return@collect
                val track = item.toTrack()
                refreshLikeButton(track, item.mediaId in favoriteIds)
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(COMMAND_LIKE, Bundle.EMPTY))
                .build()
            val likeButton = CommandButton.Builder(
                if (currentIsLiked) CommandButton.ICON_HEART_FILLED
                else CommandButton.ICON_HEART_UNFILLED,
            )
                .setSessionCommand(SessionCommand(COMMAND_LIKE, Bundle.EMPTY))
                .setDisplayName(if (currentIsLiked) "Unlike" else "Like")
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setMediaButtonPreferences(listOf(likeButton))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            command: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (command.customAction == COMMAND_LIKE) {
                toggleCurrentFavorite()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        }
    }

    private fun refreshLikeButton(track: Track, isLiked: Boolean) {
        currentTrackId = track.id
        currentIsLiked = isLiked
        val button = CommandButton.Builder(
            if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED,
        )
            .setSessionCommand(SessionCommand(COMMAND_LIKE, Bundle.EMPTY))
            .setDisplayName(if (isLiked) "Unlike" else "Like")
            .build()
        session?.setMediaButtonPreferences(listOf(button))
    }

    private val sessionPlayerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            if (id == currentTrackId) return
            serviceScope.launch {
                val current = session?.player?.currentMediaItem ?: return@launch
                if (current.mediaId != id) return@launch
                val track = current.toTrack()
                val liked = (applicationContext as EchoWaveApp).container.libraryRepo.isFavorite(id)
                if (session?.player?.currentMediaItem?.mediaId == id) refreshLikeButton(track, liked)
            }
        }
    }

    private fun toggleCurrentFavorite(expectedTrackId: String? = null) {
        serviceScope.launch {
            val container = (applicationContext as EchoWaveApp).container
            val track = container.playback.state.value.currentTrack ?: session?.player?.currentMediaItem?.let {
                Track(
                    id = it.mediaId,
                    title = it.mediaMetadata.title?.toString().orEmpty(),
                    artist = it.mediaMetadata.artist?.toString().orEmpty(),
                    album = it.mediaMetadata.albumTitle?.toString(),
                    artworkUrl = it.mediaMetadata.artworkUri?.toString(),
                )
            } ?: return@launch
            if (expectedTrackId != null && track.id != expectedTrackId) return@launch
            if (!favoriteToggleInFlight.add(track.id)) return@launch
            try {
                val next = container.libraryRepo.toggleFavorite(track)
                refreshLikeButton(track, next)
            } finally {
                favoriteToggleInFlight.remove(track.id)
            }
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUrl?.let { android.net.Uri.parse(it) })
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri("echo://track/$id")
            .setMediaMetadata(metadata)
            .build()
    }

    private fun MediaItem.toTrack(): Track = Track(
        id = mediaId,
        title = mediaMetadata.title?.toString().orEmpty(),
        artist = mediaMetadata.artist?.toString().orEmpty(),
        album = mediaMetadata.albumTitle?.toString(),
        artworkUrl = mediaMetadata.artworkUri?.toString(),
    )

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        session?.run { player.removeListener(sessionPlayerListener); player.release(); release() }
        serviceScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        session = null
        super.onDestroy()
    }

    companion object {
        const val PLAY_PAUSE = 1
        const val NEXT = 2
        const val PREVIOUS = 3
    }
}

/** Handles transport and like actions from the notification / lock screen. */
class PlaybackActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_TRANSPORT = "com.howdy.echowave.action.TRANSPORT"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.getIntExtra("action", 0)
        val container = (context.applicationContext as EchoWaveApp).container
        val playback = container.playback
        when (action) {
            PlaybackService.PLAY_PAUSE -> playback.toggle()
            PlaybackService.NEXT -> playback.next()
            PlaybackService.PREVIOUS -> playback.previous()
        }
    }
}

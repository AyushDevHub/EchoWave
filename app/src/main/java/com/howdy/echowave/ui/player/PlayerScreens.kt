package com.howdy.echowave.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToLong
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.howdy.echowave.R
import com.howdy.echowave.core.common.formatDuration
import com.howdy.echowave.data.remote.lyrics.LrcLine
import com.howdy.echowave.domain.model.PlaybackState
import com.howdy.echowave.domain.model.RepeatMode
import com.howdy.echowave.ui.components.TrackArtwork
import com.howdy.echowave.ui.components.TrackRow

@Composable
fun MiniPlayer(
    state: PlaybackState,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
) {
    val track = state.currentTrack
    if (track == null) {
        // Keep the bottom chrome at the same height before and after a track starts.
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.isBuffering) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(18.dp))
                else Icon(Icons.Default.MusicNote, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(10.dp))
                Text(
                    state.error ?: if (state.isBuffering) "Loading…" else "Not playing",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }
    val progress = if (state.durationMs > 0) {
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else 0f
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).height(58.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(58.dp).clickable(onClick = onOpen)
                .padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val progressColor = MaterialTheme.colorScheme.primary
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                TrackArtwork(
                    url = track.artworkUrl,
                    description = "Artwork for ${track.title}",
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
                )
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 2.dp.toPx()
                    drawArc(
                        color = Color.White.copy(alpha = 0.22f), startAngle = -90f,
                        sweepAngle = 360f, useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke),
                    )
                    drawArc(
                        color = progressColor, startAngle = -90f,
                        sweepAngle = 360f * progress, useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    if (state.isBuffering) "Buffering… • ${track.artist}" else track.artist,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
            }
            IconButton(onClick = onToggle, modifier = Modifier.size(44.dp)) {
                Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
            }
            IconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next track",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun NowPlayingScreen(
    state: PlaybackState,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: (Boolean) -> Unit,
    onRepeat: (RepeatMode) -> Unit,
    onRetry: () -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onEchoThis: () -> Unit = {},
    onPlayQueueAt: (Int) -> Unit = {},
    onRefreshQueue: () -> Unit = {},
    onMoveInQueue: ((Int, Int) -> Unit)? = null,
    playlists: List<com.howdy.echowave.domain.model.Playlist> = emptyList(),
    onCreateAndAdd: (String) -> Unit = {},
    onAddToPlaylist: (Long) -> Unit = {},
    onDownload: () -> Unit = {},
    lyrics: LyricsUiState = LyricsUiState(),
    onRetryLyrics: () -> Unit = {},
    onBack: () -> Unit = {},
    onVolumeChange: (Float) -> Unit = {},
) {
    val lyricPositionMs by produceState(
        initialValue = state.positionMs,
        key1 = state.positionMs,
        key2 = state.isPlaying,
    ) {
        if (state.isPlaying) {
            val basePositionMs = state.positionMs
            val anchorFrameNanos = withFrameNanos { it }
            while (true) {
                withFrameNanos { frameNanos ->
                    value = basePositionMs + (frameNanos - anchorFrameNanos).coerceAtLeast(0L) / 1_000_000L
                }
            }
        } else {
            value = state.positionMs
        }
    }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    val track = state.currentTrack
    // Lyric timestamps can extend past a track's duration. Seeking to the
    // exact end fires Media3's ENDED event and advances the queue.
    val seekFromLyrics: (Long) -> Unit = { requestedMs ->
        val duration = track?.durationMs?.takeIf { it > 0L }
            ?: state.durationMs.takeIf { it > 0L }
        if (duration != null) {
            // Invalid provider timestamps must not be clamped to the end;
            // doing so triggers Media3's ended event and advances the queue.
            val lastSafePosition = (duration - 5_000L).coerceAtLeast(0L)
            if (requestedMs in 0L..lastSafePosition) onSeek(requestedMs)
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (track != null) {
            TrackArtwork(
                url = track.artworkUrl,
                description = null,
                modifier = Modifier.fillMaxSize().blur(42.dp).graphicsLayer { alpha = 0.34f },
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.42f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.68f),
                        ),
                    ),
                ),
            )
        }
        Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to EchoWave",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                "Now Playing",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { queueOpen = true }, modifier = Modifier.size(42.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Up next",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (track == null) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text("Nothing playing", style = MaterialTheme.typography.headlineSmall)
                Text("Search for a song and start listening.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            PlayerPage(
                state = state,
                onToggle = onToggle,
                onNext = onNext,
                onPrev = onPrev,
                onSeek = onSeek,
                onShuffle = onShuffle,
                onRepeat = onRepeat,
                onRetry = onRetry,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onEchoThis = onEchoThis,
                onAddToPlaylist = { addOpen = true },
                onDownload = onDownload,
                lyrics = lyrics,
                lyricPositionMs = lyricPositionMs,
                onOpenLyrics = { lyricsOpen = true },
                onLyricTap = seekFromLyrics,
                onRetryLyrics = onRetryLyrics,
                onVolumeChange = onVolumeChange,
            )
        }
        }
    }

    if (addOpen && track != null) {
        com.howdy.echowave.ui.library.AddToPlaylistDialog(
            track = track,
            playlists = playlists,
            onCreateAndAdd = { onCreateAndAdd(it); addOpen = false },
            onAdd = { onAddToPlaylist(it); addOpen = false },
            onDismiss = { addOpen = false },
        )
    }

    if (lyricsOpen && track != null) {
        FullscreenLyrics(
            track = track,
            state = lyrics,
            positionMs = lyricPositionMs,
            durationMs = state.durationMs,
            onSeek = seekFromLyrics,
            onBack = { lyricsOpen = false },
            onRetry = onRetryLyrics,
        )
    }

    if (queueOpen && track != null) {
        val playingTrack = track
        ModalBottomSheet(
            onDismissRequest = { queueOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Up next", style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = onRefreshQueue, enabled = !state.isLoadingNext) {
                        if (state.isLoadingNext) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = "Refresh queue")
                    }
                }
                state.nextTracksMessage?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                }
                if (state.queue.isEmpty()) {
                    Text("Your queue is empty.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                } else {
                    val upcoming = state.queue.drop((state.queueIndex + 1).coerceAtMost(state.queue.size))
                    val listState = rememberLazyListState()
                    var activeDragIndex by remember { mutableStateOf<Int?>(null) }
                    var dragDeltaY by remember { mutableFloatStateOf(0f) }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        item(key = "playing-${playingTrack.id}") {
                            TrackRow(track = playingTrack, onClick = {}, trailing = {
                                Text("PLAYING", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 8.dp))
                            })
                        }
                        itemsIndexed(
                            items = upcoming,
                            key = { _, item -> item.id },
                        ) { index, item ->
                            val queueIndex = state.queueIndex + 1 + index
                            val isPlaying = false
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { _ ->
                                                if (!isPlaying) {
                                                    activeDragIndex = index
                                                    dragDeltaY = 0f
                                                }
                                            },
                                            onDrag = { change, amount ->
                                                if (activeDragIndex == null || isPlaying) return@detectDragGestures
                                                change.consume()
                                                dragDeltaY += amount.y
                                            },
                                            onDragEnd = {
                                                val from = activeDragIndex
                                                activeDragIndex = null
                                                val to = from ?: return@detectDragGestures
                                                val startY = listState.layoutInfo.visibleItemsInfo
                                                    .firstOrNull { it.index == from + 1 }
                                                    ?.let { it.offset + it.size / 2f }
                                                val finalY = (startY ?: return@detectDragGestures) + dragDeltaY
                                                dragDeltaY = 0f
                                                val target = listState.layoutInfo.visibleItemsInfo
                                                    .filter { it.index > 0 }
                                                    .minByOrNull { Math.abs((it.offset + it.size / 2f) - finalY) }
                                                    ?.index?.minus(1)
                                                        ?: from
                                                if (from != target) {
                                                    onMoveInQueue?.invoke(from, target)
                                                }
                                            },
                                            onDragCancel = {
                                                activeDragIndex = null
                                                dragDeltaY = 0f
                                            },
                                        )
                                    },
                            ) {
                                TrackRow(
                                    track = item,
                                    onClick = { onPlayQueueAt(queueIndex); queueOpen = false },
                                    trailing = {
                                        Icon(Icons.Default.DragHandle, contentDescription = "Drag to reorder",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerPage(
    state: PlaybackState,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: (Boolean) -> Unit,
    onRepeat: (RepeatMode) -> Unit,
    onRetry: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onEchoThis: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onDownload: () -> Unit = {},
    lyrics: LyricsUiState,
    lyricPositionMs: Long,
    onOpenLyrics: () -> Unit,
    onLyricTap: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onVolumeChange: (Float) -> Unit = {},
) {
    val track = state.currentTrack ?: return
    val navBarInset = with(LocalDensity.current) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
      // Short screens get a tighter player and a scroll fallback so the
      // transport row can never be clipped out of reach.
      val compact = maxHeight < 720.dp
      val coverSize = minOf(
          (maxWidth - 40.dp) * 0.66f,
          (maxHeight - (if (compact) 460.dp else 530.dp) - navBarInset)
              .coerceAtLeast(if (compact) 100.dp else 130.dp),
      )
      Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.fillMaxWidth().weight(1f)
                .then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        // Keep the artwork and controls anchored while playback status changes.
        // A fixed slot prevents loading, queue, and error messages from resizing the player.
        Box(
            Modifier.fillMaxWidth().height(if (compact) 28.dp else 40.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            when {
                state.error != null -> Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(state.error, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                }
                state.nextTracksMessage != null -> Text(
                    state.nextTracksMessage,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.isBuffering || state.isLoadingNext -> Text(
                    if (state.isBuffering) "Loading…" else "Finding next songs…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        var dragDistance by remember(track.id) { mutableFloatStateOf(0f) }
        val coverOffset by animateFloatAsState(
            targetValue = dragDistance,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "coverSwipeReturn",
        )
        AnimatedContent(
            targetState = track,
            transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(220)) },
            label = "albumCoverTransition",
            modifier = Modifier.width(coverSize).aspectRatio(1f)
                .shadow(28.dp, RoundedCornerShape(28.dp), ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                .clip(RoundedCornerShape(28.dp))
                .graphicsLayer {
                    translationX = coverOffset.coerceIn(-size.width * 0.12f, size.width * 0.12f)
                    rotationZ = (coverOffset / 35f).coerceIn(-5f, 5f)
                }
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragDistance += amount
                        },
                        onDragEnd = {
                            when {
                                dragDistance < -72.dp.toPx() -> onNext()
                                dragDistance > 72.dp.toPx() -> onPrev()
                            }
                            dragDistance = 0f
                        },
                        onDragCancel = { dragDistance = 0f },
                    )
                },
        ) { coverTrack ->
            TrackArtwork(
                url = coverTrack.artworkUrl,
                description = "Album artwork for ${coverTrack.title}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        Text(
            track.title,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            track.artist,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        val actionSize = if (compact) 40.dp else 48.dp
        val actionIconSize = if (compact) 18.dp else 22.dp
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            TrackActionButton(
                icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                onClick = onToggleFavorite,
                active = isFavorite,
                buttonSize = actionSize,
                iconSize = actionIconSize,
            )
            TrackActionButton(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = "Add to playlist",
                onClick = onAddToPlaylist,
                buttonSize = actionSize,
                iconSize = actionIconSize,
            )
            TrackActionButton(
                icon = Icons.Default.AutoAwesome,
                contentDescription = "Echo This: find similar music",
                onClick = onEchoThis,
                buttonSize = actionSize,
                iconSize = actionIconSize,
            )
            TrackActionButton(
                icon = Icons.Default.Download,
                contentDescription = "Download track",
                onClick = onDownload,
                buttonSize = actionSize,
                iconSize = actionIconSize,
            )
        }

        Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        LyricsPreview(
            state = lyrics,
            positionMs = lyricPositionMs,
            durationMs = state.durationMs,
            onOpen = onOpenLyrics,
            onSeek = onLyricTap,
            onRetry = onRetryLyrics,
            previewHeight = if (compact) 44.dp else 96.dp,
        )
        Spacer(Modifier.height(if (compact) 3.dp else 5.dp))
        PlaybackScrubber(
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            onSeek = onSeek,
            scrubberHeight = if (compact) 26.dp else 30.dp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(state.positionMs), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatDuration(state.durationMs.takeIf { it > 0 }), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(if (compact) 4.dp else 6.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            IconButton(
                onClick = { onShuffle(!state.shuffleEnabled) },
                modifier = Modifier.size(if (compact) 40.dp else 46.dp),
            ) {
                Icon(Icons.Default.Shuffle, "Shuffle",
                    tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                IconButton(onClick = onPrev, modifier = Modifier.size(if (compact) 44.dp else 52.dp)) {
                    Icon(Icons.Default.SkipPrevious, "Previous track",
                        modifier = Modifier.size(if (compact) 28.dp else 32.dp))
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 10.dp,
                    modifier = Modifier.size(if (compact) 64.dp else 76.dp).clickable(onClick = onToggle)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(if (compact) 30.dp else 36.dp))
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(if (compact) 44.dp else 52.dp)) {
                    Icon(Icons.Default.SkipNext, "Next track",
                        modifier = Modifier.size(if (compact) 28.dp else 32.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                onRepeat(when (state.repeatMode) {
                    RepeatMode.OFF -> RepeatMode.ALL
                    RepeatMode.ALL -> RepeatMode.ONE
                    RepeatMode.ONE -> RepeatMode.OFF
                })
            }, modifier = Modifier.size(if (compact) 40.dp else 46.dp)) {
                Icon(if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    "Repeat", tint = if (state.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
        Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                value = state.volume,
                onValueChange = { onVolumeChange(it) },
                valueRange = 0f..1f,
                steps = 20,
                modifier = Modifier.width(200.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        WavyStrip(
            seed = track.id,
            playing = state.isPlaying,
            height = if (compact) 88.dp else 136.dp,
        )
    }
    }
}

@Composable
private fun TrackActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    buttonSize: Dp = 52.dp,
    iconSize: Dp = 24.dp,
) {
    val containerColor = if (active) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (active) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.size(buttonSize),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun PlaybackScrubber(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    scrubberHeight: Dp = 30.dp,
) {
    var draggingProgress by remember { mutableStateOf<Float?>(null) }
    val progress = draggingProgress ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    Canvas(
        Modifier.fillMaxWidth().height(scrubberHeight)
            .pointerInput(durationMs) {
                detectTapGestures { tap ->
                    if (durationMs > 0 && size.width > 0) {
                        val frac = (tap.x / size.width).coerceIn(0f, 1f)
                        onSeek((frac * durationMs).toLong().coerceIn(0L, durationMs))
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (durationMs > 0 && size.width > 0) {
                            draggingProgress = (offset.x / size.width).coerceIn(0f, 1f)
                        }
                    },
                    onDragEnd = {
                        draggingProgress?.let { frac ->
                            onSeek((frac * durationMs).toLong().coerceIn(0L, durationMs))
                        }
                        draggingProgress = null
                    },
                    onDragCancel = {
                        draggingProgress = null
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        if (durationMs > 0 && size.width > 0) {
                            val current = draggingProgress ?: progress
                            val deltaFrac = dragAmount / size.width
                            draggingProgress = (current + deltaFrac).coerceIn(0f, 1f)
                        }
                    },
                )
            }
            .semantics {
                contentDescription = "Playback progress"
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            },
    ) {
        val y = size.height / 2f
        val thumbX = size.width * progress
        val stroke = 3.dp.toPx()
        drawLine(inactiveColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
        if (thumbX > 0f) drawLine(activeColor, Offset(0f, y), Offset(thumbX, y), strokeWidth = stroke, cap = StrokeCap.Round)
        drawCircle(activeColor, radius = if (draggingProgress != null) 8.dp.toPx() else 6.dp.toPx(), center = Offset(thumbX, y))
    }
}

@Composable
private fun LyricsPreview(
    state: LyricsUiState,
    positionMs: Long,
    durationMs: Long,
    onOpen: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    previewHeight: Dp = 104.dp,
) {
    val lines = state.lines
    val activeIndex = lines?.let {
        com.howdy.echowave.data.remote.lyrics.currentLrcIndex(it, positionMs)
    } ?: -1
    val previewIndex = when {
        lines.isNullOrEmpty() -> -1
        activeIndex >= 0 -> activeIndex
        else -> 0
    }
    // Fixed height: line flips crossfade inside these bounds, so the
    // scrubber and controls below never bounce when lyrics grow.
    Column(
        Modifier.fillMaxWidth().height(previewHeight)
            .clickable(onClick = onOpen)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        when {
            state.loading -> Text(
                "Finding lyrics…",
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            lines.isNullOrEmpty() -> Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    state.error ?: "Lyrics unavailable",
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onRetry) { Text("Retry") }
            }
            else -> {
                // 1 past + active + 2 next: active leads, upcoming drifts
                // in blurred until their turn (own implementation).
                val indices = (-1..1).map { previewIndex + it }
                    .filter { it in lines.indices }
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    indices.forEach { idx ->
                        val line = lines[idx]
                        val distance = (idx - previewIndex).coerceAtLeast(0)
                        val lineAlpha by animateFloatAsState(
                            targetValue = when {
                                idx < previewIndex -> 0.45f
                                distance == 0 -> 1f
                                distance == 1 -> 0.6f
                                else -> 0.38f
                            },
                            animationSpec = tween(90),
                            label = "previewLyricAlpha",
                        )
                        val lineScale by animateFloatAsState(
                            targetValue = if (idx == previewIndex) 1.08f else 0.96f,
                            animationSpec = tween(100),
                            label = "previewLyricScale",
                        )
                        Box(
                            Modifier.fillMaxWidth()
                                .graphicsLayer {
                                    alpha = lineAlpha
                                    scaleX = lineScale
                                    scaleY = lineScale
                                },
                        ) {
                            AppleLyricLine(
                                line = line,
                                nextLineMs = lines.getOrNull(idx + 1)?.ms,
                                positionMs = positionMs,
                                active = idx == previewIndex,
                                textStyle = if (idx == previewIndex) MaterialTheme.typography.titleMedium
                                else MaterialTheme.typography.bodyMedium,
                                durationMs = durationMs,
                                onSeek = onSeek,
                                karaoke = idx == previewIndex,
                                seekable = false,
                                centerContent = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppleLyricLine(
    line: LrcLine,
    nextLineMs: Long?,
    positionMs: Long,
    active: Boolean,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineSmall,
    durationMs: Long = 0L,
    onSeek: (Long) -> Unit = {},
    karaoke: Boolean = true,
    seekable: Boolean = true,
    centerContent: Boolean = false,
) {
    // Karaoke word-by-word: the sounding word pops with kinetic scale and
    // the primary glow; sung words stay bright, upcoming words stay dim.
    // No per-character split — one fluid highlight step per word.
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = if (active) 0.42f else 0.30f)
    val sung = MaterialTheme.colorScheme.onSurface
    val glow = MaterialTheme.colorScheme.primary
    if (line.words.isEmpty() || !karaoke) {
        Text(
            line.text,
            style = textStyle,
            color = if (active) MaterialTheme.colorScheme.onSurface else dim,
            textAlign = if (centerContent) TextAlign.Center else TextAlign.Start,
            modifier = if (seekable) Modifier.fillMaxWidth().clickable { onSeek(line.ms) }
                else Modifier.fillMaxWidth(),
        )
        return
    }
    val activeWord = if (active) com.howdy.echowave.data.remote.lyrics
        .currentLrcWordIndex(line.words, positionMs) else -1
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(
            6.dp,
            if (centerContent) Alignment.CenterHorizontally else Alignment.Start,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        line.words.forEachIndexed { wordIndex, word ->
            val isActiveWord = active && wordIndex == activeWord
            val isPast = active && wordIndex < activeWord
            val scale by animateFloatAsState(
                targetValue = if (isActiveWord) 1.07f else 1f,
                animationSpec = tween(55),
                label = "karaokeWordScale",
            )
            val alpha by animateFloatAsState(
                targetValue = when {
                    isActiveWord -> 1f
                    isPast -> 0.95f
                    active -> 0.55f
                    else -> 0.4f
                },
                animationSpec = tween(50),
                label = "karaokeWordAlpha",
            )
            val wordColor by animateColorAsState(
                targetValue = when {
                    isActiveWord -> glow
                    isPast -> sung
                    else -> dim
                },
                animationSpec = tween(45),
                label = "karaokeWordColor",
            )
            val content = remember(word.text, isActiveWord, isPast, active, wordColor) {
                buildAnnotatedString {
                    when {
                        isActiveWord -> withStyle(
                            SpanStyle(
                                color = wordColor,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(wordColor.copy(alpha = 0.92f), Offset.Zero, 18f),
                            ),
                        ) { append(word.text) }
                        isPast -> withStyle(
                            SpanStyle(color = wordColor, fontWeight = FontWeight.SemiBold),
                        ) { append(word.text) }
                        else -> withStyle(SpanStyle(color = wordColor)) { append(word.text) }
                    }
                }
            }
            Text(
                content,
                style = textStyle,
                modifier = Modifier
                    .graphicsLayer {
                        this.alpha = alpha
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (seekable) Modifier.clickable { onSeek(word.ms) } else Modifier)
                    .padding(horizontal = 2.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun FullscreenLyrics(
    track: com.howdy.echowave.domain.model.Track,
    state: LyricsUiState,
    positionMs: Long,
    durationMs: Long = 0L,
    onSeek: (Long) -> Unit = {},
    onBack: () -> Unit,
    onRetry: () -> Unit,
) {
    val lines = state.lines
    val activeIndex = lines?.let {
        com.howdy.echowave.data.remote.lyrics.currentLrcIndex(it, positionMs)
    } ?: -1
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // EchoMusic-style follow: keep the sounding line centered with a
    // spring scroll; line highlight itself crossfades via scale+alpha
    // below (own implementation, no blur transition).
    androidx.compose.runtime.LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) runCatching {
            listState.animateScrollToItem(
                (activeIndex - 2).coerceAtLeast(0),
                scrollOffset = -120,
            )
        }
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.background,
                ),
            ),
        ),
    ) {
        TrackArtwork(
            url = track.artworkUrl,
            description = null,
            modifier = Modifier.fillMaxSize().blur(36.dp).graphicsLayer { alpha = 0.46f },
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.48f),
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.88f),
                ),
            ),
        ))
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to player")
                }
                TrackArtwork(track.artworkUrl, "Artwork for ${track.title}",
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium)
                    Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.Close, contentDescription = "Close lyrics")
                }
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Finding lyrics…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                lines.isNullOrEmpty() -> Column(
                    Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.error ?: "No lyrics found for this track.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onRetry) { Text("Try again") }
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 28.dp, bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    itemsIndexed(lines, key = { index, line -> "${line.ms}-${line.text.hashCode()}-$index" }) { index, line ->
                        val active = index == activeIndex || activeIndex < 0 && index == 0
                        val scale by animateFloatAsState(
                            targetValue = if (active) 1.04f else 0.96f,
                            animationSpec = spring(
                                stiffness = Spring.StiffnessLow,
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                            ),
                            label = "fullscreenLyricScale",
                        )
                        val alpha by animateFloatAsState(
                            targetValue = if (active) 1f else 0.45f,
                            animationSpec = tween(100),
                            label = "fullscreenLyricAlpha",
                        )
                        Box(Modifier.fillMaxWidth().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }) {
                            AppleLyricLine(
                                line = line,
                                nextLineMs = lines.getOrNull(index + 1)?.ms,
                                positionMs = positionMs,
                                active = active,
                                textStyle = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                ),
                                durationMs = durationMs,
                                onSeek = onSeek,
                                karaoke = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Layered water waves at the bottom edge.
 * They flow only while playback is active and hold their last frame on pause.
 */
@Composable
fun WavyStrip(seed: String, playing: Boolean, height: Dp = 136.dp) {
    // Advance from the previous frame so pausing and resuming never snaps the
    // motion. Phase is kept across track changes; only the drift morphs.
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var lastFrame = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val deltaSeconds = ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrame = now
                // Integer wave multipliers make this wrap seamless.
                phase = (phase + deltaSeconds * WAVE_PHASE_PER_SECOND) % 1f
            }
        }
    }
    val targetDrift = remember(seed) { (seed.hashCode() and 0xFFFF) / 65535f }
    // Morph between tracks instead of jumping to a new crest shape.
    val drift by animateFloatAsState(
        targetValue = targetDrift,
        animationSpec = tween(durationMillis = 1400),
        label = "waveDrift",
    )
    val active = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.tertiary
    val density = LocalDensity.current
    val navBarInset = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }

    Canvas(Modifier.fillMaxWidth().height(height + navBarInset)) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val navPx = with(density) { navBarInset.toPx() }
        val usableHeight = (size.height - navPx).coerceAtLeast(1f)
        val waterBase = usableHeight * 0.46f
        val waterSegments = 120

        fun crestY(t: Float, layer: Int): Float =
            waveCrestY(
                t = t,
                layer = layer,
                phase = phase,
                drift = drift,
                usableHeight = usableHeight,
                waterBase = waterBase,
            )

        fun buildWave(layer: Int): Pair<Path, Path> {
            val line = Path()
            val fill = Path()
            line.moveTo(0f, crestY(0f, layer))
            fill.moveTo(0f, crestY(0f, layer))
            for (i in 1..waterSegments) {
                val x = size.width * i / waterSegments
                val y = crestY(i / waterSegments.toFloat(), layer)
                line.lineTo(x, y)
                fill.lineTo(x, y)
            }
            fill.lineTo(size.width, size.height)
            fill.lineTo(0f, size.height)
            fill.close()
            return line to fill
        }

        // Soft ambient light so the water layers blend into the background.
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.45f to active.copy(alpha = 0.04f),
                0.8f to accent.copy(alpha = 0.09f),
                1f to active.copy(alpha = 0.10f),
                startY = 0f,
                endY = size.height,
            ),
        )

        // Three slow, overlapping water layers, back to front.
        for (layer in 0..2) {
            val (line, fill) = buildWave(layer)
            val crest = crestY(0f, layer)
            drawPath(
                fill,
                Brush.verticalGradient(
                    0f to accent.copy(alpha = 0.15f + layer * 0.03f),
                    0.3f to accent.copy(alpha = 0.05f + layer * 0.02f),
                    1f to active.copy(alpha = 0.08f + layer * 0.05f),
                    startY = crest - usableHeight * 0.03f,
                    endY = size.height,
                ),
            )
            // Layered rims give each swell a wet, luminous edge.
            drawPath(
                line,
                accent.copy(alpha = 0.05f + layer * 0.015f),
                style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round),
            )
            drawPath(
                line,
                accent.copy(alpha = 0.10f + layer * 0.03f),
                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
            )
            drawPath(
                line,
                accent.copy(alpha = 0.22f + layer * 0.05f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
            drawPath(
                line,
                accent.copy(alpha = 0.58f + layer * 0.10f),
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

/** Synced-lyrics sheet: highlights the active line and follows it. Tap a word to jump. */
@Composable
fun LyricsSheet(
    title: String?,
    state: LyricsUiState,
    positionMs: Long,
    durationMs: Long = 0L,
    onSeek: (Long) -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val lines = state.lines
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Text(
            title ?: "Lyrics",
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        when {
            state.loading -> Text(
                "Finding lyrics…",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            lines == null -> Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(state.error ?: "No lyrics found for this track.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onRetry) { Text("Try again") }
            }
            else -> {
                val current = com.howdy.echowave.data.remote.lyrics.currentLrcIndex(lines, positionMs)
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                androidx.compose.runtime.LaunchedEffect(current) {
                    if (current >= 0) {
                        runCatching {
                            listState.animateScrollToItem((current - 2).coerceAtLeast(0))
                        }
                    }
                }
                androidx.compose.foundation.lazy.LazyColumn(state = listState) {
                    items(lines.size, key = { i -> "${lines[i].ms}-${lines[i].text.hashCode()}-$i" }) { i ->
                        val active = i == current
                        val line = lines[i]
                        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                            AppleLyricLine(
                                line = line,
                                nextLineMs = lines.getOrNull(i + 1)?.ms,
                                positionMs = positionMs,
                                active = active,
                                textStyle = if (active) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                                else MaterialTheme.typography.bodyMedium,
                                durationMs = durationMs,
                                onSeek = onSeek,
                            )
                        }
                    }
                }
            }
        }
    }
}

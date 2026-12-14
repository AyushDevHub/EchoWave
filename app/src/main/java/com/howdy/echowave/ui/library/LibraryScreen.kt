package com.howdy.echowave.ui.library

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.howdy.echowave.EchoWaveApp
import com.howdy.echowave.data.download.DownloadProgress
import com.howdy.echowave.data.local.DownloadedTrackEntity
import com.howdy.echowave.domain.repository.LocalAudioRepository
import com.howdy.echowave.data.local.SettingsRepository
import com.howdy.echowave.domain.model.Playlist
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.ui.components.TrackArtwork
import com.howdy.echowave.ui.components.EchoSearchField
import com.howdy.echowave.ui.components.TrackRow
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    onPlay: (List<Track>, Int) -> Unit,
    vm: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(
            (LocalContext.current.applicationContext as EchoWaveApp).container.libraryRepo,
            (LocalContext.current.applicationContext as EchoWaveApp).container.localAudioRepo,
        ),
    ),
) {
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val localAudio by vm.localAudio.collectAsState()
    val container = (LocalContext.current.applicationContext as EchoWaveApp).container
    val downloadManager = container.downloadManager
    val downloads by downloadManager.downloads.collectAsState(emptyMap())
    val offlineEntries by downloadManager.offlineEntries.collectAsState()
    val managedBytes by downloadManager.managedBytes.collectAsState()
    val capBytes by container.settingsRepo.autoDownloadCapBytes.collectAsState(
        initial = SettingsRepository.DEFAULT_AUTO_DOWNLOAD_CAP_BYTES,
    )
    val managedByName = remember(offlineEntries) {
        offlineEntries.associateBy { File(it.filePath).name }
    }
    val capReached = capBytes > 0L && managedBytes >= capBytes
    val scope = rememberCoroutineScope()
    var offlineNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            offlineNowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000L)
        }
    }
    var showCreate by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var deletingLocalTrack by remember { mutableStateOf<Track?>(null) }
    var newName by remember { mutableStateOf("") }
    var downloadSearchQuery by remember { mutableStateOf("") }
    var offlineTab by rememberSaveable { mutableStateOf(OfflineTab.DOWNLOADS) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(Unit) { vm.refreshLocalAudio() }
    // When a download finishes, re-scan local audio so the completed track appears in the On Device list.
    var seenCompletedKeys by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(Unit) {
        downloadManager.downloads.collect { downloadsMap ->
            val completedKeys = downloadsMap.values
                .filter { it.isFinished }
                .map { it.key }
                .toSet()
            val newlyCompleted = completedKeys - seenCompletedKeys
            if (newlyCompleted.isNotEmpty()) {
                seenCompletedKeys += newlyCompleted
                vm.refreshLocalAudio()
            }
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importLocalAudio(uris.map { it.toString() })
    }
    // On-device lists are computed once per recomposition so the header, tabs
    // and rows all agree on counts and queue order.
    val query = downloadSearchQuery.lowercase()
    fun managedFor(track: Track): DownloadedTrackEntity? =
        managedByName[track.id.removePrefix(LocalAudioRepository.TRACK_ID_PREFIX)]
    val filteredTracks = localAudio.tracks.filter { track ->
        query.isEmpty() ||
            track.title.lowercase().contains(query) ||
            track.artist.lowercase().contains(query) ||
            (track.album?.lowercase()?.contains(query) == true)
    }
    val downloadTracks = filteredTracks.filter {
        val managed = managedFor(it)
        managed != null && managed.cacheExpiresAtMs == null
    }.sortedByDescending { managedFor(it)?.downloadedAt ?: 0L }
    val cacheTracks = filteredTracks.filter {
        managedFor(it)?.cacheExpiresAtMs != null
    }.sortedBy { managedFor(it)?.cacheExpiresAtMs ?: Long.MAX_VALUE }
    val importedTracks = filteredTracks.filter { managedFor(it) == null }
    val activeDownloads = downloads.values.filter { !it.isFinished && it.error == null }
    val onDeviceCount = downloadTracks.size + cacheTracks.size + importedTracks.size
    selectedPlaylist?.let { playlist ->
        PlaylistDetailScreen(playlist, vm, { selectedPlaylist = null }, onPlay)
        return
    }
    var section by rememberSaveable { mutableStateOf(LibrarySection.PLAYLISTS) }
    Column(Modifier.fillMaxSize()) {
        val subtitle = when (section) {
            LibrarySection.PLAYLISTS ->
                "${playlists.size} ${if (playlists.size == 1) "playlist" else "playlists"}"
            LibrarySection.FAVORITES ->
                "${favorites.size} ${if (favorites.size == 1) "favorite" else "favorites"}"
            LibrarySection.HISTORY -> "${history.size} recently played"
            LibrarySection.DOWNLOADS ->
                "$onDeviceCount ${if (onDeviceCount == 1) "song" else "songs"} on this device"
        }
        val addingAudio = section == LibrarySection.DOWNLOADS
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Your Library", style = MaterialTheme.typography.headlineLarge)
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            // Contextual action: add audio on the On device tab, new playlist elsewhere.
            Surface(
                onClick = {
                    if (addingAudio) audioPicker.launch(arrayOf("audio/*")) else showCreate = true
                },
                enabled = !(addingAudio && localAudio.importing),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (addingAudio && localAudio.importing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = if (addingAudio) "Add audio from device" else "New playlist",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(4.dp),
        ) {
            LibrarySection.entries.forEach { tab ->
                val selected = section == tab
                Surface(
                    onClick = { section = tab },
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(tab.label, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(vertical = 11.dp))
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            when (section) {
                LibrarySection.PLAYLISTS -> {
                    if (playlists.isEmpty()) item {
                        LibraryEmptyState("Start your collection", "Create a playlist and keep your favorite tracks together.")
                    } else items(playlists, key = { "playlist-${it.id}" }) { playlist ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                                .clickable { selectedPlaylist = playlist },
                        ) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.LibraryMusic, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                                }
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${playlist.trackCount} tracks", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton(onClick = { vm.deletePlaylist(playlist.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete ${playlist.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                LibrarySection.FAVORITES -> {
                    if (favorites.isEmpty()) item {
                        LibraryEmptyState("Songs you love", "Tap the heart on any track to save it here.")
                    } else items(favorites.indices.toList(), key = { "favorite-${favorites[it].id}" }) { i ->
                        TrackRow(favorites[i], onClick = { onPlay(favorites, i) }) {
                            IconButton(onClick = { vm.toggle(favorites[i]) }) {
                                Icon(Icons.Default.Favorite, contentDescription = "Remove favorite",
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        LibraryRowDivider()
                    }
                }
                LibrarySection.HISTORY -> {
                    if (history.isEmpty()) item {
                        LibraryEmptyState("Your listening history", "Tracks you play will appear here.")
                    } else items(history.indices.toList(), key = { "history-${history[it].id}" }) { i ->
                        TrackRow(history[i], onClick = { onPlay(history, i) })
                        LibraryRowDivider()
                    }
                }
                LibrarySection.DOWNLOADS -> {
                    // ── Sub-tabs: Downloads / Cache / Imported ──
                    item(key = "offline-tabs") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OfflineTab.entries.forEach { tab ->
                                val selected = offlineTab == tab
                                val count = when (tab) {
                                    OfflineTab.DOWNLOADS -> downloadTracks.size
                                    OfflineTab.CACHE -> cacheTracks.size
                                    OfflineTab.IMPORTED -> importedTracks.size
                                }
                                Surface(
                                    onClick = { offlineTab = tab },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    contentColor = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(
                                        Modifier.padding(vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(tab.label, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            count.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(top = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Search ──
                    item(key = "offline-search") {
                        EchoSearchField(
                            value = downloadSearchQuery,
                            onValueChange = { downloadSearchQuery = it },
                            placeholder = "Search ${offlineTab.label.lowercase()}",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }

                    // ── Import status ──
                    if (localAudio.importing) {
                        item(key = "offline-import-progress") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    localAudio.importProgress ?: "Importing audio…",
                                    Modifier.padding(start = 10.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    localAudio.error?.let { error ->
                        item(key = "offline-import-error") {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        error,
                                        Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    TextButton(onClick = vm::refreshLocalAudio) { Text("Retry") }
                                }
                            }
                        }
                    }



                    when {
                        localAudio.loading -> item(key = "local-audio-loading") {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator(Modifier.size(28.dp))
                            }
                        }
                        else -> {
                            when (offlineTab) {
                                OfflineTab.DOWNLOADS -> {
                                    // Active downloads at the top of the Downloads tab.
                                    activeDownloads.forEach { progress ->
                                        item(key = "download-${progress.key}") {
                                            ModernDownloadProgressRow(
                                                progress = progress,
                                                onCancel = { downloadManager.cancelDownload(progress.key) },
                                            )
                                        }
                                    }
                                    if (capReached) {
                                        item(key = "offline-cap-banner") {
                                            Surface(
                                                color = MaterialTheme.colorScheme.errorContainer,
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                            ) {
                                                Column(Modifier.padding(16.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            Icons.Default.Info,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.size(20.dp).padding(end = 8.dp),
                                                        )
                                                        Column(Modifier.weight(1f)) {
                                                            Text(
                                                                "Storage cap reached",
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                            )
                                                            Text(
                                                                "Auto-cache and auto-download are paused. Manual downloads still work.",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                                modifier = Modifier.padding(top = 2.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (downloadTracks.isEmpty() && activeDownloads.isEmpty()) {
                                        if (downloadSearchQuery.isNotEmpty()) {
                                            item(key = "offline-downloads-search-empty") {
                                                ModernEmptyState(
                                                    icon = Icons.Default.SearchOff,
                                                    title = "No matching downloads",
                                                    subtitle = "Try a different artist, song, or album.",
                                                )
                                            }
                                        } else {
                                            item(key = "offline-downloads-empty") {
                                                ModernEmptyState(
                                                    icon = Icons.Default.Download,
                                                    title = "No downloads yet",
                                                    subtitle = "Songs you play to completion move here automatically.",
                                                )
                                            }
                                        }
                                    } else {
                                        item(key = "offline-downloads-header") {
                                            ModernSectionHeader(
                                                title = "Downloads",
                                                subtitle = "Saved on this device · Removed after 14 days without a play.",
                                            )
                                        }
                                        itemsIndexed(
                                            downloadTracks,
                                            key = { _, track -> "download-track-${track.id}" },
                                        ) { index, track ->
                                            ModernOfflineAudioRow(
                                                track = track,
                                                cacheExpiresAtMs = null,
                                                nowMs = offlineNowMs,
                                                onPlay = { onPlay(downloadTracks, index) },
                                                onKeep = {},
                                                onAddToPlaylist = {
                                                    addToPlaylistTrack = track
                                                    showAddToPlaylistDialog = true
                                                },
                                                onDelete = { deletingLocalTrack = track },
                                            )
                                        }
                                    }
                                }
                                OfflineTab.CACHE -> {
                                    if (cacheTracks.isEmpty()) {
                                        if (downloadSearchQuery.isNotEmpty()) {
                                            item(key = "offline-cache-search-empty") {
                                                ModernEmptyState(
                                                    icon = Icons.Default.HourglassEmpty,
                                                    title = "No matching cache",
                                                    subtitle = "Try a different artist, song, or album.",
                                                )
                                            }
                                        } else {
                                            item(key = "offline-cache-empty") {
                                                ModernEmptyState(
                                                    icon = Icons.Default.HourglassEmpty,
                                                    title = "No temporary cache",
                                                    subtitle = "Cache is created on first play and expires after 24 hours.",
                                                )
                                            }
                                        }
                                    } else {
                                        item(key = "offline-cache-header") {
                                            ModernSectionHeader(
                                                title = "Cache",
                                                subtitle = "Temporary offline copies · Expire 24 hours after first play.",
                                            )
                                        }
                                        itemsIndexed(
                                            cacheTracks,
                                            key = { _, track -> "cache-track-${track.id}" },
                                        ) { index, track ->
                                            val managed = managedFor(track)
                                            ModernOfflineAudioRow(
                                                track = track,
                                                cacheExpiresAtMs = managed?.cacheExpiresAtMs,
                                                nowMs = offlineNowMs,
                                                onPlay = { onPlay(cacheTracks, index) },
                                                onKeep = {
                                                    managed?.let { entity ->
                                                        scope.launch { downloadManager.promoteCache(entity.trackKey) }
                                                    }
                                                },
                                                onAddToPlaylist = {
                                                    addToPlaylistTrack = track
                                                    showAddToPlaylistDialog = true
                                                },
                                                onDelete = { deletingLocalTrack = track },
                                            )
                                        }
                                    }
                                }
                                OfflineTab.IMPORTED -> {
                                    if (importedTracks.isEmpty()) {
                                        if (downloadSearchQuery.isNotEmpty()) {
                                            item(key = "offline-imported-search-empty") {
                                                ModernEmptyState(
                                                    icon = Icons.Default.AudioFile,
                                                    title = "No matching imported audio",
                                                    subtitle = "Try a different artist, song, or album.",
                                                )
                                            }
                                        } else {
                                            item(key = "offline-imported-empty") {
                                                ModernEmptyState(
                                                    icon = Icons.Default.AudioFile,
                                                    title = "No imported audio",
                                                    subtitle = "Bring your own files in — they play offline, forever.",
                                                )
                                            }
                                            item(key = "offline-imported-cta") {
                                                Button(
                                                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                                    enabled = !localAudio.importing,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 32.dp, vertical = 4.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.Add,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Text("Add audio from device", Modifier.padding(start = 8.dp))
                                                }
                                            }
                                        }
                                    } else {
                                        item(key = "offline-imported-header") {
                                            ModernSectionHeader(
                                                title = "Imported",
                                                subtitle = "Audio you added from this device.",
                                            )
                                        }
                                        itemsIndexed(
                                            importedTracks,
                                            key = { _, track -> "imported-track-${track.id}" },
                                        ) { index, track ->
                                            ModernOfflineAudioRow(
                                                track = track,
                                                cacheExpiresAtMs = null,
                                                nowMs = offlineNowMs,
                                                onPlay = { onPlay(importedTracks, index) },
                                                onKeep = {},
                                                onAddToPlaylist = {
                                                    addToPlaylistTrack = track
                                                    showAddToPlaylistDialog = true
                                                },
                                                onDelete = { deletingLocalTrack = track },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        deletingLocalTrack?.let { track ->
            AlertDialog(
                onDismissRequest = { deletingLocalTrack = null },
                title = { Text("Remove offline audio?") },
                text = { Text("${track.title} will be deleted from EchoWave's app folder. Other copies are not affected.") },
                confirmButton = {
                    TextButton(onClick = {
                        vm.deleteLocalAudio(track.id)
                        deletingLocalTrack = null
                    }) { Text("Delete file") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingLocalTrack = null }) { Text("Cancel") }
                },
            )
        }
        if (showCreate) {
            AlertDialog(
                onDismissRequest = { showCreate = false },
                title = { Text("New playlist") },
                text = {
                    TextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("Name") },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.createPlaylist(newName)
                        newName = ""
                        showCreate = false
                    }) { Text("Create") }
                },
                dismissButton = {
                    TextButton(onClick = { showCreate = false }) { Text("Cancel") }
                },
            )
        }
        addToPlaylistTrack?.let { track ->
            AddToPlaylistDialog(
                track = track,
                playlists = playlists,
                selectedPlaylistId = selectedPlaylistId,
                onPlaylistSelected = { playlistId ->
                    vm.addToPlaylist(playlistId, track)
                    selectedPlaylistId = null
                    showAddToPlaylistDialog = false
                    addToPlaylistTrack = null
                },
                onDismiss = {
                    selectedPlaylistId = null
                    showAddToPlaylistDialog = false
                    addToPlaylistTrack = null
                },
                onCreatePlaylist = {
                    showAddToPlaylistDialog = false
                    showCreate = true
                },
            )
        }
    }
}

private enum class LibrarySection(val label: String) {
    PLAYLISTS("Playlists"), FAVORITES("Favorites"), HISTORY("History"), DOWNLOADS("On device"),
}

private enum class OfflineTab(val label: String) {
    DOWNLOADS("Downloads"), CACHE("Cache"), IMPORTED("Imported"),
}

@Composable
private fun LibraryEmptyState(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, modifier = Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LibraryRowDivider() {
    androidx.compose.material3.HorizontalDivider(
        Modifier.padding(start = 78.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    )
}

@Composable
private fun ModernSectionHeader(title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 8.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private fun formatCacheRemaining(expiresAtMs: Long, nowMs: Long): String {
    val remainingMs = expiresAtMs - nowMs
    return when {
        remainingMs <= 0L -> "Expiring now"
        remainingMs < 60L * 60L * 1000L ->
            "Expires in ${(remainingMs / 60_000L).coerceAtLeast(1L)}m"
        else -> "Expires in ${remainingMs / 3_600_000L}h"
    }
}

/** Minimalistic, card-based track row for Cache / Downloads / Imported. */
@Composable
private fun ModernOfflineAudioRow(
    track: Track,
    cacheExpiresAtMs: Long?,
    nowMs: Long,
    onPlay: () -> Unit,
    onKeep: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        onClick = onPlay,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackArtwork(
                url = track.artworkUrl,
                description = "Artwork for ${track.title}",
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)),
            )
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                Text(
                    track.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    listOfNotNull(track.artist.takeIf(String::isNotBlank), track.album)
                        .joinToString(" • "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (cacheExpiresAtMs != null) {
                    Text(
                        formatCacheRemaining(cacheExpiresAtMs, nowMs),
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            // A single overflow menu keeps the row calm and the title readable.
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Options for ${track.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (cacheExpiresAtMs != null) {
                        DropdownMenuItem(
                            text = { Text("Keep on device") },
                            onClick = { menuOpen = false; onKeep() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Add to playlist") },
                        onClick = { menuOpen = false; onAddToPlaylist() },
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Remove from device",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

/** Active download progress row — compact and clean. */
@Composable
private fun ModernDownloadProgressRow(
    progress: DownloadProgress,
    onCancel: () -> Unit,
) {
    val percent = progress.progressPercent.coerceIn(0, 100)
    val progressColor = MaterialTheme.colorScheme.primary
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                TrackArtwork(
                    url = progress.artworkUrl,
                    description = "Artwork for ${progress.title}",
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)),
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    progress.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    progress.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${percent}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = progressColor,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.weight(1f).padding(vertical = 2.dp),
                        color = progressColor,
                        trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
                        progress = percent / 100f,
                    )
                }
            }
            IconButton(onClick = onCancel) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Cancel download",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ModernEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(80.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AddToPlaylistDialog(
    track: Track,
    playlists: List<Playlist>,
    selectedPlaylistId: Long?,
    onPlaylistSelected: (Long) -> Unit,
    onDismiss: () -> Unit,
    onCreatePlaylist: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            Column(Modifier.width(256.dp)) {
                Text("Add “${track.title}” to:", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                // Option to create a new playlist first.
                TextButton(
                    onClick = { onCreatePlaylist(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("New playlist", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (playlists.isEmpty()) {
                    Text("No playlists yet. Create one to add tracks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    playlists.forEach { playlist ->
                        val selected = selectedPlaylistId == playlist.id
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { onPlaylistSelected(playlist.id) }
                                .padding(vertical = 10.dp)
                                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                else Color.Transparent),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(20.dp).padding(end = 8.dp)
                                    .background(if (selected) MaterialTheme.colorScheme.primary
                                    else Color.Transparent, CircleShape)
                                    .border(if (selected) 0.dp else 1.dp,
                                        MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Box(Modifier.size(10.dp)
                                        .background(MaterialTheme.colorScheme.onPrimary, CircleShape))
                                }
                            }
                            Text(playlist.name, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.weight(1f))
                            Text("${playlist.trackCount}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun PlaylistDetailScreen(
    playlist: Playlist,
    vm: LibraryViewModel,
    onBack: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
) {
    BackHandler(onBack = onBack)
    var retryKey by remember(playlist.id) { mutableIntStateOf(0) }
    val trackFlow = remember(playlist.id, retryKey) { vm.playlistTracksState(playlist.id) }
    val state by trackFlow.collectAsState(initial = PlaylistTracksUiState())
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to library")
            }
            Column(Modifier.weight(1f)) {
                Text(playlist.name, style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                Text("${state.tracks.size} tracks", color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.tracks.isNotEmpty()) Button(onClick = { onPlay(state.tracks, 0) }) { Text("Play all") }
        }
        Spacer(Modifier.height(8.dp))
        when {
            state.loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            state.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.error!!)
                TextButton(onClick = { retryKey++ }) { Text("Retry") }
            }
            state.tracks.isEmpty() -> Text("This playlist is empty. Add tracks from the player.")
            else -> LazyColumn {
                items(state.tracks.indices.toList(), key = { "pl-${state.tracks[it].id}-$it" }) { index ->
                    val track = state.tracks[index]
                    TrackRow(
                        track = track,
                        onClick = { onPlay(state.tracks, index) },
                        trailing = {
                            IconButton(onClick = { vm.removeFromPlaylist(playlist.id, track.id) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Remove from playlist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun FavoriteToggle(favorited: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle) {
        Icon(
            if (favorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (favorited) "Unfavorite" else "Favorite",
        )
    }
}

/** Add-to-playlist sheet used from Now Playing. */
@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<Playlist>,
    onCreateAndAdd: (String) -> Unit,
    onAdd: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            Column {
                if (playlists.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
                        items(playlists, key = { it.id }) { p ->
                            Text(
                                "${p.name} (${p.trackCount})",
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onAdd(p.id)
                                    onDismiss()
                                }.padding(vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                TextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("New playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreateAndAdd(newName) }) { Text("Create + add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

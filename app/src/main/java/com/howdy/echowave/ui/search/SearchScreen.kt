package com.howdy.echowave.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.howdy.echowave.EchoWaveApp
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.usecase.SearchTracksUseCase
import com.howdy.echowave.playback.PlaybackController
import com.howdy.echowave.ui.components.AppLogo
import com.howdy.echowave.ui.components.TrackArtwork
import kotlinx.coroutines.launch

@Composable
private fun FavoriteToggleMini(favorited: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle) {
        Icon(
            if (favorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (favorited) "Unfavorite" else "Favorite",
        )
    }
}

/** Row with inline play (search player) + favorite, home chip styling for sections. */
@Composable
private fun ResultRow(
    track: Track,
    favorited: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToQueue: () -> Unit = {},
    onPlayNext: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onDownload: () -> Unit = {},
    onViewArtist: () -> Unit = {},
    onViewAlbum: () -> Unit = {},
    isPlaying: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(onClick = onPlay)
                    .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(track.artworkUrl, "Artwork for ${track.title}",
                    Modifier.size(58.dp).clip(RoundedCornerShape(9.dp)))
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    Text((if (isPlaying) "▶  " else "") + track.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
                    val kind = when {
                        track.isEpisode -> "Episode"
                        track.isVideo -> "Music video"
                        else -> "Song"
                    }
                    Text("$kind · ${track.artist}", maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onPlay, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play ${track.title}",
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.primary)
            }
            FavoriteToggleMini(favorited = favorited, onToggle = onToggleFavorite)
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Default.MoreVert, contentDescription = "Options for ${track.title}",
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp))
            }
        }
        androidx.compose.material3.DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Play now") },
                onClick = { onPlay(); menuOpen = false },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Add to queue") },
                onClick = { onAddToQueue(); menuOpen = false },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Play next") },
                onClick = { onPlayNext(); menuOpen = false },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Add to playlist") },
                onClick = { onAddToPlaylist(); menuOpen = false },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Download") },
                onClick = { onDownload(); menuOpen = false },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(if (favorited) "Remove from favorites" else "Add to favorites") },
                onClick = { onToggleFavorite(); menuOpen = false },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("View artist") },
                onClick = { onViewArtist(); menuOpen = false },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("View album") },
                onClick = { onViewAlbum(); menuOpen = false },
            )
        }
        androidx.compose.material3.HorizontalDivider(
            Modifier.padding(start = 91.dp),
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
        )
    }
}

@Composable
private fun SectionChips(
    selected: SearchSection,
    onSelect: (SearchSection) -> Unit,
    showTop: Boolean,
    showSongs: Boolean,
    showAlbums: Boolean,
    showArtists: Boolean,
    showPlaylists: Boolean,
    showVideos: Boolean,
    showEpisodes: Boolean,
) {
    val options = buildList {
        add(SearchSection.ALL to "All")
        if (showTop) add(SearchSection.TOP to "Top result")
        if (showSongs) add(SearchSection.SONGS to "Songs")
        if (showAlbums) add(SearchSection.ALBUMS to "Albums")
        if (showArtists) add(SearchSection.ARTISTS to "Artists")
        if (showPlaylists) add(SearchSection.PLAYLISTS to "Playlists")
        if (showVideos) add(SearchSection.VIDEOS to "Videos")
        if (showEpisodes) add(SearchSection.EPISODES to "Episodes")
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = { it.first.name }) { (section, label) ->
            FilterChip(
                selected = selected == section,
                onClick = { onSelect(section) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        title.uppercase(),
        style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun TopResultCard(
    track: Track,
    favorited: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    androidx.compose.material3.Card(
        onClick = onPlay,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackArtwork(
                url = track.artworkUrl,
                description = "Artwork for ${track.title}",
                modifier = Modifier.size(96.dp).clip(
                    androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                ),
            )
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(
                    "Top result",
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    track.title,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    "${track.artist}${if (track.isVideo) " • Video" else ""}",
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            FavoriteToggleMini(favorited = favorited, onToggle = onToggleFavorite)
        }
    }
}

/** Row for album/artist/playlist hits: opens instead of playing. */
@Composable
private fun CollectionRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick)
                .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackArtwork(artworkUrl, "Artwork for $title",
                Modifier.size(58.dp).clip(RoundedCornerShape(9.dp)))
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text(title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
                Text(subtitle, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Open $title",
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.primary)
            }
        }
        androidx.compose.material3.HorizontalDivider(
            Modifier.padding(start = 91.dp),
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
        )
    }
}

/** Top-result card for album/artist/playlist hits. */
@Composable
private fun TopCollectionCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    actionLabel: String,
    onOpen: () -> Unit,
) {
    androidx.compose.material3.Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackArtwork(
                url = artworkUrl,
                description = "Artwork for $title",
                modifier = Modifier.size(96.dp).clip(
                    androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                ),
            )
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(
                    "Top result",
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    title,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            androidx.compose.material3.TextButton(onClick = onOpen) { Text(actionLabel) }
        }
    }
}

/** Autocomplete suggestion row: recent search or song from actual metadata. */
@Composable
private fun SuggestionRow(
    suggestion: SearchSuggestion,
    query: String,
    onClick: () -> Unit,
) {
    val kindIcon = when (suggestion.kind) {
        SearchSuggestion.SuggestionKind.RECENT -> Icons.Default.History
        SearchSuggestion.SuggestionKind.QUERY -> Icons.Default.Search
        SearchSuggestion.SuggestionKind.SONG -> Icons.Default.MusicNote
        SearchSuggestion.SuggestionKind.ARTIST -> Icons.Default.Person
        SearchSuggestion.SuggestionKind.ALBUM -> Icons.Default.MusicNote
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = 20.dp, end = 18.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (suggestion.artworkUrl != null) {
            TrackArtwork(
                suggestion.artworkUrl,
                suggestion.title,
                Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                requestedSizePx = 120,
            )
        } else {
            Icon(
                kindIcon,
                contentDescription = null,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = highlightQuery(suggestion.title, query),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
            )
            if (suggestion.subtitle.isNotBlank()) {
                Text(
                    suggestion.subtitle,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (suggestion.kind == SearchSuggestion.SuggestionKind.RECENT) {
            Icon(
                Icons.Default.History,
                contentDescription = "Search again",
                tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    androidx.compose.material3.HorizontalDivider(
        Modifier.padding(start = 84.dp),
        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    )
}

@Composable
fun SearchScreen(
    playback: PlaybackController,
    onPlay: (List<Track>, Int) -> Unit,
    onPlayRadio: ((Track) -> Unit)? = null,
    favoriteIds: Set<String> = emptySet(),
    onToggleFavorite: (Track) -> Unit = {},
    browseTracks: List<Track> = emptyList(),
    onOpenAlbum: (com.howdy.echowave.domain.model.SearchItem.Album) -> Unit = {},
    onAddToQueue: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onDownload: ((Track) -> Unit)? = null,
    onViewArtist: ((Track) -> Unit)? = null,
    onViewAlbum: ((Track) -> Unit)? = null,
    vm: SearchViewModel = viewModel(
        factory = SearchViewModel.Factory(
            SearchTracksUseCase(
                (LocalContext.current.applicationContext as EchoWaveApp).container.musicRepo,
            ),
            (LocalContext.current.applicationContext as EchoWaveApp).container.historyRepo,
            playback,
        ),
    ),
) {
    val ui by vm.ui.collectAsState()
    val playbackState by playback.state.collectAsState()
    val context = LocalContext.current
    var searchFocused by rememberSaveable { mutableStateOf(false) }
    val suggestionListState = remember(ui.query) { LazyListState() }
    val uiScope = rememberCoroutineScope()
    LaunchedEffect(ui.query) { suggestionListState.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Search", Modifier.weight(1f),
                style = androidx.compose.material3.MaterialTheme.typography.headlineLarge,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)
            AppLogo(size = 42.dp)
        }
        TextField(
            value = ui.query,
            onValueChange = { value ->
                vm.onQuery(value)
                uiScope.launch { suggestionListState.scrollToItem(0) }
            },
            placeholder = { Text("Artists, songs, lyrics and more") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.submitQuery() }),
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (ui.query.isNotEmpty()) IconButton(onClick = {
                    vm.onQuery("")
                    uiScope.launch { suggestionListState.scrollToItem(0) }
                }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                }
            },
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
                .onFocusChanged { searchFocused = it.isFocused },
        )
        if (!ui.submitted && ui.query.isNotBlank()) {
            Column(Modifier.fillMaxWidth().weight(1f)) {
                if (ui.suggestionsLoading) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart) {
                        CircularProgressIndicator(Modifier.size(16.dp))
                    }
                }
                val catalogSuggestions = ui.suggestions
                LazyColumn(
                    state = suggestionListState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    if (catalogSuggestions.isNotEmpty()) {
                        item(key = "catalog-suggestion-heading") {
                            Text(
                                "Suggestions",
                                Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(
                        items = catalogSuggestions,
                        key = { "catalog:${it.kind}:${it.title}:${it.subtitle}" },
                    ) { suggestion ->
                        SuggestionRow(suggestion, ui.query) {
                            val selected = vm.selectSuggestion(suggestion)
                            searchFocused = false
                            vm.submitQuery(selected)
                        }
                    }
                    if (!ui.suggestionsLoading && catalogSuggestions.isEmpty()) {
                        item(key = "suggestions-empty") {
                            Text(
                                if (ui.suggestionsError != null) "Suggestions unavailable. You can still search."
                                else "No matching suggestions. Press Search to see full results.",
                                Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        when {
            !ui.submitted && ui.query.isNotBlank() -> Unit
            !ui.submitted && ui.query.isBlank() && searchFocused && ui.recent.isNotEmpty() -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
                    item { Text("Recently searched", Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp), style = MaterialTheme.typography.titleMedium) }
                    items(ui.recent, key = { "recent-entry-$it" }) { q ->
                        SuggestionRow(SearchSuggestion(SearchSuggestion.SuggestionKind.RECENT, q, query = q), "") {
                            vm.submitQuery(q)
                        }
                    }
                }
            }
            ui.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Searching…", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            ui.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Couldn't load results. ${ui.error}")
                    Button(onClick = { vm.submitQuery(ui.query) }) { Text("Retry") }
                }
            }
            ui.results.items.isEmpty() && ui.query.isBlank() -> {
                val categories = browseCategories.chunked(2)
                LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
                    item {
                        Text("Browse categories",
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 10.dp))
                    }
                    items(categories.size) { rowIndex ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            categories[rowIndex].forEach { category ->
                                BrowseCategoryCard(
                                    category = category,
                                    onClick = { vm.submitQuery(category.query) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (categories[rowIndex].size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            ui.results.items.isEmpty() && ui.query.isNotBlank() -> Box(
                Modifier.fillMaxSize(), contentAlignment = Alignment.Center,
            ) {
                Text("No results", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 18.dp),
            ) {
                item(key = "section-chips") {
                    SectionChips(
                        selected = ui.section,
                        onSelect = vm::setSection,
                        showTop = ui.topResult != null,
                        showSongs = ui.songs.isNotEmpty(),
                        showAlbums = ui.albums.isNotEmpty(),
                        showArtists = ui.artists.isNotEmpty(),
                        showPlaylists = ui.playlists.isNotEmpty(),
                        showVideos = ui.videos.isNotEmpty(),
                        showEpisodes = ui.episodes.isNotEmpty(),
                    )
                }
                if (ui.shows(SearchSection.TOP)) {
                    // Top hit plays inside its own kind queue: tapping never
                    // lands on a different item than the card shows.
                    when (val top = ui.topResult) {
                        is com.howdy.echowave.domain.model.SearchItem.Song -> {
                            val at = ui.songs.indexOfFirst { it.id == top.track.id }
                            item(key = "top-${top.track.id}") {
                                TopResultCard(
                                    track = top.track,
                                    favorited = top.track.id in favoriteIds,
                                    onPlay = {
                                        if (onPlayRadio != null) onPlayRadio(top.track)
                                        else if (at >= 0) onPlay(ui.songs, at)
                                        else onPlay(listOf(top.track), 0)
                                    },
                                    onToggleFavorite = { onToggleFavorite(top.track) },
                                )
                            }
                        }
                        is com.howdy.echowave.domain.model.SearchItem.Video -> {
                            val at = ui.videos.indexOfFirst { it.id == top.track.id }
                            item(key = "top-${top.track.id}") {
                                TopResultCard(
                                    track = top.track,
                                    favorited = top.track.id in favoriteIds,
                                    onPlay = {
                                        if (at >= 0) onPlay(ui.videos, at)
                                        else onPlay(listOf(top.track), 0)
                                    },
                                    onToggleFavorite = { onToggleFavorite(top.track) },
                                )
                            }
                        }
                        is com.howdy.echowave.domain.model.SearchItem.Episode -> {
                            val at = ui.episodes.indexOfFirst { it.id == top.track.id }
                            item(key = "top-${top.track.id}") {
                                TopResultCard(
                                    track = top.track,
                                    favorited = top.track.id in favoriteIds,
                                    onPlay = {
                                        if (at >= 0) onPlay(ui.episodes, at)
                                        else onPlay(listOf(top.track), 0)
                                    },
                                    onToggleFavorite = { onToggleFavorite(top.track) },
                                )
                            }
                        }
                        is com.howdy.echowave.domain.model.SearchItem.Album -> {
                            item(key = "top-album-${top.id}") {
                                TopCollectionCard(
                                    title = top.title,
                                    subtitle = "Album · ${top.artist}",
                                    artworkUrl = top.artworkUrl,
                                    actionLabel = "Open album",
                                    onOpen = { onOpenAlbum(top) },
                                )
                            }
                        }
                        is com.howdy.echowave.domain.model.SearchItem.Artist -> {
                            item(key = "top-artist-${top.id}") {
                                TopCollectionCard(
                                    title = top.name,
                                    subtitle = "Artist",
                                    artworkUrl = top.artworkUrl,
                                    actionLabel = "Search artist",
                                    onOpen = { vm.onQueryAndSearch(top.name) },
                                )
                            }
                        }
                        is com.howdy.echowave.domain.model.SearchItem.Playlist -> {
                            item(key = "top-playlist-${top.id}") {
                                TopCollectionCard(
                                    title = top.title,
                                    subtitle = "Playlist · ${top.author}",
                                    artworkUrl = top.artworkUrl,
                                    actionLabel = "Search playlist",
                                    onOpen = { vm.onQueryAndSearch(top.title) },
                                )
                            }
                        }
                        null -> Unit
                    }
                }
                if (ui.shows(SearchSection.SONGS) && ui.songs.isNotEmpty()) {
                    item(key = "songs-header") {
                        SectionLabel("Songs")
                    }
                    items(ui.songs.indices.toList(), key = { "song-${ui.songs[it].id}-$it" }) { i ->
                        val track = ui.songs[i]
                        ResultRow(
                            track = track,
                            favorited = track.id in favoriteIds,
                            isPlaying = playbackState.currentTrack?.id == track.id,
                            onPlay = {
                                val track = ui.songs[i]
                                if (onPlayRadio != null) onPlayRadio(track) else onPlay(ui.songs, i)
                            },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue?.invoke(track); Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show() },
                            onPlayNext = { onPlayNext?.invoke(track); Toast.makeText(context, "Added to play next", Toast.LENGTH_SHORT).show() },
                            onAddToPlaylist = { onAddToPlaylist?.invoke(track) },
                            onDownload = { onDownload?.invoke(track) },
                            onViewArtist = { onViewArtist?.invoke(track) },
                            onViewAlbum = { onViewAlbum?.invoke(track) },
                        )
                    }
                }
                if (ui.shows(SearchSection.ALBUMS) && ui.albums.isNotEmpty()) {
                    item(key = "albums-header") {
                        SectionLabel("Albums")
                    }
                    items(ui.albums.indices.toList(), key = { "album-${ui.albums[it].id}-$it" }) { i ->
                        val album = ui.albums[i]
                        CollectionRow(
                            title = album.title,
                            subtitle = "Album · ${album.artist}",
                            artworkUrl = album.artworkUrl,
                            onClick = { onOpenAlbum(album) },
                        )
                    }
                }
                if (ui.shows(SearchSection.ARTISTS) && ui.artists.isNotEmpty()) {
                    item(key = "artists-header") {
                        SectionLabel("Artists")
                    }
                    items(ui.artists.indices.toList(), key = { "artist-${ui.artists[it].id}-$it" }) { i ->
                        val artist = ui.artists[i]
                        CollectionRow(
                            title = artist.name,
                            subtitle = "Artist",
                            artworkUrl = artist.artworkUrl,
                            onClick = { vm.onQueryAndSearch(artist.name) },
                        )
                    }
                }
                if (ui.shows(SearchSection.PLAYLISTS) && ui.playlists.isNotEmpty()) {
                    item(key = "playlists-header") {
                        SectionLabel("Playlists")
                    }
                    items(ui.playlists.indices.toList(), key = { "playlist-${ui.playlists[it].id}-$it" }) { i ->
                        val playlist = ui.playlists[i]
                        CollectionRow(
                            title = playlist.title,
                            subtitle = "Playlist · ${playlist.author}",
                            artworkUrl = playlist.artworkUrl,
                            onClick = { vm.onQueryAndSearch(playlist.title) },
                        )
                    }
                }
                if (ui.shows(SearchSection.VIDEOS) && ui.videos.isNotEmpty()) {
                    item(key = "videos-header") {
                        SectionLabel("Videos")
                    }
                    items(ui.videos.indices.toList(), key = { "video-${ui.videos[it].id}-$it" }) { i ->
                        val track = ui.videos[i]
                        ResultRow(
                            track = track,
                            favorited = track.id in favoriteIds,
                            isPlaying = playbackState.currentTrack?.id == track.id,
                            onPlay = { onPlay(ui.videos, i) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue?.invoke(track); Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show() },
                            onPlayNext = { onPlayNext?.invoke(track); Toast.makeText(context, "Added to play next", Toast.LENGTH_SHORT).show() },
                            onAddToPlaylist = { onAddToPlaylist?.invoke(track) },
                            onDownload = { onDownload?.invoke(track) },
                            onViewArtist = { onViewArtist?.invoke(track) },
                            onViewAlbum = { onViewAlbum?.invoke(track) },
                        )
                    }
                }
                if (ui.shows(SearchSection.EPISODES) && ui.episodes.isNotEmpty()) {
                    item(key = "episodes-header") {
                        SectionLabel("Episodes")
                    }
                    items(ui.episodes.indices.toList(), key = { "ep-${ui.episodes[it].id}-$it" }) { i ->
                        val track = ui.episodes[i]
                        ResultRow(
                            track = track,
                            favorited = track.id in favoriteIds,
                            isPlaying = playbackState.currentTrack?.id == track.id,
                            onPlay = { onPlay(ui.episodes, i) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue?.invoke(track); Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show() },
                            onPlayNext = { onPlayNext?.invoke(track); Toast.makeText(context, "Added to play next", Toast.LENGTH_SHORT).show() },
                            onAddToPlaylist = { onAddToPlaylist?.invoke(track) },
                            onDownload = { onDownload?.invoke(track) },
                            onViewArtist = { onViewArtist?.invoke(track) },
                            onViewAlbum = { onViewAlbum?.invoke(track) },
                        )
                    }
                }
            }
        }
    }
}

private data class BrowseCategory(
    val title: String,
    val query: String,
    val tint: Color,
)

private val browseCategories = listOf(
    BrowseCategory("New & trending", "new trending songs", Color(0xFF8B48B9)),
    BrowseCategory("Pop", "pop hits", Color(0xFFE34F7D)),
    BrowseCategory("Bollywood", "Bollywood hits", Color(0xFF9B56C9)),
    BrowseCategory("Punjabi", "Punjabi hits", Color(0xFFCC6D3B)),
    BrowseCategory("Chill", "chill music", Color(0xFF328C9B)),
    BrowseCategory("For the drive", "road trip music", Color(0xFF386BB5)),
    BrowseCategory("Charts", "top songs", Color(0xFF829333)),
    BrowseCategory("Focus", "focus instrumental music", Color(0xFF5E59A8)),
)

@Composable
private fun BrowseCategoryCard(
    category: BrowseCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.height(126.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(category.tint.copy(alpha = 0.8f),
                MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface))))
        Box(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 5.dp)
            .size(100.dp).shadow(20.dp, CircleShape).clip(CircleShape)
            .background(category.tint.copy(alpha = 0.38f)).blur(14.dp))
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(64.dp)
            .rotate(-18f).border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(20.dp)))
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 31.dp).size(38.dp)
            .rotate(12f).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp)))
        Text(
            category.title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
        )
    }
}

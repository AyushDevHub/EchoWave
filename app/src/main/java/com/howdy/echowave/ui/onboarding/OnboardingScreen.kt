package com.howdy.echowave.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.howdy.echowave.EchoWaveApp
import com.howdy.echowave.ui.components.AppLogo
import com.howdy.echowave.ui.components.EchoSearchField
import com.howdy.echowave.ui.components.TrackArtwork

/**
 * First-start onboarding (Spotify-style): name (mandatory) -> genres ->
 * artists (live search). Reused from Settings as an editor (editMode).
 * Fresh flow blocks system back; every step has empty states and the
 * artist search has loading + error + retry.
 */
@Composable
fun OnboardingScreen(
    editMode: Boolean = false,
    initialName: String = "",
    onBack: () -> Unit = {},
    onComplete: () -> Unit = {},
    vm: OnboardingViewModel = viewModel(
        factory = OnboardingViewModel.factory(
            LocalContext.current.applicationContext as EchoWaveApp,
        ),
    ),
) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(initialName) { vm.prefillName(initialName) }
    if (!editMode) BackHandler(enabled = ui.step == 0) { /* name is mandatory: stay */ }

    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
                    ),
                ),
            )
            .systemBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp),
    ) {
        OnboardingTopBar(
            step = ui.step,
            editMode = editMode,
            onBack = { if (ui.step > 0) vm.back() else onBack() },
        )
        when (ui.step) {
            0 -> CenteredStep(
                title = if (editMode) "What should we call you?" else "Welcome to EchoWave",
                subtitle = "Your name shows on the home screen.",
                showLogo = true,
            ) {
                NameStep(
                    name = ui.name,
                    onName = vm::onName,
                    canContinue = ui.canContinue(),
                    onNext = vm::next,
                )
            }
            1 -> CenteredStep(
                title = "What are you into?",
                subtitle = "Pick at least one — we'll fill your home screen with it.",
                showLogo = false,
            ) {
                GenreStep(
                    selected = ui.genres,
                    onToggle = vm::toggleGenre,
                    canContinue = ui.canContinue(),
                    onNext = vm::next,
                )
            }
            else -> Box(Modifier.weight(1f).fillMaxWidth()) {
                ArtistStep(
                    ui = ui,
                    onQuery = vm::onArtistQuery,
                    onRetry = {
                        if (ui.artistQuery.isBlank() && "Bollywood" in ui.genres) {
                            vm.retryBollywoodArtists()
                        } else {
                            vm.onArtistQuery(ui.artistQuery)
                        }
                    },
                    onToggle = vm::toggleArtist,
                    isSelected = vm::isSelected,
                    onLoadMore = vm::loadMoreBollywoodArtists,
                    saving = ui.saving,
                    onDone = { vm.complete(editMode, onComplete) },
                )
            }
        }
    }
}

@Composable
private fun OnboardingTopBar(step: Int, editMode: Boolean, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (step > 0 || editMode) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
        Spacer(Modifier.weight(1f))
        StepProgress(step)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun StepProgress(step: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { index ->
            val active = index <= step
            Box(
                Modifier
                    .size(width = if (index == step) 26.dp else 12.dp, height = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                    ),
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CenteredStep(
    title: String,
    subtitle: String,
    showLogo: Boolean,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showLogo) {
            AppLogo(size = 68.dp)
            Spacer(Modifier.height(22.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Spacer(Modifier.height(30.dp))
        Column(Modifier.fillMaxWidth().widthIn(max = 420.dp)) {
            content()
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun NameStep(
    name: String,
    onName: (String) -> Unit,
    canContinue: Boolean,
    onNext: () -> Unit,
) {
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Your name") },
        shape = RoundedCornerShape(18.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (canContinue) onNext() }),
    )
    Spacer(Modifier.height(22.dp))
    Button(
        onClick = onNext,
        enabled = canContinue,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Text("Continue", style = MaterialTheme.typography.titleSmall)
    }
    if (!canContinue) {
        Text(
            "Please enter your name to continue.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenreStep(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    canContinue: Boolean,
    onNext: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ONBOARDING_GENRES.forEach { genre ->
            FilterChip(
                selected = genre in selected,
                onClick = { onToggle(genre) },
                label = { Text(genre) },
                shape = RoundedCornerShape(50),
            )
        }
    }
    Spacer(Modifier.height(26.dp))
    Button(
        onClick = onNext,
        enabled = canContinue,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Text("Continue", style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun ArtistStep(
    ui: OnboardingUiState,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onToggle: (com.howdy.echowave.domain.model.SearchItem.Artist) -> Unit,
    isSelected: (com.howdy.echowave.domain.model.SearchItem.Artist) -> Boolean,
    onLoadMore: () -> Unit,
    saving: Boolean,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Who do you love?",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (ui.artists.isEmpty()) "Search and pick a few artists — or skip."
                else "${ui.artists.size} picked",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(22.dp))
        EchoSearchField(
            value = ui.artistQuery,
            onValueChange = onQuery,
            placeholder = "Search artists",
        )
        Spacer(Modifier.height(14.dp))
        if ("Bollywood" in ui.genres && ui.artistQuery.isBlank()) {
            Text(
                "Popular Bollywood artists",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                ui.artistLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Searching artists…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ui.artistError != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Couldn't load artists. ${ui.artistError}",
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onRetry) { Text("Retry") }
                    }
                }
                ui.artistQuery.isBlank() && ui.artistResults.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (ui.artists.isEmpty()) "Type above to find artists."
                        else "Picked: ${ui.artists.joinToString { it.name }}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                ui.artistResults.isEmpty() && !ui.artistSuggestionsHasMore -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No artists found.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(ui.artistResults, key = { it.id }) { artist ->
                        val selected = isSelected(artist)
                        Surface(
                            onClick = { onToggle(artist) },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackArtwork(
                                    artist.artworkUrl,
                                    "Artwork for ${artist.name}",
                                    Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)),
                                )
                                Text(
                                    artist.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Picked",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    if (ui.artistSuggestionsHasMore && ui.artistQuery.isBlank()) {
                        item(key = "more-bollywood-artists") {
                            TextButton(
                                onClick = onLoadMore,
                                enabled = !ui.artistSuggestionsLoading,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            ) {
                                if (ui.artistSuggestionsLoading) CircularProgressIndicator(Modifier.size(18.dp))
                                else Text("Show more Bollywood artists")
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDone,
                enabled = !saving,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(18.dp),
            ) { Text("Skip") }
            Button(
                onClick = onDone,
                enabled = !saving,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(18.dp),
            ) { Text(if (saving) "Saving…" else "Done") }
        }
    }
}

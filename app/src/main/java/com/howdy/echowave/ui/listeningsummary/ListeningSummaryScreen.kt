package com.howdy.echowave.ui.listeningsummary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.howdy.echowave.data.local.SettingsRepository
import com.howdy.echowave.domain.model.ListeningSummary
import com.howdy.echowave.domain.model.ListeningSummaryItem
import com.howdy.echowave.domain.model.ListeningSummaryPeriod
import com.howdy.echowave.domain.repository.DnaRepository
import com.howdy.echowave.domain.dna.MusicDnaProfile
import com.howdy.echowave.domain.repository.ListeningSummaryRepository

@Composable
fun ListeningSummaryScreen(
    onBack: () -> Unit,
    summaryRepository: ListeningSummaryRepository,
    dnaRepository: DnaRepository,
    settingsRepository: SettingsRepository,
    vm: ListeningSummaryViewModel = viewModel(
        factory = ListeningSummaryViewModel.Factory(summaryRepository, dnaRepository, settingsRepository),
    ),
) {
    val state by vm.state.collectAsState()
    val dayPartsEnabled by vm.dayPartsEnabled.collectAsState()
    val dnaProfile by dnaRepository.observeProfile().collectAsState(initial = MusicDnaProfile.empty())
    val dnaEnabled by dnaRepository.observeEnabled().collectAsState(initial = true)
    var confirmClear by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) {
        vm.refresh()
        while (true) {
            kotlinx.coroutines.delay(10_000L)
            vm.refresh()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Listening Summary",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text("Private to this device · up to 12 months",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Default.Info, contentDescription = "About listening summary",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ListeningSummaryPeriod.entries.forEach { period ->
                PeriodChip(
                    selected = state.period == period,
                    onClick = { vm.selectPeriod(period) },
                    label = period.shortLabel(),
                )
            }
        }

        when {
            state.loading -> LoadingState()
            state.error != null -> SummaryError(state.error.orEmpty(), vm::refresh)
            state.summary?.hasListeningEvents != true -> SummaryEmpty(state.period)
            state.summary != null -> SummaryContent(
                summary = state.summary!!,
                dayPartsEnabled = dayPartsEnabled,
                clearing = state.clearing,
                error = state.error,
                onDayPartsChanged = vm::setDayPartsEnabled,
                onClear = { confirmClear = true },
            )
        }

        MusicDnaCard(
            profile = dnaProfile,
            enabled = dnaEnabled,
            showDayParts = dayPartsEnabled,
        )

        Spacer(Modifier.height(32.dp))
    }

    if (confirmClear) {
        ClearConfirmationDialog(
            onDismiss = { confirmClear = false },
            onConfirm = {
                confirmClear = false
                vm.clearHistory()
            },
        )
    }
    if (showInfo) {
        InfoDialog(
            onDismiss = { showInfo = false },
        )
    }
}

private fun ListeningSummaryPeriod.shortLabel(): String = when (this) {
    ListeningSummaryPeriod.TODAY -> "Today"
    ListeningSummaryPeriod.THIS_WEEK -> "This week"
    ListeningSummaryPeriod.THIS_MONTH -> "This month"
    ListeningSummaryPeriod.ALL_RECORDED -> "All time"
}

@Composable
private fun PeriodChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        modifier = modifier,
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
    )
}

@Composable
private fun LoadingState() {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text("Loading your summary…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun MusicDnaCard(
    profile: MusicDnaProfile,
    enabled: Boolean,
    showDayParts: Boolean,
) {
    PremiumCard {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LibraryMusic, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text("Your Music DNA",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 10.dp).weight(1f))
            }
            Text(when {
                !enabled -> "Personalization is paused. Turn Music DNA back on in Settings."
                profile.totalEvents == 0 -> "Your profile is empty so far. Keep listening to build it."
                profile.totalEvents < 5 -> "Still taking shape from ${profile.totalEvents} local signals."
                else -> "Built from ${profile.totalEvents} local listening signals."
            }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))

            if (enabled && profile.totalEvents > 0) {
                val vibe = when {
                    profile.totalEvents < 5 -> "Early profile"
                    !showDayParts && profile.currentVibe == "Late-night listener" -> null
                    else -> profile.currentVibe
                }
                if (vibe != null) {
                    Text("Listening pattern · $vibe",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 14.dp))
                }
                DnaItems("Artists in your profile", profile.topArtists.map { it.label to it.count })
                DnaItems("Detected language signals", profile.languages.map { it.label to it.count })
                if (showDayParts && profile.bestListeningTime != null) {
                    Text("Most active · ${profile.bestListeningTime}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 12.dp))
                }
                if (profile.topGenres.isEmpty()) {
                    Text("Genre preferences aren't shown — verified genre metadata isn't available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp))
                }
            }
            Text("Calculated and stored on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp))
        }
    }
}

@Composable
private fun DnaItems(title: String, items: List<Pair<String, Int>>) {
    Text(title, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 14.dp))
    if (items.isEmpty()) {
        Text("No reliable signals yet.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp))
    } else {
        items.take(3).forEach { (label, count) ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1)
                Text(count.toString(), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SummaryContent(
    summary: ListeningSummary,
    dayPartsEnabled: Boolean,
    clearing: Boolean,
    error: String?,
    onDayPartsChanged: (Boolean) -> Unit,
    onClear: () -> Unit,
) {
    HeaderCard(summary)

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
            .padding(top = 16.dp),
    ) {
        SummaryMetric("Completed", summary.completedTracks.toString(), Modifier.weight(1f).fillMaxHeight())
        SummaryMetric("Tracks", summary.uniqueTracks.toString(), Modifier.weight(1f).fillMaxHeight())
        SummaryMetric("Artists", summary.uniqueArtists.toString(), Modifier.weight(1f).fillMaxHeight())
    }

    SummaryList("Top artists", summary.topArtists)
    SummaryList("Top tracks", summary.topTracks)
    SummaryList("On repeat", summary.repeatedTracks, emptyMessage = "Nothing on repeat yet.")

    if (summary.plays == 0) {
        PremiumCard {
            Column(Modifier.padding(20.dp)) {
                Text("Skips only so far", style = MaterialTheme.typography.titleMedium)
                Text(
                    "A play counts at 30 seconds or when a track finishes. Keep listening and this view will fill in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }

    DayPartsCard(dayPartsEnabled, summary, onDayPartsChanged)

    ClearHistoryCard(clearing, error, onClear)
}

@Composable
private fun HeaderCard(summary: ListeningSummary) {
    PremiumCard {
        Column(Modifier.padding(20.dp)) {
            Text("LISTENING TIME", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatDuration(summary.listeningMs),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp))
            Text("${summary.period.label} · ${summary.plays} ${if (summary.plays == 1) "play" else "plays"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun SummaryMetric(title: String, value: String, modifier: Modifier = Modifier) {
    PremiumCard(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun SummaryList(
    title: String,
    items: List<ListeningSummaryItem>,
    note: String? = null,
    emptyMessage: String = "No plays in this period yet.",
) {
    PremiumCard {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp))
            if (items.isEmpty()) {
                Text(emptyMessage, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp))
            } else {
                items.take(3).forEachIndexed { index, item ->
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.width(24.dp))
                        Text(item.label, Modifier.weight(1f).padding(horizontal = 12.dp),
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(item.count.toString(), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayPartsCard(
    dayPartsEnabled: Boolean,
    summary: ListeningSummary,
    onDayPartsChanged: (Boolean) -> Unit,
) {
    PremiumCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Time of day", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                Switch(checked = dayPartsEnabled, onCheckedChange = onDayPartsChanged)
            }
            if (dayPartsEnabled) {
                if (summary.listeningByDayPart.isEmpty()) {
                    Text("No time of day data for this period.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp))
                } else {
                    val total = summary.listeningByDayPart.sumOf { it.listeningMs }.coerceAtLeast(1L)
                    summary.listeningByDayPart.forEach { part ->
                        val fraction = (part.listeningMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        val percent = (fraction * 100).toInt()
                        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(part.label, style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f))
                                Text("${formatDuration(part.listeningMs)} · $percent%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)),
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
private fun ClearHistoryCard(
    clearing: Boolean,
    error: String?,
    onClear: () -> Unit,
) {
    PremiumCard {
        Column(Modifier.padding(16.dp)) {
            Text("Listening history", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClear, enabled = !clearing,
                modifier = Modifier.padding(top = 4.dp)) {
                Text(if (clearing) "Clearing history…" else "Clear listening history")
            }
            if (error != null) Text(error, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun SummaryEmpty(period: ListeningSummaryPeriod) {
    PremiumCard {
        Column(Modifier.padding(24.dp)) {
            Text("Nothing in ${period.label.lowercase()} yet",
                style = MaterialTheme.typography.titleMedium)
            Text("Play music with Music DNA enabled. Plays and listening time are counted on this device only.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun SummaryError(message: String, onRetry: () -> Unit) {
    PremiumCard {
        Column(Modifier.padding(20.dp)) {
            Text(message, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onRetry,
                modifier = Modifier.padding(top = 12.dp)) { Text("Retry") }
        }
    }
}

@Composable
private fun PremiumCard(modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        modifier = modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Column(content = content)
    }
}

@Composable
private fun ClearConfirmationDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear listening history?", style = MaterialTheme.typography.titleMedium) },
        text = { Text("This deletes local playback events and resets your Music DNA profile. Favorites and playlists stay untouched.",
            style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Clear history")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun InfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About your listening", style = MaterialTheme.typography.titleMedium) },
        text = { Text("A play is a completed track or 30 seconds listened. Listening time uses saved sessions. History stays on this device and covers up to 12 months.",
            style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

private fun formatDuration(milliseconds: Long): String {
    val minutes = milliseconds.coerceAtLeast(0L) / 60_000L
    val hours = minutes / 60
    val remainingMinutes = minutes % 60
    return when {
        minutes == 0L && milliseconds > 0 -> "< 1 min"
        hours > 0 -> "${hours}h ${remainingMinutes}m"
        else -> "${minutes} min"
    }
}

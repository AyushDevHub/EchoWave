package com.howdy.echowave.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.howdy.echowave.BuildConfig
import com.howdy.echowave.EchoWaveApp
import com.howdy.echowave.data.local.FontChoice
import com.howdy.echowave.data.local.SettingsRepository
import com.howdy.echowave.data.local.ThemePreset
import com.howdy.echowave.ui.components.AppLogo
import androidx.compose.material3.Slider

@Composable
fun SettingsScreen(
    onOpenAppearance: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onEditTaste: () -> Unit = {},
    onOpenListeningSummary: () -> Unit = {},
    vm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            (LocalContext.current.applicationContext as EchoWaveApp).container.settingsRepo,
            (LocalContext.current.applicationContext as EchoWaveApp).container.dnaRepository,
        ),
    ),
) {
    val displayName by vm.displayName.collectAsState()
    val musicPreferences by vm.musicPreferences.collectAsState()
    val dnaEnabled by vm.dnaEnabled.collectAsState()
    val isResettingDna by vm.isResettingDna.collectAsState()
    val dnaError by vm.dnaError.collectAsState()
    val autoDownloadCapBytes by vm.autoDownloadCapBytes.collectAsState()
    val autoCacheEnabled by vm.autoCacheEnabled.collectAsState()
    val container = (LocalContext.current.applicationContext as EchoWaveApp).container
    val managedBytes by container.downloadManager.managedBytes.collectAsState()
    val uri = LocalUriHandler.current
    var showResetDnaConfirmation by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))

        // ── Profile ──
        SettingsSection(title = "Profile", icon = Icons.Default.MusicNote) {
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth().clickable(onClick = onEditTaste)
                    .padding(vertical = 14.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (displayName.isNotBlank()) displayName else "Your name",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            if (musicPreferences.isNotBlank()) musicPreferences else "Add your taste",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Default.Edit, contentDescription = "Edit name & taste",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── Offline & storage ──
        SettingsSection(title = "Offline & storage", icon = Icons.Default.Feedback) {
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Downloads save automatically",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("A song you play to the end moves from Cache to Downloads. " +
                            "Cache expires after 24 hours; downloads are removed 14 days after their last play.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp))
                    }
                }

                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                )

                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Storage cap: ${formatCapLabel(autoDownloadCapBytes)}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "${formatUsage(managedBytes)} of ${formatCapLabel(autoDownloadCapBytes)} used. " +
                                "At the cap, auto-cache and auto-download pause. Manual downloads still work.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (autoDownloadCapBytes > 0L && managedBytes >= autoDownloadCapBytes) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Slider(
                    value = capSliderValue(autoDownloadCapBytes),
                    onValueChange = { gb ->
                        vm.setAutoDownloadCapBytes((gb.toDouble() * 1024.0 * 1024.0 * 1024.0).toLong())
                    },
                    valueRange = 1f..3f,
                    steps = 3,
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("1 GB", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("3 GB", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                )

                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Auto-cache songs on first play",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("Caches the song temporarily so it plays fully even if the network drops. " +
                            "Cache is removed after 24 hours unless the song finishes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp))
                    }
                    Switch(checked = autoCacheEnabled, onCheckedChange = vm::setAutoCacheEnabled)
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── Personalization ──
        SettingsSection(title = "Personalization", icon = Icons.Default.BarChart) {
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Music DNA recommendations",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("Tailor suggestions from your listening on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp))
                    }
                    Switch(checked = dnaEnabled, onCheckedChange = vm::setDnaEnabled)
                }
                SettingsRow(
                    title = "Listening summary",
                    subtitle = "Your plays, top artists & tracks",
                    icon = Icons.Default.Timeline,
                    onClick = onOpenListeningSummary,
                )

                if (!isResettingDna) {
                    TextButton(onClick = { showResetDnaConfirmation = true }, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Reset Music DNA", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Text("Clearing Music DNA…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp))
                }

                if (dnaError != null) {
                    Text(dnaError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── App ──
        SettingsSection(title = "App", icon = Icons.Default.Info) {
            Column(Modifier.padding(vertical = 4.dp)) {
                SettingsRow(title = "Appearance", subtitle = "Theme & font", icon = Icons.Default.Palette) {
                    onOpenAppearance()
                }
                SettingsRow(title = "About EchoWave", subtitle = "Version, license, credits", icon = Icons.Default.Info) {
                    onOpenAbout()
                }
                SettingsRow(title = "Send feedback", subtitle = "Report a bug or request a feature", icon = Icons.Default.Feedback) {
                    uri.openUri("https://github.com/AyushDevHub/EchoWave/issues/new/choose")
                }
            }
        }

        Spacer(Modifier.height(32.dp))
    }

    if (showResetDnaConfirmation) {
        AlertDialog(
            onDismissRequest = { showResetDnaConfirmation = false },
            title = { Text("Reset Music DNA?") },
            text = { Text("This permanently deletes the listening signals and taste profile stored on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetDnaConfirmation = false
                    vm.resetDna()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDnaConfirmation = false }) { Text("Cancel") }
            },
        )
    }
}

private fun capSliderValue(bytes: Long): Float =
    (bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat().coerceIn(1f, 3f)

private fun formatCapLabel(bytes: Long): String {
    val gb = kotlin.math.round(bytes.toDouble() / (1024.0 * 1024.0 * 1024.0) * 2.0) / 2.0
    return if (gb % 1.0 == 0.0) "${gb.toInt()} GB"
    else String.format(java.util.Locale.US, "%.1f GB", gb)
}

private fun formatUsage(bytes: Long): String {
    val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return when {
        bytes <= 0L -> "0 MB"
        gb < 1.0 -> "${(bytes / (1024.0 * 1024.0)).toInt().coerceAtLeast(1)} MB"
        else -> String.format(java.util.Locale.US, "%.1f GB", gb)
    }
}

@Composable
private fun SettingsSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 12.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 8.dp),
            color = MaterialTheme.colorScheme.onSurface)
    }
    content()
    androidx.compose.material3.HorizontalDivider(
        modifier = Modifier.padding(top = 8.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick)
        .padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun AppearanceScreen(
    onBack: () -> Unit = {},
    vm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            (LocalContext.current.applicationContext as EchoWaveApp).container.settingsRepo,
        ),
    ),
) {
    val themePreset by vm.themePreset.collectAsState()
    val fontChoice by vm.fontChoice.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
            }
            Text("Appearance", style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 8.dp))
        }
        Spacer(Modifier.height(24.dp))

        SettingsSection(title = "Palette", icon = Icons.Default.Palette) {
            Column(Modifier.padding(vertical = 4.dp)) {
                ThemePreset.entries.toList().chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 6.dp)) {
                        row.forEach { option ->
                            val selected = themePreset == option
                            Surface(
                                onClick = { vm.setThemePreset(option) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (selected)
                                    MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Box(
                                        Modifier.size(16.dp).clip(RoundedCornerShape(4.dp))
                                            .background(Color(option.primary.toInt())))
                                    Text(option.label, style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(start = 8.dp),
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        SettingsSection(title = "Font", icon = Icons.Default.TextFields) {
            Column(Modifier.padding(vertical = 4.dp)) {
                FontChoice.entries.forEach { option ->
                    val selected = fontChoice == option
                    Row(Modifier.fillMaxWidth().clickable(onClick = { vm.setFontChoice(option) })
                        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Ag", style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(end = 12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.weight(1f)) {
                            Text(option.label, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface)
                            if (selected) Text("Selected", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp))
                        }
                        if (selected) Icon(Icons.Default.Check, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    if (option != FontChoice.entries.last()) {
                        androidx.compose.material3.HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun PlaybackSettingsScreen(
    onBack: () -> Unit = {},
    vm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            (LocalContext.current.applicationContext as EchoWaveApp).container.settingsRepo,
        ),
    ),
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
            }
            Text("Playback", style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 8.dp))
        }
        Spacer(Modifier.height(24.dp))

        Text("Player style", style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 12.dp),
            color = MaterialTheme.colorScheme.onSurface)

        Row(Modifier.fillMaxWidth().clickable { }.padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Classic", style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                Text("Glow lyrics · sing along", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp))
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun AboutSettingsScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
            }
            Text("About", style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 8.dp))
        }
        Spacer(Modifier.height(24.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Box(
                    Modifier.fillMaxWidth().height(120.dp).background(
                        Brush.linearGradient(listOf(Color(0xFF321447), Color(0xFF17131D), Color(0xFF58306D))),
                    ),
                ) {
                    Box(
                        Modifier.align(Alignment.CenterStart).padding(start = 20.dp).size(64.dp)
                            .clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppLogo(size = 48.dp, shape = RoundedCornerShape(12.dp))
                    }
                    Column(Modifier.align(Alignment.CenterStart).padding(start = 96.dp, end = 16.dp)) {
                        Text("EchoWave", style = MaterialTheme.typography.headlineSmall,
                            color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 20.dp))

                    SettingsRow(title = "Developer", subtitle = "Ayush Kumar Shaw", icon = Icons.Default.Info) {}
                    SettingsRow(title = "Phone", subtitle = "+91 9330953798", icon = Icons.Default.Info) {
                        context.startActivity(android.content.Intent(
                            android.content.Intent.ACTION_DIAL,
                            android.net.Uri.parse("tel:+919330953798"),
                        ))
                    }
                    SettingsRow(title = "Email", subtitle = "coder.ayushshaw@gmail.com", icon = Icons.AutoMirrored.Filled.OpenInNew) {
                        context.startActivity(android.content.Intent(
                            android.content.Intent.ACTION_SENDTO,
                            android.net.Uri.parse("mailto:coder.ayushshaw@gmail.com"),
                        ))
                    }
                    SettingsRow(title = "GitHub", subtitle = "AyushDevHub", icon = Icons.AutoMirrored.Filled.OpenInNew) {
                        uri.openUri("https://github.com/AyushDevHub")
                    }

                    Spacer(Modifier.height(16.dp))

                    Text("Updates", style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp))

                    SettingsRow(title = "GitHub releases", subtitle = "Check for updates", icon = Icons.AutoMirrored.Filled.OpenInNew) {
                        uri.openUri("https://github.com/AyushDevHub/EchoWave/releases")
                    }
                    SettingsRow(title = "GPL-3.0 license", subtitle = "Open source license", icon = Icons.Default.ChevronRight) {
                        uri.openUri("https://www.gnu.org/licenses/gpl-3.0.en.html")
                    }
                    SettingsRow(title = "Credits & acknowledgements", subtitle = "Third-party notices", icon = Icons.Default.ChevronRight) {
                        uri.openUri(com.howdy.echowave.data.local.SettingsRepository.CREDITS_URL)
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))
    }
}

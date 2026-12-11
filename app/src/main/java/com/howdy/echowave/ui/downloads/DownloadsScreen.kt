package com.howdy.echowave.ui.downloads

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.howdy.echowave.EchoWaveApp
import com.howdy.echowave.data.download.DownloadProgress
import com.howdy.echowave.data.download.TrackDownloadManager
import com.howdy.echowave.ui.components.TrackArtwork
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(
    onBack: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
) {
    val container = (LocalContext.current.applicationContext as EchoWaveApp).container
    val downloadManager = container.downloadManager
    val downloads by downloadManager.downloads.collectAsState(emptyMap())
    val scope = rememberCoroutineScope()
    val sorted = downloads.values.sortedByDescending { it.progressPercent }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Downloads", style = MaterialTheme.typography.headlineLarge)
                Text("${downloads.size} track${if (downloads.size == 1) "" else "s"}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (downloads.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Icon(Icons.Default.Download,
                    contentDescription = "No downloads",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(16.dp))
                Text("No downloads yet",
                    style = MaterialTheme.typography.titleMedium)
                Text("Search for a song and tap Download to save it for offline listening.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp))
            }
            return@Column
        }

        val downloading = sorted.filter { !it.isFinished && it.error == null }
        val completed = sorted.filter { it.isFinished }
        val failed = sorted.filter { it.error != null }

        if (downloading.isNotEmpty()) {
            SectionHeader("Downloading")
            downloading.forEach { progress ->
                DownloadRow(
                    progress = progress,
                    onCancel = { downloadManager.cancelDownload(progress.key) },
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        if (completed.isNotEmpty()) {
            SectionHeader("Completed")
            completed.forEach { progress ->
                DownloadRow(
                    progress = progress,
                    onCancel = { downloadManager.cancelDownload(progress.key) },
                    isCompleted = true,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        if (failed.isNotEmpty()) {
            SectionHeader("Failed")
            failed.forEach { progress ->
                DownloadRow(
                    progress = progress,
                    onCancel = { downloadManager.cancelDownload(progress.key) },
                    onRetry = {
                        scope.launch {
                            downloadManager.cancelDownload(progress.key)
                        }
                    },
                    isFailed = true,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 6.dp, start = 4.dp, end = 4.dp))
    }
}

@Composable
private fun DownloadRow(
    progress: DownloadProgress,
    onCancel: () -> Unit,
    onRetry: () -> Unit = {},
    isCompleted: Boolean = false,
    isFailed: Boolean = false,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp).height(64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape)) {
                TrackArtwork(
                    url = null,
                    description = "Album artwork for ${progress.title}",
                    modifier = Modifier.fillMaxSize(),
                )
                if (isCompleted) {
                    Icon(Icons.Default.Check, contentDescription = "Downloaded",
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                } else if (isFailed) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = "Download failed",
                        tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                } else {
                    val percent = progress.progressPercent.coerceIn(0, 100)
                    CircularProgressIndicator(
                        progress = { percent / 100f },
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(progress.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(progress.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Delete, contentDescription = "Cancel",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

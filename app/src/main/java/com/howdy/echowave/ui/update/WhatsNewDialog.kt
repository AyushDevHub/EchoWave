package com.howdy.echowave.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.howdy.echowave.data.remote.update.ReleaseNoteSection
import com.howdy.echowave.data.remote.update.ReleaseNotes
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WhatsNewDialog(
    notes: ReleaseNotes,
    onDismiss: () -> Unit,
    onOpenRelease: () -> Unit,
    onOpenPrevious: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What's New in EchoWave") },
        text = {
            Column(
                Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("v${notes.version} · ${formatReleaseDate(notes.publishedAt)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                Text(notes.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                notes.sections.forEach { section ->
                    val heading = when (section.category) {
                        ReleaseNoteSection.Category.NEW_FEATURES -> "New Features"
                        ReleaseNoteSection.Category.IMPROVEMENTS -> "Improvements"
                        ReleaseNoteSection.Category.BUG_FIXES -> "Bug Fixes"
                        ReleaseNoteSection.Category.KNOWN_ISSUES -> "Known Issues"
                        ReleaseNoteSection.Category.OTHER -> section.title
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(heading, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(section.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        dismissButton = {
            Column {
                TextButton(onClick = onOpenRelease) { Text("Full release") }
                TextButton(onClick = onOpenPrevious) { Text("Previous release notes") }
            }
        },
    )
}

private fun formatReleaseDate(value: String?): String {
    if (value.isNullOrBlank()) return "Release date unavailable"
    val parsed = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.parse(value)
    }.getOrNull() ?: return value.take(10)
    return DateFormat.getDateInstance(DateFormat.MEDIUM).format(parsed ?: Date())
}

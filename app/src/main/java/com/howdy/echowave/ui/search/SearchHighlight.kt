package com.howdy.echowave.ui.search

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import java.util.Locale

/** Highlights the case-insensitive occurrences of [query] in [text]. */
fun highlightQuery(text: String, query: String): androidx.compose.ui.text.AnnotatedString {
    if (query.isBlank()) return buildAnnotatedString { append(text) }
    val lowerText = text.lowercase(Locale.ROOT)
    val lowerQuery = query.lowercase(Locale.ROOT)
    return buildAnnotatedString {
        var cursor = 0
        while (true) {
            val idx = lowerText.indexOf(lowerQuery, cursor)
            if (idx < 0) {
                append(text.substring(cursor))
                break
            }
            val end = idx + lowerQuery.length
            append(text.substring(cursor, idx))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(text.substring(idx, end))
            }
            cursor = end
        }
    }
}

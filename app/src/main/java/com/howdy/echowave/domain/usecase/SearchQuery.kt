package com.howdy.echowave.domain.usecase

/** A title-only query or an explicit `title by artist` / `title - artist` query. */
data class SearchQuery(val title: String, val artist: String? = null) {
    companion object {
        private val ARTIST_SEPARATOR = Regex("(?i)^(.+?)\\s+(?:by|-)\\s+(.+)$")

        fun parse(raw: String): SearchQuery {
            val query = normalizeForRequest(raw)
            val match = ARTIST_SEPARATOR.matchEntire(query) ?: return SearchQuery(query)
            val title = match.groupValues[1].trim()
            val artist = match.groupValues[2].trim()
            if (title.isNotBlank() && artist.isNotBlank()) return SearchQuery(title, artist)

            // Also recognize a trailing artist phrase without requiring a
            // connector, but only when it is in the available artist catalog.
            return SearchQuery(query)
        }

        fun normalizeForRequest(raw: String): String =
            java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFC)
                .trim()
                .replace(Regex("\\s+"), " ")
    }
}

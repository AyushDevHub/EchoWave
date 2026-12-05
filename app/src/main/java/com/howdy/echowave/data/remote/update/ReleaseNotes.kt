package com.howdy.echowave.data.remote.update

data class ReleaseNoteSection(
    val title: String,
    val category: Category,
    val content: String,
) {
    enum class Category { NEW_FEATURES, IMPROVEMENTS, BUG_FIXES, KNOWN_ISSUES, OTHER }
}

data class ReleaseNotes(
    val version: String,
    val name: String,
    val publishedAt: String?,
    val releaseUrl: String,
    val sections: List<ReleaseNoteSection>,
) {
    val hasContent: Boolean get() = sections.any { it.content.isNotBlank() }
}

/** Converts only maintainer-provided GitHub release text; it does not invent categories or changes. */
object ReleaseNotesParser {
    private val heading = Regex("^#{1,6}\\s+(.+?)\\s*#*\\s*$")

    fun parse(release: LatestAppRelease): ReleaseNotes {
        val groups = mutableListOf<Pair<String, MutableList<String>>>()
        var currentTitle = "Release notes"
        var currentLines = mutableListOf<String>()
        release.body.lineSequence().forEach { line ->
            val matched = heading.matchEntire(line.trim())
            if (matched != null) {
                if (currentLines.any(String::isNotBlank)) groups += currentTitle to currentLines
                currentTitle = matched.groupValues[1].trim()
                currentLines = mutableListOf()
            } else {
                currentLines += line
            }
        }
        if (currentLines.any(String::isNotBlank)) groups += currentTitle to currentLines

        val sections = groups.mapNotNull { (title, lines) ->
            val content = lines.joinToString("\n").trim()
            if (content.isBlank()) null else ReleaseNoteSection(title, categoryFor(title), content)
        }
        val unheaded = if (sections.isEmpty() && release.body.isNotBlank()) {
            listOf(ReleaseNoteSection("Release notes", ReleaseNoteSection.Category.OTHER, release.body.trim()))
        } else sections
        return ReleaseNotes(
            version = release.version,
            name = release.name,
            publishedAt = release.publishedAt,
            releaseUrl = release.releaseUrl,
            sections = unheaded,
        )
    }

    private fun categoryFor(title: String): ReleaseNoteSection.Category = when (
        title.trim().lowercase().replace(Regex("[^a-z ]"), "").replace(Regex("\\s+"), " ")
    ) {
        "new features", "features", "whats new", "added" -> ReleaseNoteSection.Category.NEW_FEATURES
        "improvements", "improved", "changed" -> ReleaseNoteSection.Category.IMPROVEMENTS
        "bug fixes", "fixes", "fixed" -> ReleaseNoteSection.Category.BUG_FIXES
        "known issues", "known limitations" -> ReleaseNoteSection.Category.KNOWN_ISSUES
        else -> ReleaseNoteSection.Category.OTHER
    }
}

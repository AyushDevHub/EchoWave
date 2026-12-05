package com.howdy.echowave

import com.howdy.echowave.data.remote.update.GitHubRelease
import com.howdy.echowave.data.remote.update.GitHubReleaseChecker
import com.howdy.echowave.data.remote.update.LatestAppRelease
import com.howdy.echowave.data.remote.update.ReleaseAsset
import com.howdy.echowave.data.remote.update.ReleaseNoteSection
import com.howdy.echowave.data.remote.update.ReleaseNotesParser
import com.howdy.echowave.data.remote.update.ReleaseVersionState
import com.howdy.echowave.data.remote.update.SemanticVersion
import com.howdy.echowave.data.remote.update.UpdateCheckResult
import com.howdy.echowave.data.remote.update.fetchStableRelease
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseUpdateTest {
    @Test fun `semantic version comparison handles numeric and prerelease precedence`() {
        assertTrue(SemanticVersion.isNewer("1.10.0", "1.9.9"))
        assertTrue(SemanticVersion.isNewer("1.2.0", "1.2.0-rc.2"))
        assertTrue(SemanticVersion.isNewer("1.2.0-rc.10", "1.2.0-rc.2"))
        assertFalse(SemanticVersion.isNewer("1.2.0+build.5", "1.2.0+build.1"))
        assertFalse(SemanticVersion.isNewer("1.02.0", "1.1.0"))
    }

    @Test fun `release parser selects highest stable and ignores drafts and prereleases`() {
        val releases = listOf(
            release("1.4.0", draft = true),
            release("1.5.0-rc.1", prerelease = true),
            release("1.3.9"),
            release("1.3.10"),
        )
        assertEquals("1.3.10", GitHubReleaseChecker.selectLatestStable(releases, "1.3.0")?.version)
        assertNull(GitHubReleaseChecker.selectLatestStable(releases, "1.3.10"))
    }

    @Test fun `release notes parser uses only supplied headings and content`() {
        val notes = ReleaseNotesParser.parse(
            LatestAppRelease(
                version = "1.4.0",
                name = "EchoWave 1.4.0",
                body = "## What's new\n- Search improvements\n\n## Bug Fixes\n- Fixed stale suggestions\n\n## Known Issues\n- Provider availability varies",
                publishedAt = "2026-12-01T00:00:00Z",
                releaseUrl = "https://github.com/AyushDevHub/EchoWave/releases/tag/v1.4.0",
            ),
        )
        assertEquals(
            listOf(
                ReleaseNoteSection.Category.NEW_FEATURES,
                ReleaseNoteSection.Category.BUG_FIXES,
                ReleaseNoteSection.Category.KNOWN_ISSUES,
            ),
            notes.sections.map { it.category },
        )
        assertEquals("- Search improvements", notes.sections.first().content)
    }

    @Test fun `notification and whats new state are version scoped and dismissible`() {
        assertTrue(ReleaseVersionState.shouldNotify("1.4.0", null, null))
        assertFalse(ReleaseVersionState.shouldNotify("1.4.0", null, "1.4.0"))
        assertFalse(ReleaseVersionState.shouldNotify("1.4.0", "1.4.0", null))
        assertTrue(ReleaseVersionState.shouldNotify("1.4.1", "1.4.0", "1.4.0"))

        assertTrue(ReleaseVersionState.shouldShowWhatsNew("1.4.0", "1.3.0", null))
        assertFalse(ReleaseVersionState.shouldShowWhatsNew("1.4.0", "1.3.0", "1.4.0"))
        assertFalse(ReleaseVersionState.shouldShowWhatsNew("1.3.0", "1.3.0", null))
        assertFalse(ReleaseVersionState.shouldShowWhatsNew("1.4.0", null, null))
    }

    @Test fun `network errors become recoverable update failures`() = runBlocking {
        val result = fetchStableRelease { throw java.io.IOException("rate limited") }
        assertEquals(UpdateCheckResult.Failure("rate limited"), result)
    }

    private fun release(version: String, draft: Boolean = false, prerelease: Boolean = false) = GitHubRelease(
        version = version,
        name = "EchoWave $version",
        body = "",
        publishedAt = null,
        htmlUrl = "https://github.com/AyushDevHub/EchoWave/releases/tag/v$version",
        prerelease = prerelease,
        draft = draft,
        assets = listOf(ReleaseAsset("EchoWave-$version.apk", 0)),
    )
}

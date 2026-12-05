package com.howdy.echowave.data.remote.update

import com.howdy.echowave.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class LatestAppRelease(
    val version: String,
    val name: String,
    val body: String,
    val publishedAt: String?,
    val releaseUrl: String,
) {
    val summary: String
        get() = body.lineSequence()
            .map(String::trim)
            .firstOrNull { it.isNotEmpty() && !it.startsWith('#') }
            ?.removePrefix("- ")
            ?.removePrefix("* ")
            ?.take(180)
            .orEmpty()
            .ifBlank { "A new EchoWave release is available." }
}

/** Public release metadata only. This checker never downloads or installs an APK. */
object GitHubReleaseChecker {
    private const val API_ROOT = "https://api.github.com/repos"
    private const val REPO_OWNER = BuildConfig.GITHUB_REPO_OWNER
    private const val REPO_NAME = BuildConfig.GITHUB_REPO_NAME
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun latestStable(currentVersion: String): LatestAppRelease? = withContext(Dispatchers.IO) {
        val releases = get("$API_ROOT/$REPO_OWNER/$REPO_NAME/releases?per_page=100", currentVersion)
        parseReleaseList(releases)
            .asSequence()
            .filterNot { it.draft || it.prerelease }
            .filter { SemanticVersion.parse(it.version) != null }
            .filter { release -> release.assets.any { it.name == "EchoWave-${release.version}.apk" } }
            .maxWithOrNull { a, b -> SemanticVersion.compare(a.version, b.version) }
            ?.let(::toLatestAppRelease)
    }

    suspend fun releaseForVersion(version: String): LatestAppRelease = withContext(Dispatchers.IO) {
        val encodedTag = java.net.URLEncoder.encode("v$version", Charsets.UTF_8.name())
        val body = get("$API_ROOT/$REPO_OWNER/$REPO_NAME/releases/tags/$encodedTag", version)
        toLatestAppRelease(parseRelease(JSONObject(body)))
    }

    /** Public aggregate from GitHub; this does not identify installs or users. */
    suspend fun latestApkDownloadCount(): Int = withContext(Dispatchers.IO) {
        val releases = parseReleaseList(get("$API_ROOT/$REPO_OWNER/$REPO_NAME/releases?per_page=100", "stats"))
            .filterNot { it.draft || it.prerelease }
        val latest = releases.maxWithOrNull { a, b -> SemanticVersion.compare(a.version, b.version) }
            ?: return@withContext 0
        latest.assets.firstOrNull { it.name == "EchoWave-${latest.version}.apk" }?.downloadCount ?: 0
    }

    private fun get(url: String, userAgentVersion: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "EchoWave-Android/$userAgentVersion")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val suffix = if (response.code == 403 || response.code == 429) " (rate limited)" else ""
                throw IOException("GitHub release request failed: HTTP ${response.code}$suffix")
            }
            return response.body?.string()?.takeIf(String::isNotBlank)
                ?: throw IOException("GitHub returned an empty release response")
        }
    }

    internal fun parseReleaseList(json: String): List<GitHubRelease> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            runCatching { parseRelease(array.getJSONObject(index)) }.getOrNull()
        }
    }

    internal fun parseRelease(json: JSONObject): GitHubRelease {
        val tag = json.optString("tag_name").trim()
        val version = tag.removePrefix("v")
        require(SemanticVersion.parse(version) != null) { "Release tag is not semantic versioning" }
        val assetsJson = json.optJSONArray("assets") ?: JSONArray()
        val assets = (0 until assetsJson.length()).mapNotNull { index ->
            assetsJson.optJSONObject(index)?.let { asset ->
                ReleaseAsset(asset.optString("name"), asset.optInt("download_count"))
            }
        }
        return GitHubRelease(
            version = version,
            name = json.optString("name").ifBlank { "EchoWave $version" },
            body = json.optString("body").takeUnless { it == "null" }.orEmpty(),
            publishedAt = json.optString("published_at").takeUnless { it == "null" || it.isBlank() },
            htmlUrl = json.optString("html_url").takeIf { it.startsWith("https://github.com/") }
                ?: "https://github.com/$REPO_OWNER/$REPO_NAME/releases/tag/$tag",
            prerelease = json.optBoolean("prerelease"),
            draft = json.optBoolean("draft"),
            assets = assets,
        )
    }

    private fun toLatestAppRelease(release: GitHubRelease) = LatestAppRelease(
        version = release.version,
        name = release.name,
        body = release.body,
        publishedAt = release.publishedAt,
        releaseUrl = release.htmlUrl,
    )

    internal fun isNewerVersion(latest: String, installed: String): Boolean =
        SemanticVersion.isNewer(latest, installed)

    internal fun selectLatestStable(releases: List<GitHubRelease>, installed: String): GitHubRelease? =
        releases.asSequence()
            .filterNot { it.draft || it.prerelease }
            .filter { SemanticVersion.parse(it.version) != null }
            .filter { SemanticVersion.isNewer(it.version, installed) }
            .maxWithOrNull { a, b -> SemanticVersion.compare(a.version, b.version) }
}

internal data class ReleaseAsset(val name: String, val downloadCount: Int)

internal data class GitHubRelease(
    val version: String,
    val name: String,
    val body: String,
    val publishedAt: String?,
    val htmlUrl: String,
    val prerelease: Boolean,
    val draft: Boolean,
    val assets: List<ReleaseAsset>,
) {
    fun toLatestAppRelease() = LatestAppRelease(version, name, body, publishedAt, htmlUrl)
}

/** Semantic Versioning 2.0 comparison; build metadata does not affect precedence. */
internal object SemanticVersion {
    private val pattern = Regex(
        "^[vV]?(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(?:-([0-9A-Za-z.-]+))?(?:\\+[0-9A-Za-z.-]+)?$",
    )

    data class Parsed(val major: Long, val minor: Long, val patch: Long, val prerelease: List<String>?)

    fun parse(value: String): Parsed? {
        val match = pattern.matchEntire(value.trim()) ?: return null
        val prerelease = match.groupValues[4].takeIf(String::isNotEmpty)?.split('.')
        if (prerelease?.any { it.isEmpty() || (it.length > 1 && it.all(Char::isDigit) && it.startsWith('0')) } == true) {
            return null
        }
        return Parsed(
            major = match.groupValues[1].toLongOrNull() ?: return null,
            minor = match.groupValues[2].toLongOrNull() ?: return null,
            patch = match.groupValues[3].toLongOrNull() ?: return null,
            prerelease = prerelease,
        )
    }

    fun compare(left: String, right: String): Int {
        val a = parse(left) ?: return -1
        val b = parse(right) ?: return 1
        compareValuesBy(a, b, Parsed::major, Parsed::minor, Parsed::patch).takeIf { it != 0 }?.let { return it }
        val ap = a.prerelease
        val bp = b.prerelease
        if (ap == null && bp == null) return 0
        if (ap == null) return 1
        if (bp == null) return -1
        for (index in 0 until minOf(ap.size, bp.size)) {
            val ai = ap[index]
            val bi = bp[index]
            val an = ai.toLongOrNull()
            val bn = bi.toLongOrNull()
            val comparison = when {
                an != null && bn != null -> an.compareTo(bn)
                an != null -> -1
                bn != null -> 1
                else -> ai.compareTo(bi)
            }
            if (comparison != 0) return comparison
        }
        return ap.size.compareTo(bp.size)
    }

    fun isNewer(latest: String, installed: String): Boolean =
        parse(latest) != null && parse(installed) != null && compare(latest, installed) > 0
}

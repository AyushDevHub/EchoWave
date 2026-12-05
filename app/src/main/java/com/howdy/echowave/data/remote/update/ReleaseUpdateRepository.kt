package com.howdy.echowave.data.remote.update

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

interface ReleaseService {
    suspend fun latestStable(currentVersion: String): LatestAppRelease?
    suspend fun releaseForVersion(version: String): LatestAppRelease
}

object GitHubReleaseService : ReleaseService {
    override suspend fun latestStable(currentVersion: String) = GitHubReleaseChecker.latestStable(currentVersion)
    override suspend fun releaseForVersion(version: String) = GitHubReleaseChecker.releaseForVersion(version)
}

class ReleaseUpdateRepository(
    context: Context,
    private val service: ReleaseService = GitHubReleaseService,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val checkMutex = Mutex()
    private val _updateResult = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Checking)
    val updateResult: StateFlow<UpdateCheckResult> = _updateResult
    private val _whatsNew = MutableStateFlow<ReleaseNotes?>(null)
    val whatsNew: StateFlow<ReleaseNotes?> = _whatsNew

    suspend fun startup(installedVersion: String) {
        detectInstalledUpgrade(installedVersion)?.let { _whatsNew.value = it }
        checkForUpdate(installedVersion)
    }

    suspend fun checkForUpdate(installedVersion: String, force: Boolean = false): UpdateCheckResult = checkMutex.withLock {
        val cached = readLatest()
        val elapsed = clockMs() - preferences.getLong(KEY_LAST_CHECK, 0L)
        if (!force && elapsed in 0 until CHECK_INTERVAL_MS) {
            return@withLock publish(UpdateCheckResult.Success(cached?.takeIf { SemanticVersion.isNewer(it.version, installedVersion) }))
        }
        when (val fetch = fetchStableRelease { service.latestStable(installedVersion) }) {
            is UpdateCheckResult.Success -> {
                val fetchedLatest = fetch.release
                val latest = fetchedLatest?.takeIf { SemanticVersion.isNewer(it.version, installedVersion) }
                preferences.edit()
                    .putLong(KEY_LAST_CHECK, clockMs())
                    .putString(KEY_LATEST_RELEASE, fetchedLatest?.let(::encodeRelease))
                    .apply()
                fetchedLatest?.let(::cacheRelease)
                publish(UpdateCheckResult.Success(latest))
            }
            is UpdateCheckResult.Failure -> {
                val usableCached = cached?.takeIf { SemanticVersion.isNewer(it.version, installedVersion) }
                if (usableCached != null) publish(UpdateCheckResult.Success(usableCached))
                else publish(fetch)
            }
            UpdateCheckResult.Checking -> publish(fetch)
        }
    }

    suspend fun releaseNotes(version: String): ReleaseNotes? {
        readRelease(version)?.let { return ReleaseNotesParser.parse(it) }
        val cachedLatest = readLatest()?.takeIf { it.version == version }
        if (cachedLatest != null) return ReleaseNotesParser.parse(cachedLatest)
        return try {
            service.releaseForVersion(version).also(::cacheRelease).let(ReleaseNotesParser::parse)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }

    suspend fun cachedOrFetchWhatsNew(version: String): ReleaseNotes? = releaseNotes(version)?.takeIf { it.hasContent }

    suspend fun showWhatsNew(version: String) {
        _whatsNew.value = cachedOrFetchWhatsNew(version)
    }

    fun dismissWhatsNew(version: String) {
        markWhatsNewSeen(version)
        _whatsNew.value = null
    }

    /** Returns true only when a previously installed app version changed and its notes have content. */
    suspend fun detectInstalledUpgrade(installedVersion: String): ReleaseNotes? {
        val lastSeen = preferences.getString(KEY_LAST_SEEN_APP_VERSION, null)
        if (lastSeen == null) {
            preferences.edit().putString(KEY_LAST_SEEN_APP_VERSION, installedVersion).apply()
            return null
        }
        if (!ReleaseVersionState.shouldShowWhatsNew(
                installedVersion,
                lastSeen,
                preferences.getString(KEY_WHATS_NEW_DISMISSED, null),
            )
        ) return null
        val notes = cachedOrFetchWhatsNew(installedVersion) ?: run {
            // Advance the baseline only when no release notes exist, so a failed network
            // request can still show the notes on a later startup when the API recovers.
            return null
        }
        markWhatsNewSeen(installedVersion)
        return notes
    }

    fun markWhatsNewSeen(version: String) {
        preferences.edit()
            .putString(KEY_LAST_SEEN_APP_VERSION, version)
            .putString(KEY_WHATS_NEW_DISMISSED, version)
            .apply()
    }

    fun dismissedVersion(): String? = preferences.getString(KEY_DISMISSED_NOTIFICATION, null)

    fun wasNotificationShown(version: String): Boolean =
        !ReleaseVersionState.shouldNotify(
            version,
            preferences.getString(KEY_NOTIFIED_VERSION, null),
            preferences.getString(KEY_DISMISSED_NOTIFICATION, null),
        )

    fun markNotificationShown(version: String) {
        preferences.edit().putString(KEY_NOTIFIED_VERSION, version).apply()
    }

    fun markNotificationDismissed(version: String) {
        preferences.edit().putString(KEY_DISMISSED_NOTIFICATION, version).apply()
    }

    private fun cacheRelease(release: LatestAppRelease) {
        preferences.edit().putString(noteKey(release.version), encodeRelease(release)).apply()
    }

    private fun readLatest(): LatestAppRelease? =
        preferences.getString(KEY_LATEST_RELEASE, null)?.let(::decodeRelease)

    private fun readRelease(version: String): LatestAppRelease? =
        preferences.getString(noteKey(version), null)?.let(::decodeRelease)

    private fun encodeRelease(release: LatestAppRelease): String = JSONObject()
        .put("version", release.version)
        .put("name", release.name)
        .put("body", release.body)
        .put("published_at", release.publishedAt)
        .put("html_url", release.releaseUrl)
        .toString()

    private fun decodeRelease(json: String): LatestAppRelease? = runCatching {
        val value = JSONObject(json)
        LatestAppRelease(
            version = value.getString("version"),
            name = value.optString("name"),
            body = value.optString("body"),
            publishedAt = value.optString("published_at").takeIf(String::isNotBlank),
            releaseUrl = value.getString("html_url"),
        )
    }.getOrNull()

    private fun noteKey(version: String) = "$KEY_NOTES_PREFIX$version"

    private fun publish(result: UpdateCheckResult): UpdateCheckResult {
        _updateResult.value = result
        return result
    }

    companion object {
        private const val PREFS = "release_updates"
        private const val KEY_LAST_CHECK = "last_check_ms"
        private const val KEY_LATEST_RELEASE = "latest_stable_release"
        private const val KEY_NOTES_PREFIX = "release_notes_"
        private const val KEY_LAST_SEEN_APP_VERSION = "last_seen_app_version"
        private const val KEY_WHATS_NEW_DISMISSED = "whats_new_dismissed_version"
        private const val KEY_NOTIFIED_VERSION = "notified_version"
        private const val KEY_DISMISSED_NOTIFICATION = "dismissed_notification_version"
        const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }
}

sealed interface UpdateCheckResult {
    data object Checking : UpdateCheckResult
    data class Success(val release: LatestAppRelease?) : UpdateCheckResult
    data class Failure(val message: String) : UpdateCheckResult
}

internal suspend fun fetchStableRelease(fetch: suspend () -> LatestAppRelease?): UpdateCheckResult = try {
    UpdateCheckResult.Success(fetch())
} catch (error: kotlinx.coroutines.CancellationException) {
    throw error
} catch (error: Exception) {
    UpdateCheckResult.Failure(error.message ?: "Update check failed")
}

/** Pure version-key rules shared by the app and unit tests. */
internal object ReleaseVersionState {
    fun shouldNotify(version: String, notifiedVersion: String?, dismissedVersion: String?): Boolean =
        notifiedVersion != version && dismissedVersion != version

    fun shouldShowWhatsNew(installedVersion: String, lastSeenVersion: String?, dismissedVersion: String?): Boolean =
        lastSeenVersion != null &&
            SemanticVersion.isNewer(installedVersion, lastSeenVersion) &&
            dismissedVersion != installedVersion
}

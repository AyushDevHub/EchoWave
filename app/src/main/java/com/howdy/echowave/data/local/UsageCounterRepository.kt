package com.howdy.echowave.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * On-device app launch counter. This cannot provide project-wide statistics.
 *
 * Privacy guarantees:
 * - Only a launch-increment counter is stored locally; nothing is sent.
 * - No persistent identifiers, no IP, no song/search/music data, no device IDs.
 * - Respects the opt-out setting ([UsageCounterOptOut]).
 * - Counts are local to this installation and are not a measure of project use.
 */
class UsageCounterRepository(
    private val store: DataStore<Preferences>,
) {
    val launches: Flow<Long> =
        store.data.map { prefs -> prefs[LAUNCHES] ?: 0L }

    val lastLaunchAt: Flow<Long> =
        store.data.map { prefs -> prefs[LAST_LAUNCH_AT] ?: 0L }

    suspend fun recordLaunch(optOut: Boolean = false) {
        if (optOut) return
        store.edit { prefs ->
            val next = (prefs[LAUNCHES] ?: 0L) + 1
            prefs[LAUNCHES] = next
            prefs[LAST_LAUNCH_AT] = System.currentTimeMillis()
        }
    }

    companion object {
        private val LAUNCHES = longPreferencesKey("usage_counter_launches")
        private val LAST_LAUNCH_AT = longPreferencesKey("usage_counter_last_launch_at")
    }
}

/** Opt-out key for the anonymous usage counter. Stored in the same DataStore. */
fun UsageCounterOptOutKey(store: DataStore<Preferences>) =
    booleanPreferencesKey("usage_counter_opt_out")

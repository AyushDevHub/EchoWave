package com.howdy.echowave

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.howdy.echowave.data.local.EchoWaveDb
import com.howdy.echowave.data.local.SearchHistoryRepository
import com.howdy.echowave.data.local.SettingsRepository
import com.howdy.echowave.data.local.UsageCounterRepository
import com.howdy.echowave.data.local.ListeningSummaryRepositoryImpl
import com.howdy.echowave.data.local.LocalAudioRepositoryImpl
import com.howdy.echowave.data.remote.fallback.BravePipeFallbackResolver
import com.howdy.echowave.data.remote.fallback.NewPipeFallbackResolver
import com.howdy.echowave.data.remote.innertube.InnerTubeMusicSource
import com.howdy.echowave.data.remote.innertube.InnerTubeStreamResolver
import com.howdy.echowave.data.remote.innertube.StreamProbe
import com.howdy.echowave.data.remote.innertube.StreamRegistry
import com.howdy.echowave.data.remote.innertube.VisitorBootstrap
import com.howdy.echowave.data.remote.innertube.VisitorStore
import com.howdy.echowave.data.remote.innertube.buildInnerTubeApi
import com.howdy.echowave.data.remote.lyrics.LyricsRepository
import com.howdy.echowave.data.repository.DiscoveryRepositoryImpl
import com.howdy.echowave.data.remote.potoken.WebViewPoTokenProvider
import com.howdy.echowave.data.repository.LibraryRepositoryImpl
import com.howdy.echowave.playback.PlaybackSessionConnector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.howdy.echowave.data.repository.MusicRepositoryImpl
import com.howdy.echowave.domain.repository.LocalAudioRepository
import com.howdy.echowave.domain.source.ChainedStreamResolver
import com.howdy.echowave.playback.Media3PlaybackController

/**
 * Manual composition root. Single swap point for sources/resolvers.
 * Real InnerTube is now default; fakes remain for offline UI work.
 */
class AppContainer(ctx: Context) {
    private val appCtx = ctx.applicationContext

    val db: EchoWaveDb by lazy {
        // v1 shipped: preserve user library/favorites on upgrade.
        // Add explicit migrations for future schema changes; destructive
        // fallback remains only as a last resort for unmigrated versions.
        Room.databaseBuilder(appCtx, EchoWaveDb::class.java, "echowave.db")
            .addMigrations(EchoWaveDb.MIGRATION_1_2, EchoWaveDb.MIGRATION_2_3, EchoWaveDb.MIGRATION_3_4)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    val prefs by lazy {
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            migrations = listOf(SharedPreferencesMigration(appCtx, "echowave_prefs")),
        ) { appCtx.preferencesDataStoreFile("echowave_prefs") }
    }

    private val innerTubeApi by lazy {
        buildInnerTubeApi(debug = com.howdy.echowave.BuildConfig.DEBUG, visitor = { visitorStore.current() })
    }

    val musicSource by lazy { InnerTubeMusicSource(innerTubeApi, visitorStore) }

    /** visitorData echoed by InnerTube; bound into requests + token sessions. */
    val visitorStore by lazy { VisitorStore.sharedPrefs(appCtx) }

    val streamRegistry by lazy { StreamRegistry() }

    private val probe by lazy { StreamProbe() }

    /** Local WebView BotGuard minting (Echo-Music approach). Null-safe: failures -> no token. */
    val poTokens by lazy {
        WebViewPoTokenProvider(
            appCtx,
            sessionOf = { visitorStore.current() ?: WebViewPoTokenProvider.ANONYMOUS_SESSION },
        ).also { it.prewarm() }
    }

    val streamResolver by lazy {
        ChainedStreamResolver(
            listOf(
                InnerTubeStreamResolver(innerTubeApi, poTokens, visitorStore, probe, streamRegistry),
                NewPipeFallbackResolver(),
                BravePipeFallbackResolver(),
            ),
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Eager startup work. MUST be called from Application.onCreate —
     * leaving this lazy is what made the first tap pay the 20 s cold
     * tax (WebView BotGuard + visitor bootstrap on the play path).
     */
    fun startup() {
        scope.launch {
            releaseUpdateRepo.startup(com.howdy.echowave.BuildConfig.VERSION_NAME)
        }
        scope.launch {
            if (visitorStore.current() == null) {
                VisitorBootstrap.fetch()?.let { visitorStore.offer(it) }
            }
        }
        scope.launch {
            runCatching {
                dnaRepository.prune()
                dnaRepository.recompute()
            }
        }
        poTokens.prewarm()
        // Record an anonymous aggregate launch for project statistics.
        // Honours the opt-out setting; transmits no personal or music data.
        scope.launch {
            val optOut = settingsRepo.usageCounterOptOut.first()
            runCatching { usageCounterRepo.recordLaunch(optOut) }
        }
    }

    val localAudioRepo: LocalAudioRepository by lazy { LocalAudioRepositoryImpl(appCtx, db.downloadedTrackDao()) }
    val downloadManager by lazy {
        com.howdy.echowave.data.download.TrackDownloadManager(
            context = appCtx,
            streamResolver = streamResolver,
            downloadedTrackDao = db.downloadedTrackDao(),
            applicationScope = scope,
        )
    }
    val releaseUpdateRepo by lazy {
        com.howdy.echowave.data.remote.update.ReleaseUpdateRepository(appCtx)
    }
    val musicRepo by lazy { MusicRepositoryImpl(musicSource, streamResolver, localAudioRepo) }
    val discoveryRepo by lazy { DiscoveryRepositoryImpl(innerTubeApi, visitorStore) }
    val libraryRepo by lazy { LibraryRepositoryImpl(db.trackDao(), db.playlistDao()) }
    val dnaRepository by lazy {
        com.howdy.echowave.data.dna.DnaRepositoryImpl(db.listeningEventDao(), prefs, scope)
    }
    val listeningSummaryRepository by lazy {
        ListeningSummaryRepositoryImpl(db.listeningEventDao())
    }
    val historyRepo by lazy { SearchHistoryRepository(prefs) }
    val usageCounterRepo by lazy { UsageCounterRepository(prefs) }
    val lyricsRepo by lazy { LyricsRepository() }
    val settingsRepo by lazy { SettingsRepository(prefs) }
    val candidateCache by lazy { com.howdy.echowave.domain.recommendation.CandidateCache() }
    val radioCandidateSource by lazy {
        com.howdy.echowave.data.remote.innertube.InnerTubeRadioCandidateSource(innerTubeApi, visitorStore, candidateCache)
    }
    val libraryCandidateSource by lazy {
        com.howdy.echowave.data.repository.LibraryCandidateSource(db.trackDao())
    }
    val candidatePipeline by lazy {
        com.howdy.echowave.domain.recommendation.CandidatePipeline(
            listOf(radioCandidateSource, libraryCandidateSource),
        )
    }

    val playback by lazy {
        Media3PlaybackController(
            music = musicRepo,
            library = libraryRepo,
            dna = dnaRepository,
            candidatePipeline = candidatePipeline,
            dnaProfileProvider = { dnaRepository.currentProfile() },
            favoriteTrackIdsProvider = { libraryRepo.favorites().mapTo(mutableSetOf()) { it.id } },
            recentPlayedProvider = { libraryRepo.history(50) },
        )
    }

    /**
     * Single app-lifetime session connection. Activity recreation reuses it
     * (connect is idempotent); it is intentionally never released on
     * backgrounding — release would deafen notification/lock-screen and
     * end-of-track advance while audio continues in the service.
     */
    val sessionConnector by lazy { PlaybackSessionConnector(appCtx, playback) }
}

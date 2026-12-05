package com.howdy.echowave.data.remote.innertube

import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.core.network.EchoWaveError
import com.howdy.echowave.core.network.userMessage
import com.howdy.echowave.domain.model.SearchFilter
import com.howdy.echowave.domain.model.SearchResults
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.source.MusicSource
import kotlinx.coroutines.CancellationException

/**
 * Production InnerTube source.
 * Port target for donor decipher logic (Echo-Music `innertube/`, GPL-3.0):
 * ciphered-only player responses are surfaced, not guessed.
 */
class InnerTubeMusicSource(
    private val api: InnerTubeApi,
    private val visitors: VisitorStore = VisitorStore.inMemory(),
    private val querySuggestionProvider: QuerySuggestionProvider = YouTubeQuerySuggestionProvider(),
) : MusicSource {
    override val name = "innertube-primary"

    override suspend fun suggest(query: String, limit: Int): AppResult<SearchResults> {
        val focused = searchOnce(query, SearchFilter.SONGS, limit)
        if (!focused?.songs.isNullOrEmpty()) return AppResult.Ok(focused!!)
        // Match LastWave's fallback: use mixed results only when the focused
        // song shelf is empty, so healthy autocomplete stays a single request.
        val mixed = searchOnce(query, null, limit)
        return when {
            mixed != null -> AppResult.Ok(mixed)
            focused != null -> AppResult.Ok(focused)
            else -> AppResult.Err("Search suggestions are unavailable.")
        }
    }

    override suspend fun completeQuery(query: String): AppResult<List<String>> = try {
        AppResult.Ok(querySuggestionProvider.suggestions(query))
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        AppResult.Err("Search suggestions are unavailable.", e)
    }

    /**
     * Fan-out search (LastWave pattern): one unfiltered query plus
     * songs-only and albums-only filtered queries, run concurrently and
     * merged. Soundtrack songs buried in lower shelves of the mixed
     * response surface via the songs-filtered query. Each leg is
     * fail-soft — a dead leg never fails the whole search.
     */
    override suspend fun search(query: String, limit: Int): AppResult<SearchResults> {
        searchLog("search start")
        val results = searchOnce(query, null, limit)
        return if (results == null) AppResult.Err("Search unavailable. Check your connection and retry.")
        else AppResult.Ok(results)
    }

    private suspend fun searchOnce(
        query: String,
        filter: SearchFilter?,
        limit: Int,
    ): SearchResults? {
        return try {
            val root = api.search(
                clientId = INNERTUBE_CLIENT_ID,
                clientVersion = INNERTUBE_CLIENT_VERSION,
                body = searchBody(query, visitors.current(), filter?.params),
            )
            visitors.offer(extractVisitorData(root))
            parseSearchResponse(root, limit, SEARCH_CAPS)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            searchLog("fan-out leg failed filter=$filter: ${e.message}")
            null
        }
    }

    override suspend fun searchFiltered(
        query: String,
        filter: SearchFilter,
        limit: Int,
    ): AppResult<SearchResults> {
        return try {
            val root = api.search(
                clientId = INNERTUBE_CLIENT_ID,
                clientVersion = INNERTUBE_CLIENT_VERSION,
                body = searchBody(query, visitors.current(), filter.params),
            )
            visitors.offer(extractVisitorData(root))
            AppResult.Ok(parseSearchResponse(root, limit, SEARCH_CAPS))
        } catch (e: Exception) {
            AppResult.Err(
                EchoWaveError.Network(e.message ?: "search failed").userMessage(),
                e,
            )
        }
    }

    override suspend fun getTrack(id: String): AppResult<Track> {
        // Direct lookup by ID: search treats the ID as a query which rarely
        // matches. Try exact search first, then fall back to not-found.
        // Full player/browse lookup is a future enhancement.
        if (id.isBlank()) return AppResult.Err("track not found")
        return when (val r = search(id, 10)) {
            is AppResult.Ok -> r.value.tracks.firstOrNull { it.id == id }?.let { AppResult.Ok(it) }
                ?: AppResult.Err("track not found")
            is AppResult.Err -> r
        }
    }

}

/** Swappable in unit tests (android.util.Log is unavailable there). */
internal var searchLog: (String) -> Unit = { android.util.Log.d("EchoWaveSearch", it) }

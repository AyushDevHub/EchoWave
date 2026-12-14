package com.howdy.echowave.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.data.local.SearchHistoryRepository
import com.howdy.echowave.domain.model.SearchItem
import com.howdy.echowave.domain.model.SearchResults
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.usecase.SearchTracksUseCase
import com.howdy.echowave.playback.PlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.LinkedHashMap

/** Section filter chips, home style. Pure state holder. */
enum class SearchSection { ALL, TOP, SONGS, ALBUMS, ARTISTS, PLAYLISTS, VIDEOS, EPISODES }

data class SearchSuggestion(
    val kind: SuggestionKind,
    val title: String,
    val subtitle: String = "",
    val track: Track? = null,
    val query: String? = null,
    val artworkUrl: String? = track?.artworkUrl,
) {
    enum class SuggestionKind { RECENT, QUERY, SONG, ARTIST, ALBUM }
}

data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val results: SearchResults = SearchResults.empty(),
    val suggestions: List<SearchSuggestion> = emptyList(),
    val suggestionsLoading: Boolean = false,
    val suggestionsError: String? = null,
    val section: SearchSection = SearchSection.ALL,
    val recent: List<String> = emptyList(),
    val error: String? = null,
    val submitted: Boolean = false,
) {
    val topResult: SearchItem? get() = results.topResult
    val songs: List<Track> get() = results.songs
    val albums: List<SearchItem.Album>
        get() = results.items.filterIsInstance<SearchItem.Album>()
    val artists: List<SearchItem.Artist>
        get() = results.items.filterIsInstance<SearchItem.Artist>()
    val playlists: List<SearchItem.Playlist>
        get() = results.items.filterIsInstance<SearchItem.Playlist>()
    val videos: List<Track> get() = results.videos
    val episodes: List<Track> get() = results.episodes

    fun shows(s: SearchSection): Boolean = section == SearchSection.ALL || section == s
}

class SearchViewModel(
    private val search: SearchTracksUseCase,
    private val history: SearchHistoryRepository,
    private val playback: PlaybackController?,
) : ViewModel() {
    private val _ui = MutableStateFlow(SearchUiState())
    val ui: StateFlow<SearchUiState> = _ui
    private var job: Job? = null
    private var completionJob: Job? = null
    private var suggestionsQuery: String? = null
    private val completionCache = object : LinkedHashMap<String, List<String>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > 24
    }

    init {
        viewModelScope.launch {
            history.recent.collect { recent ->
                _ui.value = _ui.value.copy(recent = recent)
            }
        }
    }

    fun onQuery(q: String) {
        _ui.value = _ui.value.copy(
            query = q, error = null, submitted = false,
            results = SearchResults.empty(), loading = false,
            suggestions = emptyList(), suggestionsLoading = false,
            suggestionsError = null,
        )
        job?.cancel()
        fetchSuggestions(q)
        if (q.isBlank()) {
            _ui.value = _ui.value.copy(results = SearchResults.empty(), loading = false)
            return
        }
    }

    fun submitQuery(raw: String = _ui.value.query) {
        val q = raw.trim()
        _ui.value = _ui.value.copy(query = q, error = null, suggestions = emptyList())
        _ui.value = _ui.value.copy(submitted = true)
        completionJob?.cancel()
        job?.cancel()
        if (q.isBlank()) {
            _ui.value = _ui.value.copy(results = SearchResults.empty(), loading = false)
            return
        }
        val requestQuery = q
        job = viewModelScope.launch {
            _ui.value = _ui.value.copy(loading = true)
            try {
                val currentTrack = playback?.state?.value?.currentTrack
                when (val r = search(q, currentTrack)) {
                    is AppResult.Ok -> {
                        if (_ui.value.query == requestQuery && _ui.value.submitted) {
                            _ui.value = _ui.value.copy(loading = false, results = r.value)
                        }
                        if (r.value.items.isNotEmpty()) history.save(q)
                    }
                    is AppResult.Err -> if (_ui.value.query == requestQuery && _ui.value.submitted) {
                        _ui.value = _ui.value.copy(loading = false, error = r.message)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (_ui.value.query == requestQuery && _ui.value.submitted) {
                    _ui.value = _ui.value.copy(loading = false, error = e.message ?: "Search failed")
                }
            }
        }
    }

    fun onQueryAndSearch(q: String) {
        onQuery(q)
        submitQuery(q)
    }

    private fun fetchSuggestions(q: String) {
        completionJob?.cancel()
        val clean = q.trim()
        val key = clean.lowercase()
        if (clean.isEmpty()) {
            suggestionsQuery = ""
            _ui.value = _ui.value.copy(suggestions = emptyList(), suggestionsLoading = false)
            return
        }
        suggestionsQuery = key
        val cached = completionCache[key]
        publishSuggestions(key, loading = cached == null)

        if (cached == null) completionJob = viewModelScope.launch {
            delay(120)
            try {
                when (val result = search.completeQuery(clean)) {
                    is AppResult.Ok -> {
                        completionCache[key] = result.value
                        publishSuggestions(key, loading = false)
                    }
                    is AppResult.Err -> {
                        if (suggestionsQuery == key) _ui.value = _ui.value.copy(
                            suggestionsLoading = false,
                            suggestionsError = result.message,
                        )
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (suggestionsQuery == key) _ui.value = _ui.value.copy(
                    suggestionsLoading = false,
                    suggestionsError = e.message ?: "Suggestions unavailable",
                )
            }
        }
    }

    /**
     * While typing we only offer text completions. Catalogue rows (songs,
     * artists, albums) appear after the query is submitted, so the list never
     * mixes two different kinds of result.
     */
    private fun publishSuggestions(key: String, loading: Boolean) {
        if (suggestionsQuery != key) return
        val completions = completionCache[key].orEmpty()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.equals(key, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(MAX_TEXT_SUGGESTIONS)
            .map { query -> SearchSuggestion(SearchSuggestion.SuggestionKind.QUERY, query, query = query) }
        _ui.value = _ui.value.copy(
            suggestions = completions,
            suggestionsLoading = loading,
            suggestionsError = null,
        )
    }

    fun selectSuggestion(suggestion: SearchSuggestion): String {
        val selectedQuery = suggestion.query ?: when (suggestion.kind) {
            SearchSuggestion.SuggestionKind.SONG -> listOf(suggestion.title, suggestion.subtitle)
                .filter(String::isNotBlank).joinToString(" ")
            else -> suggestion.title
        }
        _ui.value = _ui.value.copy(query = selectedQuery, suggestions = emptyList())
        return selectedQuery
    }

    fun clearRecent() {
        viewModelScope.launch { history.clear() }
    }

    fun removeRecent(query: String) {
        viewModelScope.launch { history.remove(query) }
    }

    fun setSection(section: SearchSection) {
        _ui.value = _ui.value.copy(section = section)
    }

    override fun onCleared() {
        job?.cancel()
        completionJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val MAX_TEXT_SUGGESTIONS = 8
    }

    class Factory(
        private val useCase: SearchTracksUseCase,
        private val history: SearchHistoryRepository,
        private val playback: PlaybackController?,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(useCase, history, playback) as T
    }
}

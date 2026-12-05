package com.howdy.echowave.ui.search

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.data.local.SearchHistoryRepository
import com.howdy.echowave.domain.model.SearchItem
import com.howdy.echowave.domain.model.SearchResults
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.repository.MusicRepository
import com.howdy.echowave.domain.source.StreamInfo
import com.howdy.echowave.domain.usecase.SearchTracksUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule val tmp = TemporaryFolder()
    private val pending = linkedMapOf<String, CompletableDeferred<AppResult<SearchResults>>>()
    private lateinit var repository: FakeMusicRepository

    @Before fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
        repository = FakeMusicRepository { query ->
            pending.getOrPut(query) { CompletableDeferred() }
        }
    }

    @After fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = SearchViewModel(
        SearchTracksUseCase(repository),
        SearchHistoryRepository(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            ) { java.io.File(tmp.root, "search.preferences_pb") },
        ),
        playback = null,
    )

    @Test fun `autocomplete waits for debounce and only queries latest text`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = createViewModel()
        vm.onQuery("teri")
        advanceTimeBy(119)
        runCurrent()
        assertEquals(emptyList<String>(), repository.searchQueries)

        vm.onQuery("teri meri")
        advanceTimeBy(350)
        runCurrent()
        assertEquals(listOf("teri meri"), repository.searchQueries)

        pending.getValue("teri meri").complete(AppResult.Ok(results(
            SearchItem.Song(Track("latest", "Teri Meri Kahani", "Arijit Singh")),
        )))
        runCurrent()
        assertEquals(
            listOf(SearchSuggestion.SuggestionKind.SONG, SearchSuggestion.SuggestionKind.QUERY),
            vm.ui.value.suggestions.map { it.kind },
        )
    }

    @Test fun `late obsolete response cannot replace current suggestions`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = createViewModel()
        vm.onQuery("teri")
        advanceTimeBy(350)
        runCurrent()
        vm.onQuery("teri meri")
        advanceTimeBy(350)
        runCurrent()

        pending.getValue("teri meri").complete(AppResult.Ok(results(
            SearchItem.Song(Track("new", "Teri Meri Kahani", "Arijit Singh")),
        )))
        runCurrent()
        pending.getValue("teri").complete(AppResult.Ok(results(
            SearchItem.Song(Track("old", "Teri Ore", "Shreya Ghoshal")),
        )))
        runCurrent()
        assertEquals("Teri Meri Kahani", vm.ui.value.suggestions.first().title)
    }

    @Test fun `typed query suggestions exclude recent history`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = createViewModel()
        vm.onQuery("teri")
        advanceTimeBy(350)
        runCurrent()
        pending.getValue("teri").complete(AppResult.Ok(results(
            SearchItem.Song(Track("new", "Teri Meri Kahani", "Arijit Singh")),
        )))
        runCurrent()
        assertEquals(false, vm.ui.value.suggestions.any {
            it.kind == SearchSuggestion.SuggestionKind.RECENT
        })
    }

    private fun results(vararg items: SearchItem) = SearchResults(items = items.toList())

    private class FakeMusicRepository(
        private val suggestion: suspend (String) -> CompletableDeferred<AppResult<SearchResults>>,
    ) : MusicRepository {
        val searchQueries = mutableListOf<String>()
        override suspend fun search(query: String): AppResult<SearchResults> {
            searchQueries += query
            return AppResult.Ok(SearchResults.empty())
        }
        override suspend fun suggest(query: String): AppResult<SearchResults> {
            searchQueries += query
            return withContext(NonCancellable) { suggestion(query).await() }
        }
        override suspend fun completeQuery(query: String): AppResult<List<String>> =
            AppResult.Ok(listOf("$query by Arijit Singh"))
        override suspend fun resolveStream(trackId: String): AppResult<StreamInfo> = AppResult.Err("not used")
    }
}

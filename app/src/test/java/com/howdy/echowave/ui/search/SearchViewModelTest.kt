package com.howdy.echowave.ui.search

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.data.local.SearchHistoryRepository
import com.howdy.echowave.domain.model.SearchResults
import com.howdy.echowave.domain.repository.MusicRepository
import com.howdy.echowave.domain.source.StreamInfo
import com.howdy.echowave.domain.usecase.SearchTracksUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @get:Rule val tmp = TemporaryFolder()
    private val pending = linkedMapOf<String, CompletableDeferred<AppResult<List<String>>>>()
    private val dataStoreScopes = mutableListOf<CoroutineScope>()
    private lateinit var viewModelStore: ViewModelStore
    private lateinit var repository: FakeMusicRepository

    @Before fun setMainDispatcher() {
        viewModelStore = ViewModelStore()
        repository = FakeMusicRepository { query ->
            pending.getOrPut(query) { CompletableDeferred() }
        }
    }

    @After fun resetMainDispatcher() {
        viewModelStore.clear()
        dataStoreScopes.forEach(CoroutineScope::cancel)
        dataStoreScopes.clear()
        Dispatchers.resetMain()
    }

    private fun createViewModel(): SearchViewModel {
        val dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreScopes += dataStoreScope
        return SearchViewModel(
            SearchTracksUseCase(repository),
            SearchHistoryRepository(
                PreferenceDataStoreFactory.create(
                    scope = dataStoreScope,
                ) { java.io.File(tmp.root, "search.preferences_pb") },
            ),
            playback = null,
        ).also { viewModelStore.put("search", it) }
    }

    @Test fun `autocomplete waits for debounce and only queries latest text`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = createViewModel()
        vm.onQuery("teri")
        advanceTimeBy(119)
        runCurrent()
        assertEquals(emptyList<String>(), repository.completionQueries)

        vm.onQuery("teri meri")
        advanceTimeBy(350)
        runCurrent()
        assertEquals(listOf("teri meri"), repository.completionQueries)

        pending.getValue("teri meri").complete(AppResult.Ok(listOf("teri meri kahani")))
        runCurrent()
        assertEquals(
            listOf(SearchSuggestion.SuggestionKind.QUERY),
            vm.ui.value.suggestions.map { it.kind },
        )
        assertEquals("teri meri kahani", vm.ui.value.suggestions.first().title)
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

        pending.getValue("teri meri").complete(AppResult.Ok(listOf("teri meri kahani")))
        runCurrent()
        pending.getValue("teri").complete(AppResult.Ok(listOf("teri ore")))
        runCurrent()
        assertEquals("teri meri kahani", vm.ui.value.suggestions.first().title)
    }

    @Test fun `typed query suggestions are text completions only`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = createViewModel()
        vm.onQuery("teri")
        advanceTimeBy(350)
        runCurrent()
        pending.getValue("teri").complete(AppResult.Ok(listOf("teri meri kahani")))
        runCurrent()
        assertTrue(vm.ui.value.suggestions.isNotEmpty())
        assertTrue(vm.ui.value.suggestions.all {
            it.kind == SearchSuggestion.SuggestionKind.QUERY && it.track == null
        })
    }

    @Test fun `cleared query shows no suggestions and keeps recents available`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = createViewModel()
        vm.onQuery("teri")
        advanceTimeBy(350)
        runCurrent()
        pending.getValue("teri").complete(AppResult.Ok(listOf("teri meri kahani")))
        runCurrent()

        vm.onQuery("")
        runCurrent()
        assertTrue(vm.ui.value.suggestions.isEmpty())
        assertFalse(vm.ui.value.suggestionsLoading)
    }

    private class FakeMusicRepository(
        private val completion: suspend (String) -> CompletableDeferred<AppResult<List<String>>>,
    ) : MusicRepository {
        val completionQueries = mutableListOf<String>()
        override suspend fun search(query: String): AppResult<SearchResults> =
            AppResult.Ok(SearchResults.empty())
        override suspend fun completeQuery(query: String): AppResult<List<String>> {
            completionQueries += query
            return withContext(NonCancellable) { completion(query).await() }
        }
        override suspend fun resolveStream(trackId: String): AppResult<StreamInfo> = AppResult.Err("not used")
    }
}

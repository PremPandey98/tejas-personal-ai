package com.prem.tejas.ui.screens.knowledgesearch

import com.prem.tejas.domain.model.KnowledgeSearchFilter
import com.prem.tejas.domain.model.KnowledgeSearchOverview
import com.prem.tejas.domain.model.KnowledgeSearchResponse
import com.prem.tejas.domain.model.KnowledgeSearchResult
import com.prem.tejas.domain.model.KnowledgeSearchSource
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.repository.KnowledgeSearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KnowledgeSearchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `debounced search updates results and clear resets state`() = runTest(testDispatcher) {
        val repo = FakeKnowledgeSearchRepository()
        val viewModel = KnowledgeSearchViewModel(repo)
        val collectJob = launch { viewModel.uiState.collect() }

        assertEquals("", viewModel.uiState.value.query)
        assertFalse(viewModel.uiState.value.hasSearched)

        viewModel.onQueryChanged("kotlin")
        advanceTimeBy(150)
        assertEquals(0, repo.searchCalls.size)

        advanceTimeBy(200)
        advanceUntilIdle()
        assertEquals(listOf("kotlin"), repo.searchCalls)
        assertTrue(viewModel.uiState.value.hasSearched)
        assertEquals(1, viewModel.uiState.value.totalCount)

        viewModel.onClearQuery()
        advanceUntilIdle()
        assertEquals("", viewModel.uiState.value.query)
        assertFalse(viewModel.uiState.value.hasSearched)
        assertTrue(viewModel.uiState.value.results.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun `rapid typing cancels obsolete query and keeps latest result`() = runTest(testDispatcher) {
        val repo = FakeKnowledgeSearchRepository(artificialDelayMs = 100L)
        val viewModel = KnowledgeSearchViewModel(repo)
        val collectJob = launch { viewModel.uiState.collect() }

        viewModel.onQueryChanged("first")
        advanceTimeBy(100)
        viewModel.onQueryChanged("second")
        advanceTimeBy(KnowledgeSearchViewModel.SEARCH_DEBOUNCE_MS + 150L)
        advanceUntilIdle()

        assertEquals(listOf("second"), repo.searchCalls)
        assertEquals("second", viewModel.uiState.value.query)

        collectJob.cancel()
    }

    @Test
    fun `repository error surfaces message and dismissError clears it`() = runTest(testDispatcher) {
        val repo = FakeKnowledgeSearchRepository(shouldThrow = true)
        val viewModel = KnowledgeSearchViewModel(repo)
        val collectJob = launch { viewModel.uiState.collect() }

        viewModel.onQueryChanged("broken")
        advanceTimeBy(KnowledgeSearchViewModel.SEARCH_DEBOUNCE_MS + 50L)
        advanceUntilIdle()

        assertEquals("Search index unavailable", viewModel.uiState.value.errorMessage)
        viewModel.dismissError()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)

        collectJob.cancel()
    }

    private class FakeKnowledgeSearchRepository(
        private val artificialDelayMs: Long = 0L,
        private val shouldThrow: Boolean = false
    ) : KnowledgeSearchRepository {
        val searchCalls = mutableListOf<String>()

        override suspend fun search(
            query: String,
            sourceFilter: KnowledgeSearchFilter
        ): KnowledgeSearchResponse {
            searchCalls.add(query)
            if (artificialDelayMs > 0L) delay(artificialDelayMs)
            if (shouldThrow) error("Search index unavailable")
            val result = KnowledgeSearchResult.NoteResult(
                noteId = 1L,
                title = "Note matching $query",
                category = NoteCategory.STUDY,
                tags = listOf("offline"),
                isPinned = false,
                snippet = "Matched $query",
                updatedAtMillis = 1000L,
                relevanceScore = 120
            )
            return KnowledgeSearchResponse(
                query = query,
                results = listOf(result),
                totalCount = 1,
                countBySource = mapOf(KnowledgeSearchSource.NOTE to 1)
            )
        }

        override fun observeOverview(): Flow<KnowledgeSearchOverview> =
            MutableStateFlow(KnowledgeSearchOverview(activeNoteCount = 1))
    }
}


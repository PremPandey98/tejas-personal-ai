package com.prem.tejas.ui.screens.knowledgesearch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.KnowledgeSearchFilter
import com.prem.tejas.domain.model.KnowledgeSearchOverview
import com.prem.tejas.domain.repository.KnowledgeSearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class KnowledgeSearchViewModel @Inject constructor(
    private val searchRepository: KnowledgeSearchRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow(KnowledgeSearchFilter.ALL)
    private val searchResultsState = MutableStateFlow(KnowledgeSearchUiState())
    private var searchJob: Job? = null

    private val overviewFlow = searchRepository.observeOverview()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = KnowledgeSearchOverview()
        )

    val uiState: StateFlow<KnowledgeSearchUiState> = combine(
        queryFlow,
        filterFlow,
        searchResultsState,
        overviewFlow
    ) { query, filter, resultState, overview ->
        resultState.copy(
            query = query,
            selectedFilter = filter,
            overview = overview
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = KnowledgeSearchUiState()
    )

    fun onQueryChanged(newQuery: String) {
        queryFlow.value = newQuery
        scheduleSearch(debounce = true)
    }

    fun onClearQuery() {
        queryFlow.value = ""
        searchJob?.cancel()
        searchResultsState.update {
            it.copy(
                isSearching = false,
                hasSearched = false,
                results = emptyList(),
                totalCount = 0,
                countBySource = emptyMap(),
                errorMessage = null
            )
        }
    }

    fun onFilterSelected(filter: KnowledgeSearchFilter) {
        if (filterFlow.value == filter) return
        filterFlow.value = filter
        if (queryFlow.value.isNotBlank()) {
            scheduleSearch(debounce = false)
        }
    }

    fun retrySearch() {
        if (queryFlow.value.isNotBlank()) {
            scheduleSearch(debounce = false)
        }
    }

    fun dismissError() {
        searchResultsState.update { it.copy(errorMessage = null) }
    }

    @OptIn(FlowPreview::class)
    private fun scheduleSearch(debounce: Boolean) {
        searchJob?.cancel()
        val rawQuery = queryFlow.value
        val activeFilter = filterFlow.value

        if (rawQuery.isBlank()) {
            searchResultsState.update {
                it.copy(
                    isSearching = false,
                    hasSearched = false,
                    results = emptyList(),
                    totalCount = 0,
                    countBySource = emptyMap(),
                    errorMessage = null
                )
            }
            return
        }

        searchJob = viewModelScope.launch {
            if (debounce) {
                delay(SEARCH_DEBOUNCE_MS)
            }
            searchResultsState.update {
                it.copy(isSearching = true, errorMessage = null)
            }
            try {
                val response = searchRepository.search(
                    query = rawQuery,
                    sourceFilter = activeFilter
                )
                searchResultsState.update {
                    it.copy(
                        isSearching = false,
                        hasSearched = true,
                        results = response.results,
                        totalCount = response.totalCount,
                        countBySource = response.countBySource,
                        errorMessage = null
                    )
                }
            } catch (t: Throwable) {
                searchResultsState.update {
                    it.copy(
                        isSearching = false,
                        hasSearched = true,
                        errorMessage = t.message ?: "Unable to search knowledge base."
                    )
                }
            }
        }
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}


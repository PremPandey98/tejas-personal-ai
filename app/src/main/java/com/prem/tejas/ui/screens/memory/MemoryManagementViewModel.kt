package com.prem.tejas.ui.screens.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.memory.MemoryConfirmationCoordinator
import com.prem.tejas.domain.memory.MemoryPersistenceResult
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import com.prem.tejas.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Authoritative ViewModel for the Memory Management screen.
 *
 * Uses the single repository-backed source of truth ([PersonalMemoryRepository],
 * [ProfileRepository], and [MemoryConfirmationCoordinator]) shared with the Assistant.
 * Holds zero direct Room DAO references.
 */
@HiltViewModel
class MemoryManagementViewModel internal constructor(
    private val personalMemoryRepository: PersonalMemoryRepository,
    private val profileRepository: ProfileRepository,
    private val memoryConfirmationCoordinator: MemoryConfirmationCoordinator,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    @Inject
    constructor(
        personalMemoryRepository: PersonalMemoryRepository,
        profileRepository: ProfileRepository,
        memoryConfirmationCoordinator: MemoryConfirmationCoordinator
    ) : this(
        personalMemoryRepository = personalMemoryRepository,
        profileRepository = profileRepository,
        memoryConfirmationCoordinator = memoryConfirmationCoordinator,
        clockMillis = { System.currentTimeMillis() }
    )

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<MemoryCategory?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val isBusy = MutableStateFlow(false)

    private val _events = MutableSharedFlow<MemoryManagementEvent>()
    val events: SharedFlow<MemoryManagementEvent> = _events.asSharedFlow()

    private val sessionNowMillis = clockMillis()

    private val approvedFlow = personalMemoryRepository.observeApprovedActiveMemories(sessionNowMillis)
        .catch {
            errorMessage.value = "Could not load saved memories."
            emit(emptyList())
        }

    private val pendingFlow = personalMemoryRepository.observePendingMemories(sessionNowMillis)
        .catch {
            errorMessage.value = "Could not load pending suggestions."
            emit(emptyList())
        }

    private val profileFlow = profileRepository.observeProfile()
        .catch { emit(null) }

    private val filterSlice = combine(
        searchQuery,
        selectedCategory,
        errorMessage,
        isBusy
    ) { q, cat, err, busy ->
        FilterSlice(q, cat, err, busy)
    }

    val uiState: StateFlow<MemoryManagementUiState> = combine(
        profileFlow,
        approvedFlow,
        pendingFlow,
        filterSlice
    ) { profile, approved, pending, filters ->
        MemoryManagementUiState(
            isLoading = false,
            isMemoryEnabled = profile?.memoryState?.isMemoryEnabled ?: true,
            isAutoExtractEnabled = profile?.memoryState?.isAutoExtractEnabled ?: false,
            approvedMemories = approved,
            pendingSuggestions = pending,
            searchQuery = filters.query,
            selectedCategory = filters.category,
            errorMessage = filters.error,
            isBusy = filters.busy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = MemoryManagementUiState(isLoading = true)
    )

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectCategory(category: MemoryCategory?) {
        selectedCategory.value = category
    }

    fun clearError() {
        errorMessage.value = null
    }

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            isBusy.value = true
            try {
                profileRepository.setMemoryEnabled(enabled)
                    .onSuccess {
                        val msg = if (enabled) {
                            "Personal memory enabled."
                        } else {
                            "Memory paused. Saved items remain stored but won't be used."
                        }
                        _events.emit(MemoryManagementEvent.ShowMessage(msg))
                    }
                    .onFailure {
                        errorMessage.value = "Could not update memory setting."
                    }
            } finally {
                isBusy.value = false
            }
        }
    }

    fun setAutoExtractEnabled(enabled: Boolean) {
        viewModelScope.launch {
            isBusy.value = true
            try {
                profileRepository.setMemoryAutoExtractEnabled(enabled)
                    .onSuccess {
                        val msg = if (enabled) {
                            "Automatic suggestions enabled. New items still require your approval."
                        } else {
                            "Automatic suggestions paused. Approved memories remain active."
                        }
                        _events.emit(MemoryManagementEvent.ShowMessage(msg))
                    }
                    .onFailure {
                        errorMessage.value = "Could not update automatic suggestions setting."
                    }
            } finally {
                isBusy.value = false
            }
        }
    }

    fun addManualMemory(
        category: MemoryCategory,
        title: String,
        content: String,
        tagsRaw: String = ""
    ) {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            try {
                val tags = parseTags(tagsRaw)
                val result = personalMemoryRepository.saveManualMemory(
                    category = category,
                    title = title,
                    content = content,
                    tags = tags,
                    expiresAtMillis = null,
                    nowMillis = clockMillis()
                )
                handlePersistenceResult(result, successMessage = "Memory saved.")
            } finally {
                isBusy.value = false
            }
        }
    }

    fun editMemory(
        memoryId: Long,
        category: MemoryCategory,
        title: String,
        content: String,
        tagsRaw: String = "",
        expiresAtMillis: Long? = resolveExistingExpiration(memoryId)
    ) {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            try {
                val tags = parseTags(tagsRaw)
                val result = personalMemoryRepository.updateMemory(
                    memoryId = memoryId,
                    category = category,
                    title = title,
                    content = content,
                    tags = tags,
                    expiresAtMillis = expiresAtMillis,
                    nowMillis = clockMillis()
                )
                handlePersistenceResult(result, successMessage = "Memory updated.")
            } finally {
                isBusy.value = false
            }
        }
    }

    private fun resolveExistingExpiration(memoryId: Long): Long? {
        val state = uiState.value
        return (state.approvedMemories.firstOrNull { it.id == memoryId }
            ?: state.pendingSuggestions.firstOrNull { it.id == memoryId })
            ?.expiresAtMillis
    }

    fun approvePendingSuggestion(memoryId: Long, allowReplaceOnConflict: Boolean = false) {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            try {
                val result = personalMemoryRepository.approvePendingMemory(
                    memoryId = memoryId,
                    nowMillis = clockMillis(),
                    allowReplaceOnConflict = allowReplaceOnConflict
                )
                handlePersistenceResult(result, successMessage = "Suggestion approved.")
            } finally {
                isBusy.value = false
            }
        }
    }

    fun rejectPendingSuggestion(memoryId: Long) {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            try {
                val result = personalMemoryRepository.rejectPendingMemory(
                    memoryId = memoryId,
                    nowMillis = clockMillis()
                )
                handlePersistenceResult(result, successMessage = "Suggestion rejected.")
            } finally {
                isBusy.value = false
            }
        }
    }

    fun deleteMemory(memoryId: Long) {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            try {
                personalMemoryRepository.deleteMemory(memoryId)
                _events.emit(MemoryManagementEvent.ShowMessage("Memory deleted."))
            } catch (_: Throwable) {
                errorMessage.value = "Could not delete memory."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            try {
                memoryConfirmationCoordinator.cancelPending(reasonCode = "MEMORIES_CLEARED")
                personalMemoryRepository.clearAllMemories()
                _events.emit(MemoryManagementEvent.ShowMessage("All saved memories cleared."))
            } catch (_: Throwable) {
                errorMessage.value = "Could not clear memories."
            } finally {
                isBusy.value = false
            }
        }
    }

    private suspend fun handlePersistenceResult(
        result: MemoryPersistenceResult,
        successMessage: String
    ) {
        when (result) {
            is MemoryPersistenceResult.Saved,
            is MemoryPersistenceResult.Replaced -> {
                _events.emit(MemoryManagementEvent.ShowMessage(successMessage))
            }
            is MemoryPersistenceResult.Invalid -> {
                errorMessage.value = result.message
            }
            is MemoryPersistenceResult.BlockedSensitive -> {
                errorMessage.value = result.message
            }
            is MemoryPersistenceResult.ReviewRequired -> {
                errorMessage.value = result.message
            }
            is MemoryPersistenceResult.Duplicate -> {
                errorMessage.value = result.message
            }
            is MemoryPersistenceResult.Disabled -> {
                errorMessage.value = result.message
            }
            is MemoryPersistenceResult.NotFound -> {
                errorMessage.value = "Memory item no longer exists."
            }
        }
    }

    private fun parseTags(raw: String): List<String> =
        raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    private data class FilterSlice(
        val query: String,
        val category: MemoryCategory?,
        val error: String?,
        val busy: Boolean
    )

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}


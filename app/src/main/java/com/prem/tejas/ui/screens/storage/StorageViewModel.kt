package com.prem.tejas.ui.screens.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.repository.StorageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StorageViewModel @Inject constructor(
    private val storageRepository: StorageRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StorageUiState(isLoading = true))
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    init {
        refresh(initialLoad = true)
    }

    fun refresh(initialLoad: Boolean = false) {
        if (_uiState.value.isRefreshing) return
        _uiState.update { current ->
            current.copy(
                isLoading = initialLoad && current.snapshot == null,
                isRefreshing = !initialLoad
            )
        }
        viewModelScope.launch {
            runCatching {
                storageRepository.getStorageSnapshot()
            }.onSuccess { snapshot ->
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        snapshot = snapshot,
                        errorMessage = null
                    )
                }
            }.onFailure { throwable ->
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = throwable.message ?: "Unable to read storage information."
                    )
                }
            }
        }
    }

    fun toggleAdvancedMetrics() {
        _uiState.update { current ->
            current.copy(isAdvancedExpanded = !current.isAdvancedExpanded)
        }
    }

    fun dismissError() {
        _uiState.update { current ->
            current.copy(errorMessage = null)
        }
    }
}


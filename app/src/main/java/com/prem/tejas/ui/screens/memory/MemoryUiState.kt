package com.prem.tejas.ui.screens.memory

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.MemorySnapshot

@Immutable
data class MemoryUiState(
    val isLoading: Boolean = true,
    val snapshot: MemorySnapshot? = null,
    val isAdvancedExpanded: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)


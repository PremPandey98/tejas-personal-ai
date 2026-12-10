package com.prem.tejas.ui.screens.storage

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.StorageSnapshot

@Immutable
data class StorageUiState(
    val isLoading: Boolean = true,
    val snapshot: StorageSnapshot? = null,
    val isAdvancedExpanded: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)


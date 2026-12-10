package com.prem.tejas.ui.screens.network

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.NetworkSnapshot

@Immutable
data class NetworkUiState(
    val isLoading: Boolean = true,
    val snapshot: NetworkSnapshot? = null,
    val isAdvancedExpanded: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)


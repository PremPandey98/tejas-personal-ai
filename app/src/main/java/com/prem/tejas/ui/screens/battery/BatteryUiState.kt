package com.prem.tejas.ui.screens.battery

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.BatterySnapshot

@Immutable
data class BatteryUiState(
    val isLoading: Boolean = true,
    val snapshot: BatterySnapshot? = null,
    val isAdvancedExpanded: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)


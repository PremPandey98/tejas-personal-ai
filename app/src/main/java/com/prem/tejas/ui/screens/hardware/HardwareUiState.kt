package com.prem.tejas.ui.screens.hardware

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.HardwareSnapshot

@Immutable
data class HardwareUiState(
    val isLoading: Boolean = true,
    val snapshot: HardwareSnapshot? = null,
    val isSensorsExpanded: Boolean = false,
    val isAdvancedExpanded: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)


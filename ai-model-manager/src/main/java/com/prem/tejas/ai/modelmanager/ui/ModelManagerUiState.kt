package com.prem.tejas.ai.modelmanager.ui

import androidx.compose.runtime.Immutable
import com.prem.tejas.ai.modelmanager.domain.model.ActivationState
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.model.ModelInfo
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelStorageSummary

@Immutable
data class ModelManagerUiState(
    val models: List<ModelInfo> = emptyList(),
    val activeSnapshot: ActiveModelSnapshot = ActiveModelSnapshot(),
    val importState: ModelInstallationState = ModelInstallationState.Idle,
    val preferences: ModelManagerPreferences = ModelManagerPreferences(),
    val storageSummary: ModelStorageSummary = ModelStorageSummary(),
    val selectedDetailsModelId: String? = null,
    val pendingDeleteModelId: String? = null,
    val showDefaultSelectionSheet: Boolean = false
) {
    val installedModels: List<ModelInfo>
        get() = models.filter { it.installedRecord != null }

    val availableCatalogModels: List<ModelInfo>
        get() = models.filter { it.installedRecord == null }

    val selectedDetailsModel: ModelInfo?
        get() = selectedDetailsModelId?.let { id -> models.firstOrNull { it.id == id } }

    val pendingDeleteModel: ModelInfo?
        get() = pendingDeleteModelId?.let { id -> models.firstOrNull { it.id == id } }

    val isSwitching: Boolean
        get() = activeSnapshot.activationState is ActivationState.Switching
}

sealed interface ModelManagerUiEvent {
    data class ShowMessage(val message: String) : ModelManagerUiEvent
}


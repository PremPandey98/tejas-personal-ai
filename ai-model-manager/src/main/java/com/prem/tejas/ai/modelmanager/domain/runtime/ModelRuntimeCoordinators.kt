package com.prem.tejas.ai.modelmanager.domain.runtime

import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.ActivationState
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import kotlinx.coroutines.flow.StateFlow

interface ActiveModelProvider {
    val activeModelSnapshot: StateFlow<ActiveModelSnapshot>
}

interface RuntimeLifecycleCoordinator {
    val isForegroundSafeForModelLoad: StateFlow<Boolean>
    fun onForegroundStateChanged(isForeground: Boolean)
}

interface ModelActivationCoordinator {
    val activationState: StateFlow<ActivationState>
    suspend fun activateModel(
        modelId: String,
        contextLengthOverride: Int? = null,
        threadCountOverride: Int? = null
    ): ActivationResult

    suspend fun unloadActiveModel(): Boolean
    fun getResidentModelCount(): Int
}


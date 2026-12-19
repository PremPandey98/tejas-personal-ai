package com.prem.tejas.ai.modelmanager.data.runtime

import com.prem.tejas.ai.modelmanager.domain.runtime.RuntimeLifecycleCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks whether the app lifecycle state is safe for initiating heavyweight native model loads/switches.
 * Defaults to true when running headless/ViewModel-driven until explicit lifecycle observers attach.
 */
@Singleton
class ProcessRuntimeLifecycleCoordinator @Inject constructor() : RuntimeLifecycleCoordinator {

    private val _isForegroundSafeForModelLoad = MutableStateFlow(true)
    override val isForegroundSafeForModelLoad: StateFlow<Boolean> =
        _isForegroundSafeForModelLoad.asStateFlow()

    override fun onForegroundStateChanged(isForeground: Boolean) {
        _isForegroundSafeForModelLoad.value = isForeground
    }
}


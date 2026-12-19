package com.prem.tejas.ai.modelmanager.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.model.DeleteModelOutcome
import com.prem.tejas.ai.modelmanager.domain.model.DownloadActionResult
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelStorageSummary
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationOutcome
import com.prem.tejas.ai.modelmanager.domain.runtime.RuntimeLifecycleCoordinator
import com.prem.tejas.ai.modelmanager.domain.usecase.ModelManagerUseCases
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ModelManagerViewModel @Inject constructor(
    private val useCases: ModelManagerUseCases,
    private val lifecycleCoordinator: RuntimeLifecycleCoordinator
) : ViewModel() {

    private val selectedDetailsId = MutableStateFlow<String?>(null)
    private val pendingDeleteId = MutableStateFlow<String?>(null)
    private val showDefaultSheet = MutableStateFlow(false)

    private val _events = MutableSharedFlow<ModelManagerUiEvent>()
    val events: SharedFlow<ModelManagerUiEvent> = _events.asSharedFlow()

    val uiState: StateFlow<ModelManagerUiState> = combine(
        useCases.observeModels(),
        useCases.observeActiveModel(),
        useCases.observeImportState(),
        useCases.observePreferences(),
        useCases.observeStorageSummary(),
        selectedDetailsId,
        pendingDeleteId,
        showDefaultSheet
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        ModelManagerUiState(
            models = values[0] as List<com.prem.tejas.ai.modelmanager.domain.model.ModelInfo>,
            activeSnapshot = values[1] as ActiveModelSnapshot,
            importState = values[2] as ModelInstallationState,
            preferences = values[3] as ModelManagerPreferences,
            storageSummary = values[4] as ModelStorageSummary,
            selectedDetailsModelId = values[5] as String?,
            pendingDeleteModelId = values[6] as String?,
            showDefaultSelectionSheet = values[7] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ModelManagerUiState()
    )

    init {
        viewModelScope.launch {
            useCases.refresh()
        }
    }

    fun onForegroundChanged(isForeground: Boolean) {
        lifecycleCoordinator.onForegroundStateChanged(isForeground)
    }

    fun refresh() {
        viewModelScope.launch {
            useCases.refresh()
        }
    }

    fun startDownload(modelId: String) {
        viewModelScope.launch {
            when (val res = useCases.startDownload(modelId)) {
                DownloadActionResult.Started -> emitNotice("Download started")
                DownloadActionResult.AlreadyInProgress -> emitNotice("Download is already running")
                DownloadActionResult.AlreadyInstalled -> emitNotice("Model is already installed")
                is DownloadActionResult.BlockedWifiOnly -> emitNotice(res.message)
                is DownloadActionResult.BlockedInsufficientStorage -> emitNotice(
                    "Need ${formatBytesHuman(res.requiredBytes)} free " +
                        "(only ${formatBytesHuman(res.availableBytes)} available)"
                )
                is DownloadActionResult.Rejected -> emitNotice(res.reason)
            }
        }
    }

    fun pauseDownload(modelId: String) {
        viewModelScope.launch { useCases.pauseDownload(modelId) }
    }

    fun resumeDownload(modelId: String) {
        viewModelScope.launch {
            when (val res = useCases.resumeDownload(modelId)) {
                DownloadActionResult.Started -> emitNotice("Resuming download")
                is DownloadActionResult.BlockedWifiOnly -> emitNotice(res.message)
                is DownloadActionResult.BlockedInsufficientStorage -> emitNotice(
                    "Insufficient storage (${formatBytesHuman(res.availableBytes)} free)"
                )
                is DownloadActionResult.Rejected -> emitNotice(res.reason)
                else -> Unit
            }
        }
    }

    fun cancelDownload(modelId: String) {
        viewModelScope.launch {
            useCases.cancelDownload(modelId)
            emitNotice("Download cancelled and temporary file removed")
        }
    }

    fun retryDownload(modelId: String) = resumeDownload(modelId)

    fun importGgufUri(uriString: String) {
        viewModelScope.launch {
            when (val outcome = useCases.importGguf(uriString)) {
                is ModelInstallationState.Success ->
                    emitNotice("Imported ${outcome.model.displayName} (SHA-256 verified)")
                is ModelInstallationState.DuplicateDetected ->
                    emitNotice("Already installed as ${outcome.existingModel.displayName}")
                is ModelInstallationState.Failed ->
                    emitNotice("${outcome.title}: ${outcome.message}")
                else -> Unit
            }
        }
    }

    fun dismissImportStatus() {
        useCases.resetImportState()
    }

    fun activateModel(modelId: String) {
        viewModelScope.launch {
            when (val result = useCases.activateModel(modelId)) {
                is ActivationResult.Activated ->
                    emitNotice("${result.model.displayName} loaded into local runtime")
                is ActivationResult.Failed ->
                    emitNotice("${result.error.title}: ${result.error.message}")
            }
        }
    }

    fun unloadActiveModel() {
        viewModelScope.launch {
            if (useCases.unloadActiveModel()) {
                emitNotice("Active model unloaded and native RAM released")
            } else {
                emitNotice("Unable to unload active model")
            }
        }
    }

    fun verifyModel(modelId: String) {
        viewModelScope.launch {
            when (val res = useCases.verifyModel(modelId)) {
                is ModelVerificationOutcome.Verified ->
                    emitNotice("Verified ${res.record.displayName}: ${res.record.verificationStatus.label}")
                is ModelVerificationOutcome.Failed ->
                    emitNotice("Verification failed: ${res.reason}")
                ModelVerificationOutcome.NotFound ->
                    emitNotice("Model record not found")
            }
        }
    }

    fun requestDeleteConfirmation(modelId: String) {
        pendingDeleteId.value = modelId
    }

    fun dismissDeleteConfirmation() {
        pendingDeleteId.value = null
    }

    fun confirmDeleteModel() {
        val modelId = pendingDeleteId.value ?: return
        pendingDeleteId.value = null
        viewModelScope.launch {
            when (val outcome = useCases.deleteModel(modelId)) {
                is DeleteModelOutcome.Deleted -> {
                    emitNotice("Deleted model and reclaimed ${formatBytesHuman(outcome.reclaimedBytes)}")
                }
                is DeleteModelOutcome.BlockedActiveModel -> emitNotice(outcome.reason)
                DeleteModelOutcome.NotFound -> emitNotice("Model not found")
                is DeleteModelOutcome.Failed -> emitNotice(outcome.reason)
            }
        }
    }

    fun cleanupPartialDownloads() {
        viewModelScope.launch {
            val count = useCases.cleanupPartialDownloads()
            emitNotice(
                if (count > 0) "Removed $count incomplete download file(s)"
                else "No incomplete download files to clean"
            )
        }
    }

    fun setDefaultModel(modelId: String?) {
        showDefaultSheet.value = false
        viewModelScope.launch {
            useCases.setDefaultModel(modelId)
            emitNotice("Default model preference updated")
        }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        viewModelScope.launch {
            useCases.setWifiOnlyDownloads(enabled)
        }
    }

    fun openDetails(modelId: String) {
        selectedDetailsId.value = modelId
    }

    fun closeDetails() {
        selectedDetailsId.value = null
    }

    fun openDefaultSelectionSheet() {
        showDefaultSheet.value = true
    }

    fun closeDefaultSelectionSheet() {
        showDefaultSheet.value = false
    }

    private suspend fun emitNotice(message: String) {
        _events.emit(ModelManagerUiEvent.ShowMessage(message))
    }
}


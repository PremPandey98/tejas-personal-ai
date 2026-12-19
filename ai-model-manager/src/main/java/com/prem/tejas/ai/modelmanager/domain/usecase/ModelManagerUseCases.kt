package com.prem.tejas.ai.modelmanager.domain.usecase

import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.model.DeleteModelOutcome
import com.prem.tejas.ai.modelmanager.domain.model.DownloadActionResult
import com.prem.tejas.ai.modelmanager.domain.model.ModelInfo
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelStorageSummary
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationOutcome
import com.prem.tejas.ai.modelmanager.domain.repository.ModelManagerRepository
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

class ModelManagerUseCases @Inject constructor(
    private val repository: ModelManagerRepository,
    private val activeModelProvider: ActiveModelProvider
) {
    fun observeModels(): Flow<List<ModelInfo>> = repository.observeModels()
    fun observeActiveModel(): StateFlow<ActiveModelSnapshot> = activeModelProvider.activeModelSnapshot
    fun observeImportState(): StateFlow<ModelInstallationState> = repository.observeImportState()
    fun observePreferences(): Flow<ModelManagerPreferences> = repository.observePreferences()
    fun observeStorageSummary(): Flow<ModelStorageSummary> = repository.observeStorageSummary()

    suspend fun startDownload(modelId: String): DownloadActionResult = repository.startDownload(modelId)
    suspend fun pauseDownload(modelId: String) = repository.pauseDownload(modelId)
    suspend fun resumeDownload(modelId: String): DownloadActionResult = repository.resumeDownload(modelId)
    suspend fun cancelDownload(modelId: String) = repository.cancelDownload(modelId)
    suspend fun retryDownload(modelId: String): DownloadActionResult = repository.retryDownload(modelId)

    suspend fun importGguf(uriString: String): ModelInstallationState = repository.importGgufFromUri(uriString)
    fun resetImportState() = repository.resetImportState()

    suspend fun verifyModel(modelId: String): ModelVerificationOutcome = repository.verifyInstalledModel(modelId)
    suspend fun activateModel(modelId: String): ActivationResult = repository.activateModel(modelId)
    suspend fun unloadActiveModel(): Boolean = repository.unloadActiveModel()
    suspend fun deleteModel(modelId: String): DeleteModelOutcome = repository.deleteInstalledModel(modelId)
    suspend fun cleanupPartialDownloads(): Int = repository.cleanupIncompleteDownloads()

    suspend fun setDefaultModel(modelId: String?) = repository.setDefaultModel(modelId)
    suspend fun setWifiOnlyDownloads(enabled: Boolean) = repository.setWifiOnlyDownloads(enabled)
    suspend fun refresh() = repository.refreshStorageAndIntegrity()
}


package com.prem.tejas.ai.modelmanager.domain.repository

import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.DeleteModelOutcome
import com.prem.tejas.ai.modelmanager.domain.model.DownloadActionResult
import com.prem.tejas.ai.modelmanager.domain.model.ModelDownloadState
import com.prem.tejas.ai.modelmanager.domain.model.ModelInfo
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelMetadata
import com.prem.tejas.ai.modelmanager.domain.model.ModelStorageSummary
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ModelManagerRepository {
    fun observeCatalog(): Flow<List<ModelMetadata>>
    fun observeModels(): Flow<List<ModelInfo>>
    fun observeDownloads(): Flow<Map<String, ModelDownloadState>>
    fun observeImportState(): StateFlow<ModelInstallationState>
    fun observePreferences(): Flow<ModelManagerPreferences>
    fun observeStorageSummary(): Flow<ModelStorageSummary>

    suspend fun startDownload(modelId: String): DownloadActionResult
    suspend fun pauseDownload(modelId: String)
    suspend fun resumeDownload(modelId: String): DownloadActionResult
    suspend fun cancelDownload(modelId: String)
    suspend fun retryDownload(modelId: String): DownloadActionResult

    suspend fun importGgufFromUri(uriString: String): ModelInstallationState
    fun resetImportState()

    suspend fun verifyInstalledModel(modelId: String): ModelVerificationOutcome
    suspend fun activateModel(modelId: String): ActivationResult
    suspend fun unloadActiveModel(): Boolean
    suspend fun deleteInstalledModel(modelId: String): DeleteModelOutcome
    suspend fun cleanupIncompleteDownloads(): Int

    suspend fun setDefaultModel(modelId: String?)
    suspend fun setWifiOnlyDownloads(enabled: Boolean)
    suspend fun refreshStorageAndIntegrity()
}


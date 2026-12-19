package com.prem.tejas.ai.modelmanager.data.repository

import com.prem.tejas.ai.modelmanager.data.catalog.ModelCatalogDataSource
import com.prem.tejas.ai.modelmanager.data.download.ModelDownloadDataSource
import com.prem.tejas.ai.modelmanager.data.importer.ModelInstallationDataSource
import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.data.local.ModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.data.runtime.DefaultModelActivationCoordinator
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.di.ModelManagerIoDispatcher
import com.prem.tejas.ai.modelmanager.domain.model.ActivationError
import com.prem.tejas.ai.modelmanager.domain.model.ActivationResult
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.DeleteModelOutcome
import com.prem.tejas.ai.modelmanager.domain.model.DownloadActionResult
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibility
import com.prem.tejas.ai.modelmanager.domain.model.ModelDownloadState
import com.prem.tejas.ai.modelmanager.domain.model.ModelInfo
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelLicense
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelMetadata
import com.prem.tejas.ai.modelmanager.domain.model.ModelSource
import com.prem.tejas.ai.modelmanager.domain.model.ModelStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelStorageSummary
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationOutcome
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.modelmanager.domain.repository.ModelManagerRepository
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.ai.runtime.RuntimeState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelManagerRepositoryImpl @Inject constructor(
    private val catalogDataSource: ModelCatalogDataSource,
    private val localDataSource: ModelMetadataLocalDataSource,
    private val preferencesDataSource: ModelPreferencesDataSource,
    private val downloadDataSource: ModelDownloadDataSource,
    private val installationDataSource: ModelInstallationDataSource,
    private val storageDataSource: ModelStorageDataSource,
    private val ggufInspector: GgufMetadataInspector,
    private val activationCoordinator: DefaultModelActivationCoordinator,
    private val activeModelProvider: ActiveModelProvider,
    @param:ModelManagerIoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ModelManagerRepository {

    private val storageRefreshTick = MutableStateFlow(0L)

    init {
        downloadDataSource.restorePartialStatesFromDisk()
    }

    override fun observeCatalog(): Flow<List<ModelMetadata>> = catalogDataSource.observeCatalog()

    override fun observeDownloads(): Flow<Map<String, ModelDownloadState>> = downloadDataSource.downloads

    override fun observeImportState(): StateFlow<ModelInstallationState> = installationDataSource.importState

    override fun observePreferences(): Flow<ModelManagerPreferences> = preferencesDataSource.observePreferences()

    override fun observeModels(): Flow<List<ModelInfo>> = combine(
        catalogDataSource.observeCatalog(),
        localDataSource.observeInstalledModels(),
        downloadDataSource.downloads,
        preferencesDataSource.observePreferences(),
        activeModelProvider.activeModelSnapshot
    ) { catalog, installed, downloads, prefs, activeSnapshot ->
        val installedById = installed.associateBy { it.modelId }
        val models = mutableListOf<ModelInfo>()
        val seenIds = mutableSetOf<String>()

        catalog.forEach { catMeta ->
            seenIds.add(catMeta.id)
            val rec = installedById[catMeta.id]
            val dl = downloads[catMeta.id] ?: ModelDownloadState.Idle
            models += buildModelInfo(
                id = catMeta.id,
                metadata = catMeta,
                installed = rec,
                downloadState = dl,
                prefs = prefs,
                residentModelId = activeSnapshot.residentModel?.modelId,
                runtimeState = activeSnapshot.runtimeState
            )
        }

        installed.filter { it.modelId !in seenIds }.forEach { rec ->
            val synthesized = synthesizeMetadataFromInstalled(rec)
            models += buildModelInfo(
                id = rec.modelId,
                metadata = synthesized,
                installed = rec,
                downloadState = ModelDownloadState.Idle,
                prefs = prefs,
                residentModelId = activeSnapshot.residentModel?.modelId,
                runtimeState = activeSnapshot.runtimeState
            )
        }
        models
    }.flowOn(ioDispatcher)

    override fun observeStorageSummary(): Flow<ModelStorageSummary> = combine(
        localDataSource.observeInstalledModels(),
        downloadDataSource.downloads,
        storageRefreshTick
    ) { installed, _, _ ->
        computeStorageSummary(installed)
    }.flowOn(ioDispatcher)

    override suspend fun startDownload(modelId: String): DownloadActionResult =
        downloadDataSource.startOrResumeDownload(modelId)

    override suspend fun pauseDownload(modelId: String) {
        downloadDataSource.pauseDownload(modelId)
        bumpStorageRefresh()
    }

    override suspend fun resumeDownload(modelId: String): DownloadActionResult =
        downloadDataSource.startOrResumeDownload(modelId)

    override suspend fun cancelDownload(modelId: String) {
        downloadDataSource.cancelDownload(modelId)
        bumpStorageRefresh()
    }

    override suspend fun retryDownload(modelId: String): DownloadActionResult =
        downloadDataSource.startOrResumeDownload(modelId)

    override suspend fun importGgufFromUri(uriString: String): ModelInstallationState {
        val outcome = installationDataSource.importFromUri(uriString)
        bumpStorageRefresh()
        return outcome
    }

    override fun resetImportState() {
        installationDataSource.resetState()
    }

    override suspend fun verifyInstalledModel(modelId: String): ModelVerificationOutcome =
        withContext(ioDispatcher) {
            val record = localDataSource.getInstalledModelById(modelId)
                ?: return@withContext ModelVerificationOutcome.NotFound

            val file = runCatching { storageDataSource.resolveManagedFile(record.managedRelativePath) }
                .getOrNull()
            val now = System.currentTimeMillis()
            if (file == null || !file.exists()) {
                localDataSource.updateVerification(
                    modelId = modelId,
                    status = ModelVerificationStatus.MISSING_FILE,
                    provenance = record.checksumProvenance,
                    verifiedAtMillis = now
                )
                return@withContext ModelVerificationOutcome.Failed(
                    ModelVerificationStatus.MISSING_FILE,
                    "Model file missing from TEJAS private storage."
                )
            }

            val sha256 = storageDataSource.calculateSha256(file)
            if (sha256 != record.sha256Hash) {
                localDataSource.updateVerification(
                    modelId = modelId,
                    status = ModelVerificationStatus.FAILED,
                    provenance = ChecksumProvenance.MISMATCH,
                    verifiedAtMillis = now
                )
                return@withContext ModelVerificationOutcome.Failed(
                    ModelVerificationStatus.FAILED,
                    "SHA-256 mismatch on disk."
                )
            }

            val inspection = ggufInspector.inspect(file)
            if (!inspection.isValid) {
                localDataSource.updateVerification(
                    modelId = modelId,
                    status = ModelVerificationStatus.FAILED,
                    provenance = record.checksumProvenance,
                    verifiedAtMillis = now
                )
                return@withContext ModelVerificationOutcome.Failed(
                    ModelVerificationStatus.FAILED,
                    inspection.failureReason ?: "Invalid GGUF structure."
                )
            }

            val expectedFromCatalog = record.catalogId
                ?.let { catalogDataSource.findById(it)?.expectedSha256?.lowercase() }
            val status = if (expectedFromCatalog != null && expectedFromCatalog == sha256) {
                ModelVerificationStatus.VERIFIED_PUBLISHER
            } else {
                ModelVerificationStatus.VERIFIED_LOCAL_SHA256
            }
            val provenance = if (expectedFromCatalog != null && expectedFromCatalog == sha256) {
                ChecksumProvenance.PUBLISHER_VERIFIED
            } else {
                ChecksumProvenance.LOCALLY_CALCULATED
            }
            localDataSource.updateVerification(modelId, status, provenance, now)
            val updated = record.copy(
                verificationStatus = status,
                checksumProvenance = provenance,
                lastVerifiedAtMillis = now
            )
            ModelVerificationOutcome.Verified(updated)
        }

    override suspend fun activateModel(modelId: String): ActivationResult =
        activationCoordinator.activateModel(modelId)

    override suspend fun unloadActiveModel(): Boolean =
        activationCoordinator.unloadActiveModel()

    override suspend fun deleteInstalledModel(modelId: String): DeleteModelOutcome =
        withContext(ioDispatcher) {
            if (activationCoordinator.isModelProtectedFromDeletion(modelId)) {
                return@withContext DeleteModelOutcome.BlockedActiveModel(
                    "Unload or stop the active model before deleting it."
                )
            }
            val record = localDataSource.getInstalledModelById(modelId)
                ?: return@withContext DeleteModelOutcome.NotFound

            val managedFile = runCatching {
                storageDataSource.resolveManagedFile(record.managedRelativePath)
            }.getOrNull()
            val bytesOnDisk = managedFile?.takeIf { it.exists() }?.length() ?: record.fileSizeBytes

            if (!storageDataSource.deleteManagedFile(record.managedRelativePath)) {
                return@withContext DeleteModelOutcome.Failed(
                    "Unable to remove model file '${record.managedRelativePath}'."
                )
            }
            localDataSource.deleteInstalledModel(modelId)

            val prefs = preferencesDataSource.getPreferences()
            if (prefs.defaultModelId == modelId) {
                preferencesDataSource.setDefaultModelId(null)
            }
            if (prefs.preferredActiveModelId == modelId) {
                preferencesDataSource.setPreferredActiveModelId(null)
            }
            bumpStorageRefresh()
            DeleteModelOutcome.Deleted(modelId, bytesOnDisk)
        }

    override suspend fun cleanupIncompleteDownloads(): Int = withContext(ioDispatcher) {
        val partials = storageDataSource.listPartialDownloads()
        var removed = 0
        partials.forEach { partial ->
            val modelId = partial.modelIdHint
            val dlState = modelId?.let { downloadDataSource.downloads.value[it] }
            if (dlState !is ModelDownloadState.Downloading && dlState !is ModelDownloadState.Verifying) {
                if (modelId != null) {
                    downloadDataSource.cancelDownload(modelId)
                    removed++
                }
            }
        }
        removed += storageDataSource.cleanupAllTempFiles()
        bumpStorageRefresh()
        removed
    }

    override suspend fun setDefaultModel(modelId: String?) {
        preferencesDataSource.setDefaultModelId(modelId)
    }

    override suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        preferencesDataSource.setWifiOnlyDownloads(enabled)
    }

    override suspend fun refreshStorageAndIntegrity() {
        withContext(ioDispatcher) {
            downloadDataSource.restorePartialStatesFromDisk()
            val installed = localDataSource.getAllInstalledModels()
            val now = System.currentTimeMillis()
            installed.forEach { record ->
                val exists = runCatching {
                    storageDataSource.resolveManagedFile(record.managedRelativePath).exists()
                }.getOrDefault(false)
                if (!exists && record.verificationStatus != ModelVerificationStatus.MISSING_FILE) {
                    localDataSource.updateVerification(
                        modelId = record.modelId,
                        status = ModelVerificationStatus.MISSING_FILE,
                        provenance = record.checksumProvenance,
                        verifiedAtMillis = now
                    )
                }
            }
            bumpStorageRefresh()
        }
    }

    private fun buildModelInfo(
        id: String,
        metadata: ModelMetadata,
        installed: InstalledModelRecord?,
        downloadState: ModelDownloadState,
        prefs: ModelManagerPreferences,
        residentModelId: String?,
        runtimeState: RuntimeState
    ): ModelInfo {
        val managedFile: File? = installed?.let {
            runCatching { storageDataSource.resolveManagedFile(it.managedRelativePath) }.getOrNull()
        }
        val filePresent = managedFile?.exists() == true
        val isResident = installed != null && residentModelId == id && (
            runtimeState is RuntimeState.Ready ||
                runtimeState is RuntimeState.Generating ||
                runtimeState is RuntimeState.Cancelling
            )

        val status = when {
            isResident && runtimeState is RuntimeState.Generating -> ModelStatus.ACTIVE_GENERATING
            isResident -> ModelStatus.ACTIVE_READY
            runtimeState is RuntimeState.Initializing &&
                managedFile != null &&
                runCatching { managedFile.canonicalPath }.getOrNull() == runtimeState.modelPath -> ModelStatus.ACTIVE_LOADING
            downloadState is ModelDownloadState.Downloading || downloadState is ModelDownloadState.Queued -> ModelStatus.DOWNLOADING
            downloadState is ModelDownloadState.Verifying -> ModelStatus.VALIDATING
            downloadState is ModelDownloadState.Paused -> ModelStatus.PAUSED
            downloadState is ModelDownloadState.Failed && installed == null -> ModelStatus.ERROR
            installed != null && (!filePresent || installed.verificationStatus == ModelVerificationStatus.MISSING_FILE) -> ModelStatus.FILE_MISSING
            installed != null && installed.verificationStatus == ModelVerificationStatus.FAILED -> ModelStatus.CORRUPT
            installed != null -> ModelStatus.INSTALLED
            else -> ModelStatus.NOT_INSTALLED
        }

        val isDefault = (prefs.defaultModelId == id) || (prefs.defaultModelId == null && metadata.isRecommendedDefault)
        val canDelete = installed != null && !isResident && status != ModelStatus.ACTIVE_LOADING

        return ModelInfo(
            id = id,
            metadata = metadata,
            installedRecord = installed,
            downloadState = downloadState,
            status = status,
            isDefault = isDefault,
            isResidentInMemory = isResident,
            isPreferredActive = prefs.preferredActiveModelId == id,
            managedAbsolutePath = managedFile?.absolutePath,
            canDelete = canDelete
        )
    }

    private fun synthesizeMetadataFromInstalled(rec: InstalledModelRecord): ModelMetadata =
        ModelMetadata(
            id = rec.modelId,
            displayName = rec.displayName,
            family = rec.family,
            parameterSize = rec.parameterSize,
            quantization = rec.quantization,
            format = rec.modelFormat,
            fileName = rec.sourceDisplayName ?: rec.managedRelativePath,
            approximateSizeBytes = rec.fileSizeBytes,
            expectedSha256 = rec.sha256Hash,
            checksumProvenance = rec.checksumProvenance,
            publisher = rec.publisher,
            license = ModelLicense(name = rec.licenseName, url = rec.licenseUrl),
            source = ModelSource.ManualImport(rec.sourceDisplayName ?: rec.managedRelativePath),
            compatibility = ModelCompatibility(
                status = rec.compatibilityStatus,
                supportedArchitecture = rec.architecture,
                requiredRuntime = "llama.cpp CPU (ARM64)",
                defaultContextLength = rec.recommendedContextLength,
                maxVerifiedContextLength = rec.recommendedContextLength,
                nativeMaxContextLength = null,
                recommendedThreadCount = rec.recommendedThreads,
                expectedPeakRamBytes = rec.expectedPeakRamBytes,
                minRequiredFreeRamBytes = maxOf(1_600_000_000L, rec.fileSizeBytes + 700L * 1024L * 1024L),
                notes = "Locally imported GGUF model (GGUF v${rec.ggufVersion})."
            ),
            isRecommendedDefault = false
        )

    private fun computeStorageSummary(installed: List<InstalledModelRecord>): ModelStorageSummary {
        val partials = storageDataSource.listPartialDownloads()
        val totalInstalled = installed.sumOf { rec ->
            val onDisk = runCatching {
                storageDataSource.resolveManagedFile(rec.managedRelativePath)
            }.getOrNull()?.takeIf { it.exists() }?.length()
            onDisk ?: rec.fileSizeBytes
        }
        return ModelStorageSummary(
            installedModelCount = installed.size,
            totalInstalledBytes = totalInstalled,
            partialDownloads = partials,
            totalPartialDownloadBytes = partials.sumOf { it.bytesOnDisk },
            availableDeviceStorageBytes = storageDataSource.getAvailableStorageBytes(),
            managedDirectoryPath = storageDataSource.getManagedDirectory().absolutePath
        )
    }

    private fun bumpStorageRefresh() {
        storageRefreshTick.value = storageRefreshTick.value + 1L
    }
}

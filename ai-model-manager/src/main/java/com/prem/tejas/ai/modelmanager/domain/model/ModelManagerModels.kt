package com.prem.tejas.ai.modelmanager.domain.model

import com.prem.tejas.ai.modelmanager.util.DecimalByteFormatter
import com.prem.tejas.ai.runtime.LoadedModelInfo
import com.prem.tejas.ai.runtime.RuntimeError
import com.prem.tejas.ai.runtime.RuntimeState

enum class ChecksumProvenance(val label: String) {
    PUBLISHER_VERIFIED("Publisher-verified SHA-256"),
    LOCALLY_CALCULATED("Locally calculated SHA-256"),
    UNVERIFIED("Unverified"),
    MISMATCH("Checksum mismatch")
}

enum class ModelFormat(val extension: String, val displayName: String) {
    GGUF("gguf", "GGUF")
}

sealed interface ModelSource {
    data class CatalogDownload(
        val downloadUrl: String,
        val repositoryUrl: String
    ) : ModelSource

    data class ManualImport(
        val sourceDisplayName: String
    ) : ModelSource
}

enum class InstalledSourceType {
    CATALOG_DOWNLOAD,
    MANUAL_IMPORT
}

data class ModelLicense(
    val name: String,
    val url: String?,
    val notes: String? = null
)

enum class ModelCompatibilityStatus(val label: String) {
    VERIFIED_RECOMMENDED("Verified Recommended"),
    OPTIONAL_PARTIAL_VERIFICATION("Optional (Partial Verification)"),
    MANUALLY_IMPORTED_COMPATIBLE("GGUF Runtime Compatible"),
    INCOMPATIBLE("Incompatible")
}

data class ModelCompatibility(
    val status: ModelCompatibilityStatus,
    val supportedArchitecture: String,
    val requiredRuntime: String,
    val defaultContextLength: Int,
    val maxVerifiedContextLength: Int?,
    val nativeMaxContextLength: Int?,
    val recommendedThreadCount: Int,
    val expectedPeakRamBytes: Long,
    val minRequiredFreeRamBytes: Long,
    val notes: String
)

enum class ModelVerificationStatus(val label: String) {
    VERIFIED_PUBLISHER("Publisher SHA-256 Verified"),
    VERIFIED_LOCAL_SHA256("Local SHA-256 Verified"),
    FAILED("Verification Failed"),
    MISSING_FILE("File Missing")
}

enum class ModelStatus(val label: String) {
    NOT_INSTALLED("Not Installed"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    VALIDATING("Validating"),
    INSTALLED("Installed"),
    ACTIVE_LOADING("Loading into RAM"),
    ACTIVE_READY("Active in RAM"),
    ACTIVE_GENERATING("Generating"),
    FILE_MISSING("Missing File"),
    CORRUPT("Corrupt"),
    ERROR("Error")
}

data class ModelMetadata(
    val id: String,
    val displayName: String,
    val family: String,
    val parameterSize: String,
    val quantization: String,
    val format: ModelFormat,
    val fileName: String,
    val approximateSizeBytes: Long,
    val expectedSha256: String?,
    val checksumProvenance: ChecksumProvenance,
    val publisher: String,
    val license: ModelLicense,
    val source: ModelSource,
    val compatibility: ModelCompatibility,
    val isRecommendedDefault: Boolean = false
)

data class InstalledModelRecord(
    val modelId: String,
    val catalogId: String?,
    val displayName: String,
    val family: String,
    val parameterSize: String,
    val quantization: String,
    val modelFormat: ModelFormat,
    val architecture: String,
    val managedRelativePath: String,
    val fileSizeBytes: Long,
    val sha256Hash: String,
    val checksumProvenance: ChecksumProvenance,
    val publisher: String,
    val licenseName: String,
    val licenseUrl: String?,
    val sourceType: InstalledSourceType,
    val sourceDisplayName: String?,
    val installedAtMillis: Long,
    val lastUsedAtMillis: Long?,
    val lastVerifiedAtMillis: Long,
    val verificationStatus: ModelVerificationStatus,
    val compatibilityStatus: ModelCompatibilityStatus,
    val ggufVersion: Int,
    val recommendedContextLength: Int,
    val recommendedThreads: Int,
    val expectedPeakRamBytes: Long
)

enum class ValidationStage(val label: String) {
    CHECKING_FILE_SIZE("Verifying file size"),
    CALCULATING_SHA256("Calculating SHA-256 checksum"),
    VALIDATING_GGUF("Validating GGUF structure"),
    PROMOTING_FILE("Finalizing local installation")
}

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data object Queued : ModelDownloadState

    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long?,
        val etaSeconds: Long?
    ) : ModelDownloadState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class Paused(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val reason: String
    ) : ModelDownloadState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class Verifying(val stage: ValidationStage) : ModelDownloadState

    data class Completed(val modelId: String) : ModelDownloadState

    data class Failed(
        val reason: String,
        val canRetry: Boolean = true,
        val partialBytesAvailable: Long = 0L
    ) : ModelDownloadState

    data object Cancelled : ModelDownloadState
}

sealed interface ModelInstallationState {
    data object Idle : ModelInstallationState
    data class Inspecting(val fileName: String) : ModelInstallationState
    data class Copying(
        val fileName: String,
        val bytesCopied: Long,
        val totalBytes: Long?
    ) : ModelInstallationState
    data class Validating(val fileName: String, val stage: ValidationStage) : ModelInstallationState
    data class Success(val model: InstalledModelRecord) : ModelInstallationState
    data class DuplicateDetected(val existingModel: InstalledModelRecord) : ModelInstallationState
    data class Failed(val title: String, val message: String) : ModelInstallationState
}

data class ModelInfo(
    val id: String,
    val metadata: ModelMetadata,
    val installedRecord: InstalledModelRecord?,
    val downloadState: ModelDownloadState,
    val status: ModelStatus,
    val isDefault: Boolean,
    val isResidentInMemory: Boolean,
    val isPreferredActive: Boolean,
    val managedAbsolutePath: String?,
    val canDelete: Boolean
)

data class ModelManagerPreferences(
    val defaultModelId: String? = null,
    val preferredActiveModelId: String? = null,
    val wifiOnlyDownloads: Boolean = true
)

data class PartialDownloadInfo(
    val fileName: String,
    val modelIdHint: String?,
    val bytesOnDisk: Long,
    val lastModifiedMillis: Long
)

data class ModelStorageSummary(
    val installedModelCount: Int = 0,
    val totalInstalledBytes: Long = 0L,
    val partialDownloads: List<PartialDownloadInfo> = emptyList(),
    val totalPartialDownloadBytes: Long = 0L,
    val availableDeviceStorageBytes: Long? = null,
    val managedDirectoryPath: String = ""
)

sealed interface DownloadActionResult {
    data object Started : DownloadActionResult
    data object AlreadyInProgress : DownloadActionResult
    data object AlreadyInstalled : DownloadActionResult
    data class BlockedWifiOnly(val message: String) : DownloadActionResult
    data class BlockedInsufficientStorage(val requiredBytes: Long, val availableBytes: Long) : DownloadActionResult
    data class Rejected(val reason: String) : DownloadActionResult
}

sealed interface DeleteModelOutcome {
    data class Deleted(val modelId: String, val reclaimedBytes: Long) : DeleteModelOutcome
    data class BlockedActiveModel(val reason: String) : DeleteModelOutcome
    data object NotFound : DeleteModelOutcome
    data class Failed(val reason: String) : DeleteModelOutcome
}

sealed interface ModelVerificationOutcome {
    data class Verified(val record: InstalledModelRecord) : ModelVerificationOutcome
    data class Failed(val status: ModelVerificationStatus, val reason: String) : ModelVerificationOutcome
    data object NotFound : ModelVerificationOutcome
}

enum class SwitchPhase(val label: String) {
    CHECKING_LIFECYCLE("Checking app lifecycle state"),
    VALIDATING_MODEL("Checking installed model & GGUF integrity"),
    STOPPING_ACTIVE_GENERATION("Stopping active inference"),
    UNLOADING_PREVIOUS_MODEL("Unloading previous resident model"),
    CHECKING_MEMORY("Checking available RAM"),
    INITIALIZING_MODEL("Initializing local runtime")
}

sealed interface ActivationError {
    val title: String
    val message: String

    data object ModelNotInstalled : ActivationError {
        override val title = "Model not installed"
        override val message = "The requested model is not installed in local storage."
    }

    data object UnsafeLifecycleState : ActivationError {
        override val title = "Unsafe lifecycle state"
        override val message = "Bring TEJAS to the foreground before loading or switching models."
    }

    data class MissingFile(override val message: String) : ActivationError {
        override val title = "Model file missing"
    }

    data class CorruptOrInvalidGguf(override val message: String) : ActivationError {
        override val title = "Invalid GGUF model"
    }

    data class InsufficientMemory(
        val availableBytes: Long,
        val requiredBytes: Long
    ) : ActivationError {
        override val title = "Insufficient available RAM"
        override val message = "Available RAM (${DecimalByteFormatter.formatBytes(availableBytes)}) is below the safe minimum (${DecimalByteFormatter.formatBytes(requiredBytes)})."
    }

    data class NativeInitializationFailed(val runtimeError: RuntimeError) : ActivationError {
        override val title = "Runtime initialization failed"
        override val message = runtimeError.message
    }

    data object Cancelled : ActivationError {
        override val title = "Model switch cancelled"
        override val message = "Model loading was cancelled before completion."
    }
}

sealed interface ActivationState {
    data class Idle(
        val residentModelId: String? = null,
        val loadedModelInfo: LoadedModelInfo? = null,
        val residentCount: Int = 0
    ) : ActivationState {
        init {
            require(residentCount in 0..1) { "activeResidentModelCount must be <= 1" }
        }
    }

    data class Switching(
        val targetModelId: String,
        val previousModelId: String?,
        val phase: SwitchPhase
    ) : ActivationState

    data class Failed(
        val attemptedModelId: String,
        val error: ActivationError
    ) : ActivationState
}

sealed interface ActivationResult {
    data class Activated(
        val model: InstalledModelRecord,
        val loadedInfo: LoadedModelInfo,
        val memoryDeltaBytes: Long?
    ) : ActivationResult

    data class Failed(val error: ActivationError) : ActivationResult
}

data class ActiveModelSnapshot(
    val residentModel: InstalledModelRecord? = null,
    val preferredModel: InstalledModelRecord? = null,
    val runtimeState: RuntimeState = RuntimeState.Uninitialized,
    val activeResidentModelCount: Int = 0,
    val activationState: ActivationState = ActivationState.Idle(),
    val lastActivationError: ActivationError? = null
) {
    init {
        require(activeResidentModelCount in 0..1) {
            "Invariant violated: activeResidentModelCount ($activeResidentModelCount) > 1"
        }
    }
}


package com.prem.tejas.ai.modelmanager.data.importer

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.di.ModelManagerIoDispatcher
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.InstalledSourceType
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelInstallationState
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.modelmanager.domain.model.ValidationStage
import com.prem.tejas.ai.modelmanager.util.DecimalByteFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class UriSourceMetadata(
    val displayName: String?,
    val sizeBytes: Long?
)

/**
 * Handles offline manual `.gguf` import from Android's Storage Access Framework (`content://` URIs)
 * without requiring broad external storage permissions or modifying the original user file.
 */
@Singleton
class ModelInstallationDataSource internal constructor(
    private val storageDataSource: ModelStorageDataSource,
    private val localDataSource: ModelMetadataLocalDataSource,
    private val ggufInspector: GgufMetadataInspector,
    private val ioDispatcher: CoroutineDispatcher,
    private val metadataReader: (String) -> UriSourceMetadata,
    private val streamOpener: (String) -> InputStream?,
    private val storageSafetyBufferBytes: Long = ModelStorageDataSource.REQUIRED_FREE_STORAGE_BUFFER_BYTES,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        storageDataSource: ModelStorageDataSource,
        localDataSource: ModelMetadataLocalDataSource,
        ggufInspector: GgufMetadataInspector,
        @ModelManagerIoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(
        storageDataSource = storageDataSource,
        localDataSource = localDataSource,
        ggufInspector = ggufInspector,
        ioDispatcher = ioDispatcher,
        metadataReader = buildUriMetadataReader(context.contentResolver),
        streamOpener = buildUriStreamOpener(context.contentResolver)
    )

    private val _importState = MutableStateFlow<ModelInstallationState>(ModelInstallationState.Idle)
    val importState: StateFlow<ModelInstallationState> = _importState.asStateFlow()

    fun resetState() {
        _importState.value = ModelInstallationState.Idle
    }

    suspend fun importFromUri(uriString: String): ModelInstallationState = withContext(ioDispatcher) {
        val meta = metadataReader(uriString)
        val rawName = sanitizeFileName(
            meta.displayName ?: runCatching { Uri.parse(uriString).lastPathSegment }.getOrNull()
        )
        _importState.value = ModelInstallationState.Inspecting(rawName)

        if (!rawName.lowercase().endsWith(".gguf")) {
            val failed = ModelInstallationState.Failed(
                title = "Unsupported file type",
                message = "Selected file '$rawName' does not have a .gguf extension. Please choose a valid GGUF model file."
            )
            _importState.value = failed
            return@withContext failed
        }

        val knownSize = meta.sizeBytes
        val availableBytes = storageDataSource.getAvailableStorageBytes()
        if (knownSize != null && knownSize > 0L && availableBytes != null) {
            val required = knownSize + storageSafetyBufferBytes
            if (availableBytes < required) {
                val failed = ModelInstallationState.Failed(
                    title = "Insufficient storage",
                    message = "Need ${DecimalByteFormatter.formatBytes(required)} free to import '$rawName' safely, " +
                        "only ${DecimalByteFormatter.formatBytes(availableBytes)} available."
                )
                _importState.value = failed
                return@withContext failed
            }
        }

        val inputStream = streamOpener(uriString)
        if (inputStream == null) {
            val failed = ModelInstallationState.Failed(
                title = "Cannot read selected file",
                message = "TEJAS could not open a read stream for '$rawName'."
            )
            _importState.value = failed
            return@withContext failed
        }

        val tempFile = storageDataSource.createTempImportFile(rawName.removeSuffix(".gguf"))
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            var bytesCopied = 0L
            var lastEmitMs = 0L

            inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        bytesCopied += read

                        val nowMs = clockMillis()
                        if (nowMs - lastEmitMs >= PROGRESS_EMIT_MS) {
                            lastEmitMs = nowMs
                            _importState.value = ModelInstallationState.Copying(
                                fileName = rawName,
                                bytesCopied = bytesCopied,
                                totalBytes = knownSize
                            )
                        }
                    }
                    output.fd.sync()
                }
            }

            if (bytesCopied <= 0L) {
                storageDataSource.discardTempFile(tempFile)
                val failed = ModelInstallationState.Failed(
                    title = "Empty file",
                    message = "The selected GGUF file '$rawName' is empty."
                )
                _importState.value = failed
                return@withContext failed
            }

            _importState.value = ModelInstallationState.Validating(
                fileName = rawName,
                stage = ValidationStage.CALCULATING_SHA256
            )
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }

            val existing = localDataSource.findBySha256(sha256)
            if (existing != null) {
                storageDataSource.discardTempFile(tempFile)
                val duplicate = ModelInstallationState.DuplicateDetected(existing)
                _importState.value = duplicate
                return@withContext duplicate
            }

            _importState.value = ModelInstallationState.Validating(
                fileName = rawName,
                stage = ValidationStage.VALIDATING_GGUF
            )
            val inspection = ggufInspector.inspect(tempFile)
            if (!inspection.isValid || !inspection.isRuntimeArchitectureSupported) {
                storageDataSource.discardTempFile(tempFile)
                val failed = ModelInstallationState.Failed(
                    title = "Invalid or incompatible GGUF",
                    message = inspection.failureReason ?: "'$rawName' failed GGUF validation."
                )
                _importState.value = failed
                return@withContext failed
            }

            _importState.value = ModelInstallationState.Validating(
                fileName = rawName,
                stage = ValidationStage.PROMOTING_FILE
            )
            val modelId = "imported_${sha256.take(12)}"
            val relativePath = storageDataSource.buildManagedRelativePath(modelId, sha256)
            storageDataSource.promoteTempToManaged(tempFile, relativePath)

            val now = clockMillis()
            val cleanBaseName = rawName.removeSuffix(".gguf").removeSuffix(".GGUF")
            val displayName = inspection.generalName?.takeIf { it.isNotBlank() } ?: cleanBaseName
            val detectedArch = inspection.architecture ?: "unknown"
            val estRam = (bytesCopied + 950L * 1024L * 1024L).coerceAtLeast(1_600_000_000L)

            val record = InstalledModelRecord(
                modelId = modelId,
                catalogId = null,
                displayName = displayName,
                family = detectedArch.uppercase(),
                parameterSize = "Imported GGUF",
                quantization = inferQuantizationLabel(rawName),
                modelFormat = ModelFormat.GGUF,
                architecture = detectedArch,
                managedRelativePath = relativePath,
                fileSizeBytes = bytesCopied,
                sha256Hash = sha256,
                checksumProvenance = ChecksumProvenance.LOCALLY_CALCULATED,
                publisher = "Local user import",
                licenseName = "User-supplied model",
                licenseUrl = null,
                sourceType = InstalledSourceType.MANUAL_IMPORT,
                sourceDisplayName = rawName,
                installedAtMillis = now,
                lastUsedAtMillis = null,
                lastVerifiedAtMillis = now,
                verificationStatus = ModelVerificationStatus.VERIFIED_LOCAL_SHA256,
                compatibilityStatus = ModelCompatibilityStatus.MANUALLY_IMPORTED_COMPATIBLE,
                ggufVersion = inspection.ggufVersion,
                recommendedContextLength = DEFAULT_CONTEXT_LENGTH,
                recommendedThreads = DEFAULT_THREADS,
                expectedPeakRamBytes = estRam
            )
            localDataSource.upsertInstalledModel(record)
            val success = ModelInstallationState.Success(record)
            _importState.value = success
            success
        } catch (ce: CancellationException) {
            storageDataSource.discardTempFile(tempFile)
            _importState.value = ModelInstallationState.Idle
            throw ce
        } catch (t: Throwable) {
            storageDataSource.discardTempFile(tempFile)
            val failed = ModelInstallationState.Failed(
                title = "Import failed",
                message = t.message ?: "Unable to import '$rawName'."
            )
            _importState.value = failed
            failed
        }
    }

    private fun sanitizeFileName(raw: String?): String {
        val base = raw?.substringAfterLast('/')?.substringAfterLast('\\')?.trim()
        return if (base.isNullOrBlank()) "imported_model.gguf" else base
    }

    private fun inferQuantizationLabel(fileName: String): String {
        val regex = Regex("(Q[0-9]_[A-Z0-9_]+|F16|BF16|IQ[0-9]_[A-Z0-9_]+)", RegexOption.IGNORE_CASE)
        return regex.find(fileName)?.value?.uppercase() ?: "GGUF"
    }

    companion object {
        private const val COPY_BUFFER_BYTES = 128 * 1024
        private const val PROGRESS_EMIT_MS = 180L
        private const val DEFAULT_CONTEXT_LENGTH = 2048
        private const val DEFAULT_THREADS = 4
    }
}

private fun buildUriMetadataReader(contentResolver: ContentResolver): (String) -> UriSourceMetadata =
    { uriStr -> readUriMetadataFromResolver(contentResolver, uriStr) }

private fun buildUriStreamOpener(contentResolver: ContentResolver): (String) -> InputStream? = { uriStr ->
    try {
        contentResolver.openInputStream(Uri.parse(uriStr))
    } catch (_: Throwable) {
        null
    }
}

private fun readUriMetadataFromResolver(
    contentResolver: ContentResolver,
    uriString: String
): UriSourceMetadata {
    val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return UriSourceMetadata(null, null)
    return runCatching {
        contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else null
                UriSourceMetadata(name, size)
            } else null
        }
    }.getOrNull() ?: UriSourceMetadata(uri.lastPathSegment, null)
}


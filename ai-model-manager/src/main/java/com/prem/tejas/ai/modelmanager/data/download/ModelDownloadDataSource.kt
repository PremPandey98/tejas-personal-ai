package com.prem.tejas.ai.modelmanager.data.download

import com.prem.tejas.ai.modelmanager.data.catalog.ModelCatalogDataSource
import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.data.local.ModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.data.storage.ModelStorageDataSource
import com.prem.tejas.ai.modelmanager.data.validation.GgufMetadataInspector
import com.prem.tejas.ai.modelmanager.di.ModelManagerIoDispatcher
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.DownloadActionResult
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.InstalledSourceType
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelDownloadState
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelMetadata
import com.prem.tejas.ai.modelmanager.domain.model.ModelSource
import com.prem.tejas.ai.modelmanager.util.DecimalByteFormatter
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.modelmanager.domain.model.ValidationStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resumable, policy-enforced HTTP GGUF downloader with staging `.part` isolation,
 * SHA-256 verification, GGUF header validation, and atomic promotion into managed storage.
 */
@Singleton
class ModelDownloadDataSource internal constructor(
    private val catalogDataSource: ModelCatalogDataSource,
    private val storageDataSource: ModelStorageDataSource,
    private val localDataSource: ModelMetadataLocalDataSource,
    private val preferencesDataSource: ModelPreferencesDataSource,
    private val networkPolicyChecker: NetworkPolicyChecker,
    private val ggufInspector: GgufMetadataInspector,
    private val serviceController: DownloadServiceController,
    private val ioDispatcher: CoroutineDispatcher,
    private val allowLoopbackHttpForTesting: Boolean = false,
    private val storageSafetyBufferBytes: Long = ModelStorageDataSource.REQUIRED_FREE_STORAGE_BUFFER_BYTES,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val customCatalogLookup: ((String) -> ModelMetadata?)? = null
) {

    @Inject
    constructor(
        catalogDataSource: ModelCatalogDataSource,
        storageDataSource: ModelStorageDataSource,
        localDataSource: ModelMetadataLocalDataSource,
        preferencesDataSource: ModelPreferencesDataSource,
        networkPolicyChecker: NetworkPolicyChecker,
        ggufInspector: GgufMetadataInspector,
        serviceController: DownloadServiceController,
        @ModelManagerIoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(
        catalogDataSource = catalogDataSource,
        storageDataSource = storageDataSource,
        localDataSource = localDataSource,
        preferencesDataSource = preferencesDataSource,
        networkPolicyChecker = networkPolicyChecker,
        ggufInspector = ggufInspector,
        serviceController = serviceController,
        ioDispatcher = ioDispatcher,
        allowLoopbackHttpForTesting = false
    )

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val cancelFlags = ConcurrentHashMap<String, AtomicBoolean>()

    private val _downloads = MutableStateFlow<Map<String, ModelDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, ModelDownloadState>> = _downloads.asStateFlow()

    suspend fun startOrResumeDownload(modelId: String): DownloadActionResult {
        val metadata = lookupModel(modelId)
            ?: return DownloadActionResult.Rejected("Unknown catalog model: $modelId")

        val source = metadata.source as? ModelSource.CatalogDownload
            ?: return DownloadActionResult.Rejected("${metadata.displayName} has no download URL.")

        if (!isAllowedDownloadUrl(source.downloadUrl)) {
            return DownloadActionResult.Rejected("Untrusted download scheme; HTTPS is required.")
        }

        if (localDataSource.getInstalledModelById(modelId) != null) {
            return DownloadActionResult.AlreadyInstalled
        }

        val existingJob = activeJobs[modelId]
        if (existingJob?.isActive == true) {
            return DownloadActionResult.AlreadyInProgress
        }

        val net = networkPolicyChecker.currentStatus()
        if (!net.isConnected) {
            return DownloadActionResult.Rejected("No active internet connection.")
        }
        val prefs = preferencesDataSource.getPreferences()
        if (prefs.wifiOnlyDownloads && !net.isUnmeteredWifi) {
            return DownloadActionResult.BlockedWifiOnly(
                "Wi-Fi-only downloads is enabled. Connect to Wi-Fi or disable the restriction in Model Settings."
            )
        }

        val partFile = storageDataSource.getPartialFileForModel(modelId)
        val existingPartialBytes = if (partFile.exists()) partFile.length() else 0L
        val remainingDownloadBytes = (metadata.approximateSizeBytes - existingPartialBytes).coerceAtLeast(0L)
        val requiredAvailableBytes = remainingDownloadBytes + storageSafetyBufferBytes
        val availableBytes = storageDataSource.getAvailableStorageBytes()
        if (availableBytes != null && availableBytes < requiredAvailableBytes) {
            return DownloadActionResult.BlockedInsufficientStorage(
                requiredBytes = requiredAvailableBytes,
                availableBytes = availableBytes
            )
        }

        pauseFlags[modelId] = AtomicBoolean(false)
        cancelFlags[modelId] = AtomicBoolean(false)
        updateState(modelId, ModelDownloadState.Queued)
        serviceController.onDownloadStarted(modelId, metadata.displayName)

        val job = scope.launch {
            executeDownload(metadata, source.downloadUrl, partFile)
        }
        activeJobs[modelId] = job
        return DownloadActionResult.Started
    }

    suspend fun pauseDownload(modelId: String) {
        pauseFlags.getOrPut(modelId) { AtomicBoolean(false) }.set(true)
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        val metadata = lookupModel(modelId)
        val partFile = storageDataSource.getPartialFileForModel(modelId)
        val partialBytes = if (partFile.exists()) partFile.length() else 0L
        updateState(
            modelId,
            ModelDownloadState.Paused(
                downloadedBytes = partialBytes,
                totalBytes = metadata?.approximateSizeBytes ?: partialBytes,
                reason = "Paused by user"
            )
        )
        serviceController.onDownloadFinished(modelId, activeJobs.size)
    }

    suspend fun cancelDownload(modelId: String) {
        cancelFlags.getOrPut(modelId) { AtomicBoolean(false) }.set(true)
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        storageDataSource.discardTempFile(storageDataSource.getPartialFileForModel(modelId))
        updateState(modelId, ModelDownloadState.Cancelled)
        serviceController.onDownloadFinished(modelId, activeJobs.size)
    }

    fun restorePartialStatesFromDisk() {
        val partials = storageDataSource.listPartialDownloads()
        val updated = _downloads.value.toMutableMap()
        partials.forEach { partial ->
            val modelId = partial.modelIdHint ?: return@forEach
            if (activeJobs[modelId]?.isActive != true && updated[modelId] == null) {
                val meta = lookupModel(modelId) ?: return@forEach
                updated[modelId] = ModelDownloadState.Paused(
                    downloadedBytes = partial.bytesOnDisk,
                    totalBytes = meta.approximateSizeBytes,
                    reason = "Incomplete download (${DecimalByteFormatter.formatBytes(partial.bytesOnDisk)} saved)"
                )
            }
        }
        _downloads.value = updated
    }

    internal suspend fun awaitActiveDownloadForTesting(modelId: String) {
        activeJobs[modelId]?.join()
    }

    private suspend fun executeDownload(
        metadata: ModelMetadata,
        downloadUrl: String,
        partFile: File
    ) {
        val modelId = metadata.id
        try {
            var existingBytes = if (partFile.exists()) partFile.length() else 0L
            val expectedBytes = metadata.approximateSizeBytes
            if (expectedBytes <= 0L || existingBytes != expectedBytes) {
                val result = streamFromServer(metadata, downloadUrl, partFile, existingBytes)
                if (result != StreamOutcome.Completed) return
            }

            // 1. Verify file size
            updateState(modelId, ModelDownloadState.Verifying(ValidationStage.CHECKING_FILE_SIZE))
            val actualSize = partFile.length()
            if (expectedBytes > 0L && actualSize != expectedBytes) {
                storageDataSource.discardTempFile(partFile)
                updateState(
                    modelId,
                    ModelDownloadState.Failed(
                        reason = "Downloaded size ($actualSize B) does not match expected size ($expectedBytes B).",
                        canRetry = true,
                        partialBytesAvailable = 0L
                    )
                )
                return
            }

            // 2-3. Calculate SHA-256 and compare against publisher checksum when present
            updateState(modelId, ModelDownloadState.Verifying(ValidationStage.CALCULATING_SHA256))
            val calculatedSha256 = storageDataSource.calculateSha256(partFile)
            val expectedSha = metadata.expectedSha256?.lowercase()
            if (expectedSha != null && calculatedSha256 != expectedSha) {
                storageDataSource.discardTempFile(partFile)
                updateState(
                    modelId,
                    ModelDownloadState.Failed(
                        reason = "SHA-256 checksum mismatch after download. Corrupt file removed.",
                        canRetry = true,
                        partialBytesAvailable = 0L
                    )
                )
                return
            }

            // 4-5. Validate GGUF header & architecture compatibility
            updateState(modelId, ModelDownloadState.Verifying(ValidationStage.VALIDATING_GGUF))
            val gguf = ggufInspector.inspect(partFile)
            if (!gguf.isValid || !gguf.isRuntimeArchitectureSupported) {
                storageDataSource.discardTempFile(partFile)
                updateState(
                    modelId,
                    ModelDownloadState.Failed(
                        reason = gguf.failureReason ?: "Downloaded file is not a compatible GGUF model.",
                        canRetry = true,
                        partialBytesAvailable = 0L
                    )
                )
                return
            }

            // 6-8. Atomic promote to managed storage & save persistence record
            updateState(modelId, ModelDownloadState.Verifying(ValidationStage.PROMOTING_FILE))
            val relativePath = storageDataSource.buildManagedRelativePath(modelId, calculatedSha256)
            storageDataSource.promoteTempToManaged(partFile, relativePath)

            val provenance = if (expectedSha != null) {
                ChecksumProvenance.PUBLISHER_VERIFIED
            } else {
                ChecksumProvenance.LOCALLY_CALCULATED
            }
            val verificationStatus = if (expectedSha != null) {
                ModelVerificationStatus.VERIFIED_PUBLISHER
            } else {
                ModelVerificationStatus.VERIFIED_LOCAL_SHA256
            }

            val now = clockMillis()
            val record = InstalledModelRecord(
                modelId = modelId,
                catalogId = metadata.id,
                displayName = metadata.displayName,
                family = metadata.family,
                parameterSize = metadata.parameterSize,
                quantization = metadata.quantization,
                modelFormat = ModelFormat.GGUF,
                architecture = gguf.architecture ?: metadata.compatibility.supportedArchitecture,
                managedRelativePath = relativePath,
                fileSizeBytes = actualSize,
                sha256Hash = calculatedSha256,
                checksumProvenance = provenance,
                publisher = metadata.publisher,
                licenseName = metadata.license.name,
                licenseUrl = metadata.license.url,
                sourceType = InstalledSourceType.CATALOG_DOWNLOAD,
                sourceDisplayName = downloadUrl,
                installedAtMillis = now,
                lastUsedAtMillis = null,
                lastVerifiedAtMillis = now,
                verificationStatus = verificationStatus,
                compatibilityStatus = metadata.compatibility.status,
                ggufVersion = gguf.ggufVersion,
                recommendedContextLength = metadata.compatibility.defaultContextLength,
                recommendedThreads = metadata.compatibility.recommendedThreadCount,
                expectedPeakRamBytes = metadata.compatibility.expectedPeakRamBytes
            )
            localDataSource.upsertInstalledModel(record)
            updateState(modelId, ModelDownloadState.Completed(modelId))
        } catch (_: CancellationException) {
            handleCancelledOrPaused(modelId, partFile, metadata.approximateSizeBytes)
        } catch (t: Throwable) {
            val savedBytes = if (partFile.exists()) partFile.length() else 0L
            updateState(
                modelId,
                ModelDownloadState.Failed(
                    reason = t.message ?: "Download failed unexpectedly.",
                    canRetry = true,
                    partialBytesAvailable = savedBytes
                )
            )
        } finally {
            activeJobs.remove(modelId)
            serviceController.onDownloadFinished(modelId, activeJobs.size)
        }
    }

    private enum class StreamOutcome { Completed, Stopped }

    private suspend fun streamFromServer(
        metadata: ModelMetadata,
        downloadUrl: String,
        partFile: File,
        initialOffset: Long
    ): StreamOutcome {
        val modelId = metadata.id
        var offset = initialOffset
        var connection = openConnectionFollowingRedirects(downloadUrl, offset)
        try {
            var code = connection.responseCode
            if (code == 416 && offset > 0L) {
                if (offset == metadata.approximateSizeBytes) {
                    return StreamOutcome.Completed
                }
                // Stale or mismatched range -> restart cleanly from zero.
                connection.disconnect()
                storageDataSource.discardTempFile(partFile)
                offset = 0L
                connection = openConnectionFollowingRedirects(downloadUrl, 0L)
                code = connection.responseCode
            }

            if (code !in 200..299) {
                throw IOException("Server returned HTTP $code")
            }

            val isResume = code == HttpURLConnection.HTTP_PARTIAL && offset > 0L
            if (!isResume && offset > 0L) {
                // Server ignored Range and sent full 200 OK from byte 0.
                offset = 0L
            }

            val contentLen = connection.contentLengthLong
            val totalBytes = when {
                isResume && contentLen > 0L -> offset + contentLen
                contentLen > 0L -> contentLen
                else -> metadata.approximateSizeBytes
            }

            var downloaded = offset
            val startTimeMs = clockMillis()
            var lastPolicyCheckMs = startTimeMs
            var lastUiEmitMs = 0L
            val buffer = ByteArray(STREAM_BUFFER_BYTES)

            connection.inputStream.use { input ->
                FileOutputStream(partFile, isResume).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (pauseFlags[modelId]?.get() == true || cancelFlags[modelId]?.get() == true) {
                            handleCancelledOrPaused(modelId, partFile, totalBytes)
                            return StreamOutcome.Stopped
                        }

                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val nowMs = clockMillis()
                        if (nowMs - lastPolicyCheckMs >= POLICY_CHECK_INTERVAL_MS) {
                            lastPolicyCheckMs = nowMs
                            val net = networkPolicyChecker.currentStatus()
                            if (preferencesDataSource.getPreferences().wifiOnlyDownloads && !net.isUnmeteredWifi) {
                                output.fd.sync()
                                updateState(
                                    modelId,
                                    ModelDownloadState.Paused(
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        reason = "Paused: Wi-Fi connection lost"
                                    )
                                )
                                return StreamOutcome.Stopped
                            }
                        }

                        if (nowMs - lastUiEmitMs >= UI_EMIT_INTERVAL_MS || downloaded == totalBytes) {
                            lastUiEmitMs = nowMs
                            val elapsedMs = (nowMs - startTimeMs).coerceAtLeast(1L)
                            val sessionBytes = (downloaded - offset).coerceAtLeast(0L)
                            val speedBps = if (elapsedMs >= 400L && sessionBytes > 0L) {
                                (sessionBytes * 1000L) / elapsedMs
                            } else null
                            val etaSec = if (speedBps != null && speedBps > 0L && totalBytes > downloaded) {
                                (totalBytes - downloaded) / speedBps
                            } else null

                            updateState(
                                modelId,
                                ModelDownloadState.Downloading(
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = speedBps,
                                    etaSeconds = etaSec
                                )
                            )
                            val pct = if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100) else -1
                            serviceController.onDownloadProgress(modelId, metadata.displayName, pct)
                        }
                    }
                    output.fd.sync()
                }
            }
            return StreamOutcome.Completed
        } finally {
            connection.disconnect()
        }
    }

    private fun handleCancelledOrPaused(modelId: String, partFile: File, totalBytes: Long) {
        if (cancelFlags[modelId]?.get() == true) {
            storageDataSource.discardTempFile(partFile)
            updateState(modelId, ModelDownloadState.Cancelled)
        } else if (pauseFlags[modelId]?.get() == true) {
            val saved = if (partFile.exists()) partFile.length() else 0L
            updateState(
                modelId,
                ModelDownloadState.Paused(
                    downloadedBytes = saved,
                    totalBytes = totalBytes,
                    reason = "Paused by user"
                )
            )
        }
    }

    private fun openConnectionFollowingRedirects(
        startUrl: String,
        offsetBytes: Long
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            if (!isAllowedDownloadUrl(currentUrl)) {
                throw IOException("Blocked redirect to non-HTTPS URL: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "TEJAS-Android-ModelManager/1.0")
                if (offsetBytes > 0L) {
                    setRequestProperty("Range", "bytes=$offsetBytes-")
                }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header (HTTP $code)")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many HTTP redirects while downloading model.")
    }

    private fun isAllowedDownloadUrl(url: String): Boolean {
        val parsed = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        if (scheme == "https") return true
        if (allowLoopbackHttpForTesting && scheme == "http") {
            val host = parsed.host?.lowercase()
            return host == "127.0.0.1" || host == "localhost"
        }
        return false
    }

    private fun lookupModel(modelId: String): ModelMetadata? =
        customCatalogLookup?.invoke(modelId) ?: catalogDataSource.findById(modelId)

    private fun updateState(modelId: String, state: ModelDownloadState) {
        _downloads.update { current -> current + (modelId to state) }
    }

    companion object {
        private const val MAX_REDIRECTS = 8
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val STREAM_BUFFER_BYTES = 128 * 1024
        private const val POLICY_CHECK_INTERVAL_MS = 1_000L
        private const val UI_EMIT_INTERVAL_MS = 200L
    }
}


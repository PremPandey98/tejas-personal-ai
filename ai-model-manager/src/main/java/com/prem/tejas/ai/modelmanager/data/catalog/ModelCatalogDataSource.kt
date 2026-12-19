package com.prem.tejas.ai.modelmanager.data.catalog

import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibility
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelLicense
import com.prem.tejas.ai.modelmanager.domain.model.ModelMetadata
import com.prem.tejas.ai.modelmanager.domain.model.ModelSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Curated offline-first catalog of local GGUF models verified for TEJAS on Android ARM64.
 * Every entry records verified source URLs, licenses, architectures, and Task 5.1 evidence limits.
 */
@Singleton
class ModelCatalogDataSource @Inject constructor() {

    fun observeCatalog(): Flow<List<ModelMetadata>> = flowOf(getCatalog())

    fun getCatalog(): List<ModelMetadata> = DEFAULT_CATALOG

    fun findById(modelId: String): ModelMetadata? = DEFAULT_CATALOG.firstOrNull { it.id == modelId }

    fun validateCatalog(entries: List<ModelMetadata> = getCatalog()): List<String> {
        val issues = mutableListOf<String>()
        val ids = mutableSetOf<String>()
        var defaultCount = 0

        entries.forEach { entry ->
            if (entry.id.isBlank() || !ids.add(entry.id)) {
                issues += "Duplicate or blank catalog model ID: ${entry.id}"
            }
            if (entry.displayName.isBlank()) {
                issues += "${entry.id}: blank displayName"
            }
            if (entry.approximateSizeBytes <= 0L) {
                issues += "${entry.id}: invalid approximateSizeBytes"
            }
            if (entry.isRecommendedDefault) {
                defaultCount++
            }
            if (entry.license.name.isBlank()) {
                issues += "${entry.id}: blank license name"
            }
            when (val source = entry.source) {
                is ModelSource.CatalogDownload -> {
                    if (!source.downloadUrl.startsWith("https://")) {
                        issues += "${entry.id}: download URL must use HTTPS"
                    }
                    if (!source.repositoryUrl.startsWith("https://")) {
                        issues += "${entry.id}: repository URL must use HTTPS"
                    }
                }
                is ModelSource.ManualImport -> Unit
            }
            val sha = entry.expectedSha256
            if (sha != null && (sha.length != 64 || !sha.all { it in '0'..'9' || it in 'a'..'f' })) {
                issues += "${entry.id}: invalid SHA-256 hex format"
            }
        }
        if (defaultCount > 1) {
            issues += "At most one catalog entry may be marked isRecommendedDefault"
        }
        return issues
    }

    companion object {
        const val QWEN_2_5_1_5B_ID = "qwen2_5_1_5b_instruct_q4_k_m"
        const val LLAMA_3_2_1B_ID = "llama_3_2_1b_instruct_q4_k_m"

        val DEFAULT_CATALOG: List<ModelMetadata> = listOf(
            ModelMetadata(
                id = QWEN_2_5_1_5B_ID,
                displayName = "Qwen2.5 1.5B Instruct",
                family = "Qwen2.5",
                parameterSize = "1.54B",
                quantization = "Q4_K_M",
                format = ModelFormat.GGUF,
                fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
                approximateSizeBytes = 1_117_320_736L,
                expectedSha256 = "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",
                checksumProvenance = ChecksumProvenance.PUBLISHER_VERIFIED,
                publisher = "Qwen (Alibaba Cloud)",
                license = ModelLicense(
                    name = "Apache-2.0",
                    url = "https://www.apache.org/licenses/LICENSE-2.0",
                    notes = "Official Apache-2.0 licensed Qwen2.5 1.5B GGUF distribution."
                ),
                source = ModelSource.CatalogDownload(
                    downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
                    repositoryUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF"
                ),
                compatibility = ModelCompatibility(
                    status = ModelCompatibilityStatus.VERIFIED_RECOMMENDED,
                    supportedArchitecture = "qwen2",
                    requiredRuntime = "llama.cpp CPU (ARM64, 4 threads, KleidiAI)",
                    defaultContextLength = 2048,
                    maxVerifiedContextLength = 4096,
                    nativeMaxContextLength = 32768,
                    recommendedThreadCount = 4,
                    expectedPeakRamBytes = 2_233_000_000L,
                    minRequiredFreeRamBytes = 2_400_000_000L,
                    notes = "Recommended TEJAS baseline from Task 5.1/5.2 on Snapdragon 8+ Gen 1 (~2.23 GB peak RSS, 2048 default context)."
                ),
                isRecommendedDefault = true
            ),
            ModelMetadata(
                id = LLAMA_3_2_1B_ID,
                displayName = "Llama 3.2 1B Instruct",
                family = "Llama 3.2",
                parameterSize = "1.24B",
                quantization = "Q4_K_M",
                format = ModelFormat.GGUF,
                fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                approximateSizeBytes = 807_694_464L,
                expectedSha256 = "6f85a640a97cf2bf5b8e764087b1e83da0fdb51d7c9fab7d0fece9385611df83",
                checksumProvenance = ChecksumProvenance.PUBLISHER_VERIFIED,
                publisher = "bartowski (Meta Llama 3.2 base)",
                license = ModelLicense(
                    name = "Llama 3.2 Community License",
                    url = "https://huggingface.co/meta-llama/Llama-3.2-1B-Instruct/blob/main/LICENSE.txt",
                    notes = "Optional secondary model; subject to Llama 3.2 Community License terms."
                ),
                source = ModelSource.CatalogDownload(
                    downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                    repositoryUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF"
                ),
                compatibility = ModelCompatibility(
                    status = ModelCompatibilityStatus.OPTIONAL_PARTIAL_VERIFICATION,
                    supportedArchitecture = "llama",
                    requiredRuntime = "llama.cpp CPU (ARM64, 4 threads, KleidiAI)",
                    defaultContextLength = 2048,
                    maxVerifiedContextLength = 2048,
                    nativeMaxContextLength = 131072,
                    recommendedThreadCount = 4,
                    expectedPeakRamBytes = 1_610_000_000L,
                    minRequiredFreeRamBytes = 2_000_000_000L,
                    notes = "Optional lightweight model. Task 5.1 benchmark was partial and thermally affected; use Qwen2.5 1.5B for primary workloads."
                ),
                isRecommendedDefault = false
            )
        )
    }
}


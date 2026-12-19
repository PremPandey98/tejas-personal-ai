package com.prem.tejas.data.repository

import com.prem.tejas.ai.modelmanager.data.local.ModelMetadataLocalDataSource
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.InstalledSourceType
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.data.local.dao.AiModelDao
import com.prem.tejas.data.local.entity.AiModelEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomModelMetadataLocalDataSource @Inject constructor(
    private val aiModelDao: AiModelDao
) : ModelMetadataLocalDataSource {

    override fun observeInstalledModels(): Flow<List<InstalledModelRecord>> =
        aiModelDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getAllInstalledModels(): List<InstalledModelRecord> =
        aiModelDao.getAll().map { it.toDomain() }

    override suspend fun getInstalledModelById(modelId: String): InstalledModelRecord? =
        aiModelDao.getById(modelId)?.toDomain()

    override suspend fun findBySha256(sha256Hash: String): InstalledModelRecord? =
        aiModelDao.getBySha256(sha256Hash.lowercase())?.toDomain()

    override suspend fun upsertInstalledModel(record: InstalledModelRecord) {
        aiModelDao.upsert(record.toEntity())
    }

    override suspend fun deleteInstalledModel(modelId: String): Int =
        aiModelDao.deleteById(modelId)

    override suspend fun updateLastUsed(modelId: String, timestampMillis: Long) {
        aiModelDao.updateLastUsed(modelId, timestampMillis)
    }

    override suspend fun updateVerification(
        modelId: String,
        status: ModelVerificationStatus,
        provenance: ChecksumProvenance,
        verifiedAtMillis: Long
    ) {
        aiModelDao.updateVerification(
            modelId = modelId,
            status = status.name,
            provenance = provenance.name,
            verifiedAtMillis = verifiedAtMillis
        )
    }

    private fun AiModelEntity.toDomain(): InstalledModelRecord = InstalledModelRecord(
        modelId = modelId,
        catalogId = catalogId,
        displayName = displayName,
        family = family,
        parameterSize = parameterSize,
        quantization = quantization,
        modelFormat = runCatching { ModelFormat.valueOf(modelFormat) }.getOrDefault(ModelFormat.GGUF),
        architecture = architecture,
        managedRelativePath = managedRelativePath,
        fileSizeBytes = fileSizeBytes,
        sha256Hash = sha256Hash,
        checksumProvenance = runCatching { ChecksumProvenance.valueOf(checksumProvenance) }
            .getOrDefault(ChecksumProvenance.LOCALLY_CALCULATED),
        publisher = publisher,
        licenseName = licenseName,
        licenseUrl = licenseUrl,
        sourceType = runCatching { InstalledSourceType.valueOf(sourceType) }
            .getOrDefault(InstalledSourceType.MANUAL_IMPORT),
        sourceDisplayName = sourceDisplayName,
        installedAtMillis = installedAtMillis,
        lastUsedAtMillis = lastUsedAtMillis,
        lastVerifiedAtMillis = lastVerifiedAtMillis,
        verificationStatus = runCatching { ModelVerificationStatus.valueOf(verificationStatus) }
            .getOrDefault(ModelVerificationStatus.VERIFIED_LOCAL_SHA256),
        compatibilityStatus = runCatching { ModelCompatibilityStatus.valueOf(compatibilityStatus) }
            .getOrDefault(ModelCompatibilityStatus.MANUALLY_IMPORTED_COMPATIBLE),
        ggufVersion = ggufVersion,
        recommendedContextLength = recommendedContextLength,
        recommendedThreads = recommendedThreads,
        expectedPeakRamBytes = estimatedPeakRamBytes
    )

    private fun InstalledModelRecord.toEntity(): AiModelEntity = AiModelEntity(
        modelId = modelId,
        catalogId = catalogId,
        displayName = displayName,
        family = family,
        parameterSize = parameterSize,
        quantization = quantization,
        modelFormat = modelFormat.name,
        architecture = architecture,
        managedRelativePath = managedRelativePath,
        fileSizeBytes = fileSizeBytes,
        sha256Hash = sha256Hash.lowercase(),
        checksumProvenance = checksumProvenance.name,
        publisher = publisher,
        licenseName = licenseName,
        licenseUrl = licenseUrl,
        sourceType = sourceType.name,
        sourceDisplayName = sourceDisplayName,
        installedAtMillis = installedAtMillis,
        lastUsedAtMillis = lastUsedAtMillis,
        lastVerifiedAtMillis = lastVerifiedAtMillis,
        verificationStatus = verificationStatus.name,
        compatibilityStatus = compatibilityStatus.name,
        ggufVersion = ggufVersion,
        recommendedContextLength = recommendedContextLength,
        recommendedThreads = recommendedThreads,
        estimatedPeakRamBytes = expectedPeakRamBytes
    )
}


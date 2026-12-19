package com.prem.tejas.ai.modelmanager.data.local

import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.ModelManagerPreferences
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import kotlinx.coroutines.flow.Flow

/**
 * Local persistence abstraction for installed AI model metadata.
 * Implemented by Room inside the application database layer so Room migrations
 * remain unified in [TejasDatabase].
 */
interface ModelMetadataLocalDataSource {
    fun observeInstalledModels(): Flow<List<InstalledModelRecord>>
    suspend fun getAllInstalledModels(): List<InstalledModelRecord>
    suspend fun getInstalledModelById(modelId: String): InstalledModelRecord?
    suspend fun findBySha256(sha256Hash: String): InstalledModelRecord?
    suspend fun upsertInstalledModel(record: InstalledModelRecord)
    suspend fun deleteInstalledModel(modelId: String): Int
    suspend fun updateLastUsed(modelId: String, timestampMillis: Long)
    suspend fun updateVerification(
        modelId: String,
        status: ModelVerificationStatus,
        provenance: ChecksumProvenance,
        verifiedAtMillis: Long
    )
}

interface ModelPreferencesDataSource {
    fun observePreferences(): Flow<ModelManagerPreferences>
    fun getPreferences(): ModelManagerPreferences
    suspend fun setDefaultModelId(modelId: String?)
    suspend fun setPreferredActiveModelId(modelId: String?)
    suspend fun setWifiOnlyDownloads(enabled: Boolean)
}


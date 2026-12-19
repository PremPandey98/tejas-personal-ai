package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prem.tejas.data.local.entity.AiModelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AiModelDao {

    @Query("SELECT * FROM ai_models ORDER BY installed_at_millis DESC")
    fun observeAll(): Flow<List<AiModelEntity>>

    @Query("SELECT * FROM ai_models ORDER BY installed_at_millis DESC")
    suspend fun getAll(): List<AiModelEntity>

    @Query("SELECT * FROM ai_models WHERE model_id = :modelId LIMIT 1")
    suspend fun getById(modelId: String): AiModelEntity?

    @Query("SELECT * FROM ai_models WHERE sha256_hash = :sha256Hash LIMIT 1")
    suspend fun getBySha256(sha256Hash: String): AiModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AiModelEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStrict(entity: AiModelEntity)

    @Query("DELETE FROM ai_models WHERE model_id = :modelId")
    suspend fun deleteById(modelId: String): Int

    @Query("UPDATE ai_models SET last_used_at_millis = :timestampMillis WHERE model_id = :modelId")
    suspend fun updateLastUsed(modelId: String, timestampMillis: Long)

    @Query(
        """
        UPDATE ai_models
        SET verification_status = :status,
            checksum_provenance = :provenance,
            last_verified_at_millis = :verifiedAtMillis
        WHERE model_id = :modelId
        """
    )
    suspend fun updateVerification(
        modelId: String,
        status: String,
        provenance: String,
        verifiedAtMillis: Long
    )
}


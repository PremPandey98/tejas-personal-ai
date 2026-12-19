package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_models",
    indices = [
        Index(value = ["sha256_hash"], unique = true),
        Index(value = ["installed_at_millis"])
    ]
)
data class AiModelEntity(
    @PrimaryKey
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "catalog_id")
    val catalogId: String?,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    val family: String,
    @ColumnInfo(name = "parameter_size")
    val parameterSize: String,
    val quantization: String,
    @ColumnInfo(name = "model_format")
    val modelFormat: String,
    val architecture: String,
    @ColumnInfo(name = "managed_relative_path")
    val managedRelativePath: String,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "sha256_hash")
    val sha256Hash: String,
    @ColumnInfo(name = "checksum_provenance")
    val checksumProvenance: String,
    val publisher: String,
    @ColumnInfo(name = "license_name")
    val licenseName: String,
    @ColumnInfo(name = "license_url")
    val licenseUrl: String?,
    @ColumnInfo(name = "source_type")
    val sourceType: String,
    @ColumnInfo(name = "source_display_name")
    val sourceDisplayName: String?,
    @ColumnInfo(name = "installed_at_millis")
    val installedAtMillis: Long,
    @ColumnInfo(name = "last_used_at_millis")
    val lastUsedAtMillis: Long?,
    @ColumnInfo(name = "last_verified_at_millis")
    val lastVerifiedAtMillis: Long,
    @ColumnInfo(name = "verification_status")
    val verificationStatus: String,
    @ColumnInfo(name = "compatibility_status")
    val compatibilityStatus: String,
    @ColumnInfo(name = "gguf_version")
    val ggufVersion: Int,
    @ColumnInfo(name = "recommended_context_length")
    val recommendedContextLength: Int,
    @ColumnInfo(name = "recommended_threads")
    val recommendedThreads: Int,
    @ColumnInfo(name = "estimated_peak_ram_bytes")
    val estimatedPeakRamBytes: Long
)


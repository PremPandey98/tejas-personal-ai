package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.DocumentCategory

@Entity(
    tableName = "documents",
    indices = [
        Index(value = ["sha256_hash"], unique = true),
        Index(value = ["category"]),
        Index(value = ["imported_at_millis"])
    ]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    @ColumnInfo(name = "original_file_name")
    val originalFileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "file_extension")
    val fileExtension: String,
    val category: DocumentCategory,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "sha256_hash")
    val sha256Hash: String,
    @ColumnInfo(name = "local_file_path")
    val localFilePath: String,
    @ColumnInfo(name = "source_display_name")
    val sourceDisplayName: String?,
    @ColumnInfo(name = "imported_at_millis")
    val importedAtMillis: Long,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long,
    @ColumnInfo(name = "is_file_missing")
    val isFileMissing: Boolean = false
)


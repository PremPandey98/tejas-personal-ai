package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.OcrStatus

@Entity(
    tableName = "document_ocr_status",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["status"])
    ]
)
data class DocumentOcrStatusEntity(
    @PrimaryKey
    @ColumnInfo(name = "document_id")
    val documentId: Long,
    val status: OcrStatus,
    @ColumnInfo(name = "current_page")
    val currentPage: Int,
    @ColumnInfo(name = "total_pages")
    val totalPages: Int,
    @ColumnInfo(name = "processed_pages")
    val processedPages: Int,
    @ColumnInfo(name = "error_message")
    val errorMessage: String?,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long,
    @ColumnInfo(name = "engine_version")
    val engineVersion: String
)

@Entity(
    tableName = "document_ocr_pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["document_id", "page_number"], unique = true),
        Index(value = ["document_id"])
    ]
)
data class DocumentOcrPageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "document_id")
    val documentId: Long,
    @ColumnInfo(name = "page_number")
    val pageNumber: Int,
    @ColumnInfo(name = "recognized_text")
    val recognizedText: String,
    @ColumnInfo(name = "processed_at_millis")
    val processedAtMillis: Long,
    @ColumnInfo(name = "engine_version")
    val engineVersion: String
)


package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4

@Fts4(contentEntity = DocumentOcrPageEntity::class)
@Entity(tableName = "document_ocr_pages_fts")
data class DocumentOcrPageFtsEntity(
    @ColumnInfo(name = "recognized_text")
    val recognizedText: String
)


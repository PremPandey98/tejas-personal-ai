package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.NoteCategory

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["is_trashed", "is_archived", "is_pinned", "updated_at_millis"]),
        Index(value = ["category"]),
        Index(value = ["created_at_millis"])
    ]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val content: String,
    val category: NoteCategory,
    val tags: String,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean,
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean,
    @ColumnInfo(name = "is_trashed")
    val isTrashed: Boolean,
    @ColumnInfo(name = "trashed_at_millis")
    val trashedAtMillis: Long?,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long
)


package com.prem.tejas.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Note(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val category: NoteCategory = NoteCategory.PERSONAL,
    val tags: List<String> = emptyList(),
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)


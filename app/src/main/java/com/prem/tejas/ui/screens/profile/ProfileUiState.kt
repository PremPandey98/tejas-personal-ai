package com.prem.tejas.ui.screens.profile

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft

@Immutable
data class ProfileUiState(
    val isLoading: Boolean = true,
    val profile: UserProfile = UserProfile(),
    val isEditing: Boolean = false,
    val isSaving: Boolean = false,
    val isPhotoProcessing: Boolean = false,
    val draft: UserProfileDraft = UserProfileDraft(),
    val fieldErrors: Map<ProfileField, String> = emptyMap(),
    val errorMessage: String? = null,
    val showDeleteConfirmDialog: Boolean = false,
    val memorySearchQuery: String = "",
    val selectedMemoryCategory: MemoryCategory? = null,
    val showClearAllMemoriesDialog: Boolean = false
) {
    val hasUnsavedChanges: Boolean
        get() = isEditing && draft != UserProfileDraft.fromProfile(profile)

    val filteredMemoryItems: List<ProfileMemoryItem>
        get() {
            val query = memorySearchQuery.trim().lowercase()
            return profile.memoryState.items.filter { item ->
                val matchesCategory = selectedMemoryCategory == null || item.category == selectedMemoryCategory
                val matchesQuery = query.isEmpty() ||
                    item.title.lowercase().contains(query) ||
                    item.content.lowercase().contains(query) ||
                    item.category.label.lowercase().contains(query)
                matchesCategory && matchesQuery
            }
        }
}


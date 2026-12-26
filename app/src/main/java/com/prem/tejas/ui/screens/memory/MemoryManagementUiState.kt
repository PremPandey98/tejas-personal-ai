package com.prem.tejas.ui.screens.memory

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileMemoryItem

@Immutable
data class MemoryManagementUiState(
    val isLoading: Boolean = true,
    val isMemoryEnabled: Boolean = true,
    val isAutoExtractEnabled: Boolean = false,
    val approvedMemories: List<ProfileMemoryItem> = emptyList(),
    val pendingSuggestions: List<ProfileMemoryItem> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: MemoryCategory? = null,
    val errorMessage: String? = null,
    val isBusy: Boolean = false
) {
    val approvedCount: Int get() = approvedMemories.size
    val pendingCount: Int get() = pendingSuggestions.size

    val filteredApprovedMemories: List<ProfileMemoryItem>
        get() {
            val q = searchQuery.trim()
            return approvedMemories.filter { item ->
                val matchesCategory = selectedCategory == null || item.category == selectedCategory
                val matchesQuery = q.isEmpty() ||
                    item.title.contains(q, ignoreCase = true) ||
                    item.content.contains(q, ignoreCase = true) ||
                    item.tags?.contains(q, ignoreCase = true) == true
                matchesCategory && matchesQuery
            }
        }
}

sealed interface MemoryManagementEvent {
    data class ShowMessage(val message: String) : MemoryManagementEvent
}


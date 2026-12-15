package com.prem.tejas.domain.model

enum class MemoryCategory(
    val label: String,
    val description: String
) {
    PERSONAL_CONTEXT(
        label = "Personal Context",
        description = "Background details you choose to remember"
    ),
    PREFERENCES(
        label = "Preferences",
        description = "Personal defaults, routines, or preferences"
    ),
    RELATIONSHIPS(
        label = "Relationships",
        description = "Important people or roles in your life"
    ),
    IMPORTANT_DATES(
        label = "Important Dates",
        description = "Milestones, anniversaries, or key dates"
    ),
    CUSTOM(
        label = "Other Notes",
        description = "General personal memory notes"
    )
}

data class ProfileMemoryItem(
    val id: Long = 0L,
    val category: MemoryCategory,
    val title: String,
    val content: String,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

data class MemoryPrivacyState(
    val isMemoryEnabled: Boolean = true,
    val items: List<ProfileMemoryItem> = emptyList()
) {
    val count: Int get() = items.size
    val isEmpty: Boolean get() = items.isEmpty()
}


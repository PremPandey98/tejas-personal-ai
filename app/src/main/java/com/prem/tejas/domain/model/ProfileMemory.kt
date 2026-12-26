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

enum class MemoryApprovalStatus(val label: String) {
    PENDING_REVIEW("Pending Review"),
    APPROVED("Approved"),
    REJECTED("Rejected")
}

enum class MemorySourceType(val label: String) {
    MANUAL("Added manually"),
    EXPLICIT_CHAT_COMMAND("Saved from chat request"),
    CONVERSATION_SUGGESTION("Suggested from conversation")
}

data class ProfileMemoryItem(
    val id: Long = 0L,
    val category: MemoryCategory,
    val title: String,
    val content: String,
    val approvalStatus: MemoryApprovalStatus = MemoryApprovalStatus.APPROVED,
    val sourceType: MemorySourceType = MemorySourceType.MANUAL,
    val sourceConversationId: Long? = null,
    val sourceMessageId: Long? = null,
    val confidence: Float = 1.0f,
    val tags: String? = null,
    val expiresAtMillis: Long? = null,
    val supersededById: Long? = null,
    val lastUsedAtMillis: Long? = null,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

data class MemoryPrivacyState(
    val isMemoryEnabled: Boolean = true,
    val isAutoExtractEnabled: Boolean = false,
    val items: List<ProfileMemoryItem> = emptyList()
) {
    val count: Int get() = items.size
    val isEmpty: Boolean get() = items.isEmpty()
}


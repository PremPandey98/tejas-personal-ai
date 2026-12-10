package com.prem.tejas.domain.model

enum class GoalCategory {
    CAREER,
    HEALTH,
    FINANCE,
    LEARNING,
    PERSONAL,
    OTHER
}

enum class GoalStatus {
    ACTIVE,
    COMPLETED,
    PAUSED
}

enum class GoalProgressMode {
    MILESTONE,
    MANUAL
}

data class Goal(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val category: GoalCategory = GoalCategory.PERSONAL,
    val status: GoalStatus = GoalStatus.ACTIVE,
    val progressMode: GoalProgressMode = GoalProgressMode.MILESTONE,
    val manualProgress: Int = 0,
    val startEpochDay: Long,
    val targetEpochDay: Long? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class GoalMilestone(
    val id: Long = 0L,
    val goalId: Long,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0,
    val completedAtMillis: Long? = null
)

data class GoalWithMilestones(
    val goal: Goal,
    val milestones: List<GoalMilestone>
)


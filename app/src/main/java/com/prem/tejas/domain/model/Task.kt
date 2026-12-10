package com.prem.tejas.domain.model

enum class TaskPriority {
    LOW,
    MEDIUM,
    HIGH
}

data class Task(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val isCompleted: Boolean = false,
    val dueAtMillis: Long? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)


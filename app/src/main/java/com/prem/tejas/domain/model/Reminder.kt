package com.prem.tejas.domain.model

enum class ReminderRepeatRule {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY
}

data class Reminder(
    val id: Long = 0L,
    val title: String,
    val notes: String = "",
    val triggerAtMillis: Long,
    val isCompleted: Boolean = false,
    val repeatRule: ReminderRepeatRule = ReminderRepeatRule.NONE,
    val createdAtMillis: Long
)


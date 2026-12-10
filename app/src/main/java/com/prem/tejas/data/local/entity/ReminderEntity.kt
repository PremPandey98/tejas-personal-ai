package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.ReminderRepeatRule

@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["trigger_at_millis"]),
        Index(value = ["is_completed"])
    ]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val notes: String = "",
    @ColumnInfo(name = "trigger_at_millis")
    val triggerAtMillis: Long,
    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean = false,
    @ColumnInfo(name = "repeat_rule")
    val repeatRule: ReminderRepeatRule = ReminderRepeatRule.NONE,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long
)


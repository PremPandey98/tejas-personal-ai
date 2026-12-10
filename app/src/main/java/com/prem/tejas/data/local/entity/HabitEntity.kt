package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleType

@Entity(
    tableName = "habits",
    indices = [
        Index(value = ["is_archived"]),
        Index(value = ["category"])
    ]
)
data class HabitEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val category: HabitCategory = HabitCategory.HEALTH,
    @ColumnInfo(name = "schedule_type")
    val scheduleType: HabitScheduleType = HabitScheduleType.DAILY,
    @ColumnInfo(name = "weekday_mask")
    val weekdayMask: Int = HabitSchedule.ALL_DAYS_MASK,
    @ColumnInfo(name = "daily_target")
    val dailyTarget: Int = 1,
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean = false,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long
)


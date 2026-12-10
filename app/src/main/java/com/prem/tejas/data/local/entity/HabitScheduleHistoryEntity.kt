package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.HabitScheduleType

@Entity(
    tableName = "habit_schedule_history",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["habit_id", "effective_from_epoch_day"])
    ]
)
data class HabitScheduleHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "habit_id")
    val habitId: Long,
    @ColumnInfo(name = "schedule_type")
    val scheduleType: HabitScheduleType,
    @ColumnInfo(name = "weekday_mask")
    val weekdayMask: Int,
    @ColumnInfo(name = "daily_target")
    val dailyTarget: Int,
    @ColumnInfo(name = "effective_from_epoch_day")
    val effectiveFromEpochDay: Long,
    @ColumnInfo(name = "recorded_at_millis")
    val recordedAtMillis: Long
)


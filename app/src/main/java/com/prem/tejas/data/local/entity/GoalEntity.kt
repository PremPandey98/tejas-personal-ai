package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus

@Entity(
    tableName = "goals",
    indices = [
        Index(value = ["status"]),
        Index(value = ["target_epoch_day"])
    ]
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val category: GoalCategory = GoalCategory.PERSONAL,
    val status: GoalStatus = GoalStatus.ACTIVE,
    @ColumnInfo(name = "progress_mode")
    val progressMode: GoalProgressMode = GoalProgressMode.MILESTONE,
    @ColumnInfo(name = "manual_progress")
    val manualProgress: Int = 0,
    @ColumnInfo(name = "start_epoch_day")
    val startEpochDay: Long,
    @ColumnInfo(name = "target_epoch_day")
    val targetEpochDay: Long? = null,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long
)


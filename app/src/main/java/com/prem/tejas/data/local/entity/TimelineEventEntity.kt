package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.TimelineCategory

@Entity(
    tableName = "timeline_events",
    indices = [
        Index(value = ["occurred_at_millis"]),
        Index(value = ["category"])
    ]
)
data class TimelineEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val description: String,
    val category: TimelineCategory = TimelineCategory.SYSTEM,
    @ColumnInfo(name = "occurred_at_millis")
    val occurredAtMillis: Long
)


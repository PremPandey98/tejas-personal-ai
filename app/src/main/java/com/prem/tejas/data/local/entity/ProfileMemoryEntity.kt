package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.UserProfile

@Entity(
    tableName = "profile_memories",
    foreignKeys = [
        ForeignKey(
            entity = UserProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(
            value = ["profile_id", "category", "normalized_title"],
            unique = true
        ),
        Index(value = ["profile_id", "category"]),
        Index(value = ["profile_id", "updated_at_millis"])
    ]
)
data class ProfileMemoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "profile_id")
    val profileId: Long = UserProfile.SINGLE_PROFILE_ID,
    val category: MemoryCategory,
    val title: String,
    @ColumnInfo(name = "normalized_title")
    val normalizedTitle: String,
    val content: String,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long = 0L,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long = 0L
)


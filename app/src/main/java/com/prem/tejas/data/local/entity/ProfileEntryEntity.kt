package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.UserProfile

@Entity(
    tableName = "profile_entries",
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
            value = ["profile_id", "category", "normalized_value"],
            unique = true
        ),
        Index(value = ["profile_id", "category"])
    ]
)
data class ProfileEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "profile_id")
    val profileId: Long = UserProfile.SINGLE_PROFILE_ID,
    val category: ProfileEntryCategory,
    val value: String,
    @ColumnInfo(name = "normalized_value")
    val normalizedValue: String,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long = 0L,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long = 0L
)


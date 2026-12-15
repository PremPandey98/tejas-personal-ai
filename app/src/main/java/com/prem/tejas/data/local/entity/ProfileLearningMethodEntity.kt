package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.UserProfile

@Entity(
    tableName = "profile_learning_methods",
    primaryKeys = ["profile_id", "method"],
    foreignKeys = [
        ForeignKey(
            entity = UserProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ProfileLearningMethodEntity(
    @ColumnInfo(name = "profile_id")
    val profileId: Long = UserProfile.SINGLE_PROFILE_ID,
    val method: LearningMethod
)


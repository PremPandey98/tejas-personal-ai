package com.prem.tejas.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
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
        Index(value = ["profile_id", "category", "normalized_title"]),
        Index(value = ["profile_id", "category"]),
        Index(value = ["profile_id", "updated_at_millis"]),
        Index(value = ["profile_id", "approval_status", "expires_at_millis"]),
        Index(value = ["source_conversation_id"])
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
    @ColumnInfo(name = "approval_status", defaultValue = "APPROVED")
    val approvalStatus: MemoryApprovalStatus = MemoryApprovalStatus.APPROVED,
    @ColumnInfo(name = "source_type", defaultValue = "MANUAL")
    val sourceType: MemorySourceType = MemorySourceType.MANUAL,
    @ColumnInfo(name = "source_conversation_id")
    val sourceConversationId: Long? = null,
    @ColumnInfo(name = "source_message_id")
    val sourceMessageId: Long? = null,
    @ColumnInfo(name = "confidence", defaultValue = "1.0")
    val confidence: Float = 1.0f,
    val tags: String? = null,
    @ColumnInfo(name = "expires_at_millis")
    val expiresAtMillis: Long? = null,
    @ColumnInfo(name = "superseded_by_id")
    val supersededById: Long? = null,
    @ColumnInfo(name = "last_used_at_millis")
    val lastUsedAtMillis: Long? = null,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long = 0L,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long = 0L
)


package com.prem.tejas.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prem.tejas.data.local.entity.ConversationEntity
import com.prem.tejas.domain.model.ChatMessageRole
import kotlinx.coroutines.flow.Flow

data class ConversationSummaryRow(
    val id: Long,
    val title: String,
    @ColumnInfo(name = "last_message_preview")
    val lastMessagePreview: String?,
    @ColumnInfo(name = "last_message_role")
    val lastMessageRole: ChatMessageRole?,
    @ColumnInfo(name = "message_count")
    val messageCount: Int,
    @ColumnInfo(name = "model_id")
    val modelId: String?,
    @ColumnInfo(name = "model_display_name")
    val modelDisplayName: String?,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long
)

@Dao
interface ConversationDao {

    @Query(
        """
        SELECT
            c.id,
            c.title,
            (
                SELECT m.content
                FROM chat_messages m
                WHERE m.conversation_id = c.id
                ORDER BY m.created_at_millis DESC, m.id DESC
                LIMIT 1
            ) AS last_message_preview,
            (
                SELECT m.role
                FROM chat_messages m
                WHERE m.conversation_id = c.id
                ORDER BY m.created_at_millis DESC, m.id DESC
                LIMIT 1
            ) AS last_message_role,
            (
                SELECT COUNT(*)
                FROM chat_messages m
                WHERE m.conversation_id = c.id
            ) AS message_count,
            c.model_id,
            c.model_display_name,
            c.is_pinned,
            c.created_at_millis,
            c.updated_at_millis
        FROM conversations c
        ORDER BY c.is_pinned DESC, c.updated_at_millis DESC, c.id DESC
        """
    )
    fun observeSummaries(): Flow<List<ConversationSummaryRow>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ConversationEntity): Long

    @Query(
        """
        UPDATE conversations
        SET title = :title,
            updated_at_millis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun updateTitle(id: Long, title: String, updatedAtMillis: Long)

    @Query(
        """
        UPDATE conversations
        SET is_pinned = :isPinned,
            updated_at_millis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long)

    @Query(
        """
        UPDATE conversations
        SET model_id = :modelId,
            model_display_name = :modelDisplayName,
            updated_at_millis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun updateModelSnapshot(
        id: Long,
        modelId: String?,
        modelDisplayName: String?,
        updatedAtMillis: Long
    )

    @Query("UPDATE conversations SET updated_at_millis = :updatedAtMillis WHERE id = :id")
    suspend fun touchUpdatedAt(id: Long, updatedAtMillis: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}


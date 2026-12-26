package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prem.tejas.data.local.entity.ChatMessageEntity
import com.prem.tejas.domain.model.ChatMessageStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE conversation_id = :conversationId
        ORDER BY created_at_millis ASC, id ASC
        """
    )
    fun observeMessages(conversationId: Long): Flow<List<ChatMessageEntity>>

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE conversation_id = :conversationId
        ORDER BY created_at_millis ASC, id ASC
        """
    )
    suspend fun getMessages(conversationId: Long): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ChatMessageEntity): Long

    @Query(
        """
        UPDATE chat_messages
        SET content = :content
        WHERE id = :id AND status = 'STREAMING'
        """
    )
    suspend fun updateStreamingContent(id: Long, content: String): Int

    @Query(
        """
        UPDATE chat_messages
        SET content = :content,
            status = :status,
            error_code = :errorCode,
            error_message = :errorMessage,
            prompt_tokens = :promptTokens,
            generated_tokens = :generatedTokens,
            duration_ms = :durationMs
        WHERE id = :id
        """
    )
    suspend fun finalizeMessage(
        id: Long,
        content: String,
        status: ChatMessageStatus,
        errorCode: String?,
        errorMessage: String?,
        promptTokens: Int?,
        generatedTokens: Int?,
        durationMs: Long?
    ): Int

    @Query(
        """
        UPDATE chat_messages
        SET status = 'INTERRUPTED',
            error_code = :errorCode,
            error_message = :errorMessage
        WHERE status = 'STREAMING'
        """
    )
    suspend fun markStaleStreamingInterrupted(
        errorCode: String,
        errorMessage: String
    ): Int
}


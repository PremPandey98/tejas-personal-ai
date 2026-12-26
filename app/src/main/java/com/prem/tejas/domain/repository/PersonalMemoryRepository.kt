package com.prem.tejas.domain.repository

import com.prem.tejas.domain.memory.MemoryCandidate
import com.prem.tejas.domain.memory.MemoryPersistenceResult
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileMemoryItem
import kotlinx.coroutines.flow.Flow

/**
 * Domain boundary for personal memory intelligence backed by the existing Room v14
 * `profile_memories` table (single source of truth).
 *
 * All writes pass through deterministic validation, sensitive-data guarding, and duplicate checks.
 */
interface PersonalMemoryRepository {
    fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>>
    suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem>
    fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>>
    suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem>

    suspend fun saveManualMemory(
        category: MemoryCategory,
        title: String,
        content: String,
        tags: List<String> = emptyList(),
        expiresAtMillis: Long? = null,
        nowMillis: Long
    ): MemoryPersistenceResult

    /**
     * Saves an explicit user-requested memory (e.g. after spoken/visual confirmation in Phase 5.5.4).
     * Allowed when `memory_enabled = true` even if `memory_auto_extract_enabled = false`.
     */
    suspend fun saveExplicitChatMemory(
        candidate: MemoryCandidate,
        nowMillis: Long
    ): MemoryPersistenceResult

    /**
     * Saves a passive conversation suggestion as `PENDING_REVIEW`.
     * Blocked when either `memory_enabled = false` or `memory_auto_extract_enabled = false`.
     */
    suspend fun savePendingSuggestion(
        candidate: MemoryCandidate,
        nowMillis: Long
    ): MemoryPersistenceResult

    suspend fun approvePendingMemory(
        memoryId: Long,
        nowMillis: Long,
        allowReplaceOnConflict: Boolean = false
    ): MemoryPersistenceResult

    suspend fun rejectPendingMemory(
        memoryId: Long,
        nowMillis: Long
    ): MemoryPersistenceResult

    suspend fun updateMemory(
        memoryId: Long,
        category: MemoryCategory,
        title: String,
        content: String,
        tags: List<String> = emptyList(),
        expiresAtMillis: Long? = null,
        nowMillis: Long
    ): MemoryPersistenceResult

    suspend fun replaceMemory(
        oldMemoryId: Long,
        replacement: MemoryCandidate,
        nowMillis: Long
    ): MemoryPersistenceResult

    suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long)
    suspend fun deleteMemory(memoryId: Long)
    suspend fun clearAllMemories()
    suspend fun handleConversationDeleted(conversationId: Long)
}


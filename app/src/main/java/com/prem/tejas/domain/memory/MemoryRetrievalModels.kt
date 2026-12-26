package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryCategory

/**
 * A single eligible, ranked, token-budgeted approved memory selected for prompt injection.
 *
 * [memoryId] is retained strictly for `last_used_at_millis` tracking and MUST NEVER be
 * rendered into the system prompt.
 */
data class RetrievedMemory(
    val memoryId: Long,
    val category: MemoryCategory,
    val title: String,
    val content: String,
    val score: Double,
    val estimatedTokens: Int
)

/**
 * Bounded output returned by [MemoryRetrievalService].
 */
data class MemoryRetrievalResult(
    val memories: List<RetrievedMemory>,
    val totalEstimatedTokens: Int
) {
    val isEmpty: Boolean get() = memories.isEmpty()

    companion object {
        val EMPTY = MemoryRetrievalResult(emptyList(), 0)
    }
}


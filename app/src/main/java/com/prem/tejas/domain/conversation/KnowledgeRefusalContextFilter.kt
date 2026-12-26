package com.prem.tejas.domain.conversation

import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus

/**
 * Result of inspecting the immediately preceding completed assistant turn when new local
 * knowledge has been successfully retrieved.
 */
data class RefusalFilterResult(
    val history: List<ChatMessage>,
    val excludedMessageId: Long? = null
) {
    val wasFiltered: Boolean get() = excludedMessageId != null
}

/**
 * Pure Kotlin, deterministic generation-context filter preventing small local models
 * (e.g., Qwen2.5 1.5B Instruct) from echoing an immediately preceding false access refusal
 * when fresh local knowledge excerpts have actually been retrieved for the current turn.
 *
 * Guarantees:
 * - Never modifies or deletes persisted conversation history (operates on an in-memory copy).
 * - Only activates when [hasRetrievedKnowledge] is `true`.
 * - Inspects only the single immediately preceding completed `ASSISTANT` message.
 * - Conservative: requires both an explicit refusal/inability cue AND an explicit
 *   personal-document/note/file/storage access cue. Ordinary apologies or unrelated refusals
 *   (weather, internet, stock prices, etc.) are always retained.
 * - Never removes the preceding `USER` message or older useful conversation turns.
 */
object KnowledgeRefusalContextFilter {

    private val REFUSAL_CUE_REGEX = Regex(
        """\b(?:don't\s+have|do\s+not\s+have|cannot|can't|unable\s+to|not\s+able\s+to|lack|no\s+direct\s+access|don't\s+possess)\b"""
    )

    private val PERSONAL_ACCESS_ACTION_REGEX = Regex(
        """\b(?:access|search(?:\s+for|\s+through)?|find|locate|read|open|retrieve|view|browse)\b"""
    )

    private val PERSONAL_SOURCE_REGEX = Regex(
        """\b(?:personal\s+(?:notes?|documents?|docs?|files?|pdfs?|data)|your\s+(?:notes?|documents?|docs?|files?|pdfs?|scanned\s+pdfs?|scanned\s+documents?|device'?s?\s+storage)|scanned\s+pdf|file\s+system|local\s+storage)\b"""
    )

    private val EXCLUDED_UNRELATED_ONLY_REGEX = Regex(
        """\b(?:weather|forecast|stock\s+price|live\s+score|time\s+zone|current\s+time|internet|web)\b"""
    )

    /**
     * Returns `true` only when [assistantContent] clearly states an inability to access,
     * search, or find the user's personal notes, documents, PDFs, or files.
     */
    fun isPersonalAccessRefusal(assistantContent: String): Boolean {
        val normalized = assistantContent
            .lowercase()
            .replace('\u2019', '\'')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.isEmpty()) return false

        val hasRefusal = REFUSAL_CUE_REGEX.containsMatchIn(normalized)
        val hasPersonalSource = PERSONAL_SOURCE_REGEX.containsMatchIn(normalized)
        if (!hasRefusal || !hasPersonalSource) return false

        // Require either an access/search/find action verb OR an explicit "access" phrase.
        val hasAccessAction = PERSONAL_ACCESS_ACTION_REGEX.containsMatchIn(normalized)
        if (!hasAccessAction) return false

        // Guard against purely online/clock-related refusals that mention "your device".
        if (EXCLUDED_UNRELATED_ONLY_REGEX.containsMatchIn(normalized) &&
            !Regex("""\b(?:notes?|pdfs?|documents?|docs?|files?|scanned)\b""").containsMatchIn(normalized)
        ) {
            return false
        }

        return true
    }

    /**
     * If [hasRetrievedKnowledge] is `true` and the immediately preceding completed `ASSISTANT`
     * message is a clear personal-document access refusal, returns a copy of [persistedHistory]
     * omitting only that single `ASSISTANT` message. Otherwise returns [persistedHistory]
     * unchanged.
     */
    fun filterForRetrievedKnowledge(
        persistedHistory: List<ChatMessage>,
        hasRetrievedKnowledge: Boolean
    ): RefusalFilterResult {
        if (!hasRetrievedKnowledge || persistedHistory.isEmpty()) {
            return RefusalFilterResult(history = persistedHistory)
        }

        // Find the last completed USER or ASSISTANT message in chronological order.
        val lastCompletedIndex = persistedHistory.indexOfLast { msg ->
            msg.status == ChatMessageStatus.COMPLETED &&
                (msg.role == ChatMessageRole.USER || msg.role == ChatMessageRole.ASSISTANT) &&
                msg.content.isNotBlank()
        }
        if (lastCompletedIndex < 0) {
            return RefusalFilterResult(history = persistedHistory)
        }

        // Skip a trailing persisted copy of the current USER message, if present.
        val targetIndex = if (persistedHistory[lastCompletedIndex].role == ChatMessageRole.USER) {
            val prev = persistedHistory.subList(0, lastCompletedIndex).indexOfLast { msg ->
                msg.status == ChatMessageStatus.COMPLETED &&
                    (msg.role == ChatMessageRole.USER || msg.role == ChatMessageRole.ASSISTANT) &&
                    msg.content.isNotBlank()
            }
            prev
        } else {
            lastCompletedIndex
        }

        if (targetIndex < 0) {
            return RefusalFilterResult(history = persistedHistory)
        }

        val candidate = persistedHistory[targetIndex]
        if (candidate.role != ChatMessageRole.ASSISTANT || !isPersonalAccessRefusal(candidate.content)) {
            return RefusalFilterResult(history = persistedHistory)
        }

        val filtered = ArrayList<ChatMessage>(persistedHistory.size - 1)
        for (i in persistedHistory.indices) {
            if (i != targetIndex) filtered.add(persistedHistory[i])
        }
        return RefusalFilterResult(
            history = filtered,
            excludedMessageId = candidate.id
        )
    }
}


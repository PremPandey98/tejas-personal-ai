package com.prem.tejas.domain.knowledge

import com.prem.tejas.domain.memory.ExplicitMemoryIntent
import com.prem.tejas.domain.memory.ExplicitMemoryIntentDetector
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic intent categories gating local knowledge retrieval (RAG).
 */
enum class KnowledgeQueryIntent {
    KNOWLEDGE_SEEKING,
    GENERAL_CHAT,
    DEVICE_ACTION,
    PRODUCTIVITY_ACTION,
    ONLINE_INFORMATION,
    MEMORY_COMMAND,
    CONFIRMATION_ONLY
}

/**
 * Lightweight, zero-LLM deterministic intent classifier deciding whether a user message
 * should trigger local knowledge retrieval (RAG).
 *
 * Strict precedence order (highest to lowest):
 * 1. [KnowledgeQueryIntent.CONFIRMATION_ONLY] (when a memory confirmation is active)
 * 2. [KnowledgeQueryIntent.MEMORY_COMMAND] (delegates to [ExplicitMemoryIntentDetector])
 * 3. [KnowledgeQueryIntent.DEVICE_ACTION]
 * 4. [KnowledgeQueryIntent.PRODUCTIVITY_ACTION]
 * 5. [KnowledgeQueryIntent.ONLINE_INFORMATION]
 * 6. [KnowledgeQueryIntent.KNOWLEDGE_SEEKING]
 * 7. [KnowledgeQueryIntent.GENERAL_CHAT] (safe conservative default)
 */
@Singleton
class KnowledgeQueryIntentDetector @Inject constructor(
    private val explicitMemoryIntentDetector: ExplicitMemoryIntentDetector
) {
    constructor() : this(ExplicitMemoryIntentDetector())

    fun detect(
        rawMessage: String,
        hasPendingMemoryConfirmation: Boolean = false
    ): KnowledgeQueryIntent {
        val trimmed = rawMessage.trim()
        if (trimmed.isEmpty()) return KnowledgeQueryIntent.GENERAL_CHAT

        val normalized = trimmed.lowercase()
            .replace(PUNCTUATION_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        // 1. Confirmation-only replies while a memory confirmation is pending NEVER trigger RAG.
        if (hasPendingMemoryConfirmation && normalized in CONFIRMATION_REPLIES) {
            return KnowledgeQueryIntent.CONFIRMATION_ONLY
        }

        // 2. Explicit memory commands (remember/recall/delete/meta) NEVER trigger RAG.
        if (explicitMemoryIntentDetector.detect(trimmed) !is ExplicitMemoryIntent.None) {
            return KnowledgeQueryIntent.MEMORY_COMMAND
        }

        // 3. Device status/control queries (must not trigger RAG on words like "check"/"find").
        if (DEVICE_ACTION_REGEX.containsMatchIn(normalized)) {
            return KnowledgeQueryIntent.DEVICE_ACTION
        }

        // 4. Productivity actions (reminders, tasks, habits, calendar events, timers).
        if (PRODUCTIVITY_ACTION_REGEX.containsMatchIn(normalized)) {
            return KnowledgeQueryIntent.PRODUCTIVITY_ACTION
        }

        // 5. Online/live information requests.
        if (ONLINE_INFO_REGEX.containsMatchIn(normalized)) {
            return KnowledgeQueryIntent.ONLINE_INFORMATION
        }

        // 6. Explicit personal knowledge-seeking queries (notes, PDF, resume, docs, OCR).
        if (KNOWLEDGE_SEEKING_REGEX.containsMatchIn(normalized)) {
            return KnowledgeQueryIntent.KNOWLEDGE_SEEKING
        }

        // 7. Conservative default: do not retrieve private knowledge unnecessarily.
        return KnowledgeQueryIntent.GENERAL_CHAT
    }

    fun shouldRetrieveKnowledge(
        rawMessage: String,
        hasPendingMemoryConfirmation: Boolean = false
    ): Boolean = detect(rawMessage, hasPendingMemoryConfirmation) == KnowledgeQueryIntent.KNOWLEDGE_SEEKING

    companion object {
        private val PUNCTUATION_REGEX = Regex("[.,!?;:'\"()]")
        private val WHITESPACE_REGEX = Regex("\\s+")

        private val CONFIRMATION_REPLIES = setOf(
            "yes", "y", "yeah", "yep", "sure", "ok", "okay", "confirm", "save", "save it",
            "yes save it", "go ahead", "haan", "ha", "ji", "हाँ", "जी",
            "no", "n", "nope", "cancel", "stop", "dont", "do not", "dont save",
            "do not save", "never mind", "nahi", "nahin", "नहीं", "maybe", "not sure"
        )

        private val DEVICE_ACTION_REGEX = Regex(
            """\b(?:battery(?:\s+percentage|\s+level)?|brightness|volume|wi[\s-]?fi|bluetooth|flashlight|torch|storage\s+space|ram\s+usage|airplane\s+mode|charging)\b"""
        )

        private val PRODUCTIVITY_ACTION_REGEX = Regex(
            """\b(?:set\s+(?:a\s+)?(?:reminder|alarm|timer)|remind\s+me|create\s+(?:a\s+)?(?:task|reminder|habit|event)|add\s+(?:a\s+)?(?:task|reminder|habit|event)|schedule\s+(?:a\s+)?meeting|mark\s+(?:task|habit))\b"""
        )

        private val ONLINE_INFO_REGEX = Regex(
            """\b(?:weather|forecast|latest\s+news|today'?s\s+news|live\s+score|stock\s+price|exchange\s+rate|search\s+the\s+web|google\s+for)\b"""
        )

        private const val DOC_ADJECTIVES =
            """(?:(?:scanned|saved|imported|recent|latest|uploaded|stored|old|ocr|personal|work|study|pinned|archived)\s+){0,2}"""

        private const val DOC_NOUNS =
            """(?:notes?|pdfs?|documents?|docs?|resume|cv|files?|scans?|ocr)"""

        private val KNOWLEDGE_SEEKING_REGEX = Regex(
            """\b(?:(?:my|in\s+my|from\s+my)\s+${DOC_ADJECTIVES}${DOC_NOUNS}|what\s+did\s+i\s+(?:write|note|save|record)|(?:show|find|search|check)\s+(?:information\s+in\s+|for\s+|in\s+)?(?:my\s+)?${DOC_ADJECTIVES}${DOC_NOUNS}|mere\s+notes?|notes\s+mein)\b"""
        )
    }
}


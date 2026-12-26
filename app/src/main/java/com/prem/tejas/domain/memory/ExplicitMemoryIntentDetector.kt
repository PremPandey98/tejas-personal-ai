package com.prem.tejas.domain.memory

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic classifier distinguishing explicit "remember this" commands from recall questions,
 * delete requests, meta-questions, and ordinary uses of the word "remember".
 */
@Singleton
class ExplicitMemoryIntentDetector @Inject constructor() {

    fun detect(rawMessage: String): ExplicitMemoryIntent {
        val trimmed = rawMessage.trim()
        if (trimmed.isEmpty()) return ExplicitMemoryIntent.None

        val normalized = trimmed.lowercase().replace(WHITESPACE_REGEX, " ")

        if (META_QUESTION_REGEX.containsMatchIn(normalized)) {
            return ExplicitMemoryIntent.MemoryMetaQuestion
        }

        if (DELETE_REQUEST_REGEX.containsMatchIn(normalized)) {
            return ExplicitMemoryIntent.DeleteMemoryRequest
        }

        if (RECALL_QUESTION_REGEX.containsMatchIn(normalized)) {
            return ExplicitMemoryIntent.RecallQuestion
        }

        val explicitMatch = EXPLICIT_REMEMBER_WITH_PAYLOAD_REGEX.find(trimmed)
        if (explicitMatch != null) {
            val payload = explicitMatch.groupValues.getOrNull(1)
                ?.trim()
                ?.trimEnd('.', '!', '?')
                ?.trim()
                .orEmpty()
            return if (payload.isEmpty() || CONTEXT_REFERENCE_REGEX.matches(payload.lowercase())) {
                ExplicitMemoryIntent.RememberCommand(statement = null)
            } else {
                ExplicitMemoryIntent.RememberCommand(statement = payload)
            }
        }

        if (IMPLICIT_REMEMBER_COMMAND_REGEX.matches(normalized.trimEnd('.', '!'))) {
            return ExplicitMemoryIntent.RememberCommand(statement = null)
        }

        return ExplicitMemoryIntent.None
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")

        private val META_QUESTION_REGEX = Regex(
            """\b(?:how\s+does\s+(?:your\s+)?memory\s+work|where\s+are\s+(?:my\s+)?memories\s+stored|can\s+you\s+remember\s+things)\b"""
        )

        private val DELETE_REQUEST_REGEX = Regex(
            """^(?:please\s+|can\s+you\s+)?(?:forget|delete|remove|erase)\s+(?:that|this|my\s+memory|the\s+memory|what\s+i\s+(?:said|told\s+you)|my\s+preference)\b"""
        )

        private val RECALL_QUESTION_REGEX = Regex(
            """^(?:what\s+do\s+you\s+remember|do\s+you\s+remember|list\s+my\s+memories|show\s+my\s+memories|what\s+did\s+i\s+tell\s+you\s+to\s+remember)\b"""
        )

        private val EXPLICIT_REMEMBER_WITH_PAYLOAD_REGEX = Regex(
            pattern = """^(?:(?:please|kindly|hey\s+tejas|tejas)[,\s]+)*(?:remember(?:\s+that|\s+this\s*:)?|don'?t\s+forget(?:\s+that)?|do\s+not\s+forget(?:\s+that)?|save\s+(?:this|that)\s+(?:to\s+memory|as\s+(?:my\s+)?preference)\s*[:,-]?|note\s+that|keep\s+in\s+mind(?:\s+that)?)\s+(.+)$""",
            option = RegexOption.IGNORE_CASE
        )

        private val CONTEXT_REFERENCE_REGEX = Regex(
            """^(?:this|that|it|this\s+for\s+next\s+time|that\s+for\s+next\s+time|for\s+next\s+time|this\s+preference|my\s+preference)$"""
        )

        private val IMPLICIT_REMEMBER_COMMAND_REGEX = Regex(
            """^(?:(?:please|kindly)[,\s]+)*(?:remember\s+(?:this|that|it)(?:\s+for\s+next\s+time)?|save\s+(?:this|that)(?:\s+as\s+(?:my\s+)?preference|\s+to\s+memory)?|keep\s+this\s+in\s+mind)$"""
        )
    }
}

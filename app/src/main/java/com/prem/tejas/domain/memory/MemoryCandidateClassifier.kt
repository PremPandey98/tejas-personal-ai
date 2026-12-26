package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryCategory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic classifier mapping a cleaned user statement into a [MemoryCategory],
 * concise title, conservative confidence score, and normalized tags.
 */
@Singleton
class MemoryCandidateClassifier @Inject constructor() {

    fun classify(
        rawStatement: String,
        explicitRequest: Boolean = false
    ): ClassifiedMemoryCandidate {
        val cleaned = rawStatement.trim().trimEnd('.').trim()
        val lower = cleaned.lowercase()

        val (category, baseTitle, baseConfidence, tags) = when {
            DATE_REGEX.containsMatchIn(lower) -> {
                Classification(
                    category = MemoryCategory.IMPORTANT_DATES,
                    title = deriveDateTitle(lower),
                    confidence = 0.80f,
                    tags = listOf("date")
                )
            }
            RELATIONSHIP_REGEX.containsMatchIn(lower) -> {
                Classification(
                    category = MemoryCategory.RELATIONSHIPS,
                    title = deriveRelationshipTitle(lower),
                    confidence = 0.72f,
                    tags = listOf("relationship")
                )
            }
            PREFERENCE_REGEX.containsMatchIn(lower) -> {
                Classification(
                    category = MemoryCategory.PREFERENCES,
                    title = derivePreferenceTitle(lower, cleaned),
                    confidence = 0.78f,
                    tags = listOf("preference")
                )
            }
            PROJECT_OR_GOAL_REGEX.containsMatchIn(lower) -> {
                Classification(
                    category = MemoryCategory.PERSONAL_CONTEXT,
                    title = deriveContextTitle(lower, cleaned),
                    confidence = 0.75f,
                    tags = listOf("context")
                )
            }
            OCCUPATION_OR_LOCATION_REGEX.containsMatchIn(lower) -> {
                Classification(
                    category = MemoryCategory.PERSONAL_CONTEXT,
                    title = deriveProfileContextTitle(lower),
                    confidence = 0.74f,
                    tags = listOf("profile")
                )
            }
            else -> {
                Classification(
                    category = MemoryCategory.CUSTOM,
                    title = deriveFallbackTitle(cleaned),
                    confidence = if (explicitRequest) 0.85f else 0.62f,
                    tags = emptyList()
                )
            }
        }

        val finalConfidence = if (explicitRequest) {
            (baseConfidence + 0.10f).coerceAtMost(0.95f)
        } else {
            baseConfidence.coerceIn(0.60f, 0.85f)
        }

        val boundedTitle = baseTitle
            .trim()
            .take(MemoryCandidateValidator.MAX_TITLE_LENGTH)
            .ifEmpty { "Saved Note" }

        val boundedContent = cleaned.take(MemoryCandidateValidator.MAX_CONTENT_LENGTH)

        return ClassifiedMemoryCandidate(
            category = category,
            title = boundedTitle,
            content = boundedContent,
            confidence = finalConfidence,
            tags = tags
        )
    }

    private fun deriveDateTitle(lower: String): String = when {
        "birthday" in lower -> "Birthday"
        "anniversary" in lower -> "Anniversary"
        else -> "Important Date"
    }

    private fun deriveRelationshipTitle(lower: String): String = when {
        "brother" in lower -> "Brother"
        "sister" in lower -> "Sister"
        "mother" in lower || "mom" in lower -> "Mother"
        "father" in lower || "dad" in lower -> "Father"
        "wife" in lower -> "Wife"
        "husband" in lower -> "Husband"
        "friend" in lower -> "Friend"
        else -> "Relationship"
    }

    private fun derivePreferenceTitle(lower: String, original: String): String = when {
        "concise" in lower || "short answer" in lower || "brief" in lower -> "Preferred Response Length"
        "step-by-step" in lower || "step by step" in lower -> "Explanation Style"
        "language" in lower -> "Language Preference"
        "theme" in lower || "dark mode" in lower || "light mode" in lower -> "Theme Preference"
        else -> {
            val match = PREFERENCE_OBJECT_REGEX.find(original)
            val tail = match?.groupValues?.getOrNull(1)?.trim()
            if (!tail.isNullOrEmpty() && tail.length <= 40) {
                "Prefers ${tail.replaceFirstChar { it.uppercaseChar() }}"
            } else {
                "User Preference"
            }
        }
    }

    private fun deriveContextTitle(lower: String, original: String): String = when {
        "project" in lower -> "Current Project"
        "goal" in lower -> "Personal Goal"
        "learning" in lower -> "Learning Focus"
        "preparing for" in lower -> "Preparation Focus"
        "working on" in lower || "building" in lower -> {
            val match = WORKING_ON_OBJECT_REGEX.find(original)
            val tail = match?.groupValues?.getOrNull(1)?.trim()
            if (!tail.isNullOrEmpty() && tail.length <= 40) {
                "Working on ${tail.replaceFirstChar { it.uppercaseChar() }}"
            } else {
                "Ongoing Work"
            }
        }
        else -> "Personal Context"
    }

    private fun deriveProfileContextTitle(lower: String): String = when {
        "work as" in lower || "i am a " in lower || "i'm a " in lower -> "Occupation"
        "live in" in lower || "based in" in lower -> "Location"
        "native language" in lower || "speak " in lower -> "Language"
        else -> "Personal Context"
    }

    private fun deriveFallbackTitle(cleaned: String): String {
        val words = cleaned.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        val snippet = words.take(4).joinToString(" ")
        return snippet.replaceFirstChar { it.uppercaseChar() }.ifEmpty { "Saved Note" }
    }

    private data class Classification(
        val category: MemoryCategory,
        val title: String,
        val confidence: Float,
        val tags: List<String>
    )

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")

        private val DATE_REGEX = Regex("""\b(?:birthday|anniversary|born\s+on)\b""")
        private val RELATIONSHIP_REGEX = Regex("""\bmy\s+(?:brother|sister|mother|mom|father|dad|wife|husband|partner|friend|colleague)\b""")
        private val PREFERENCE_REGEX = Regex("""\bi\s+(?:prefer|really\s+like|like|love|dislike|hate|usually|always|tend\s+to|don'?t\s+like)\b""")
        private val PROJECT_OR_GOAL_REGEX = Regex("""\b(?:my\s+project\s+is|my\s+goal\s+is|i\s+am\s+working\s+on|i'?m\s+working\s+on|i\s+am\s+currently\s+working\s+on|i'?m\s+currently\s+working\s+on|i\s+am\s+building|i'?m\s+building|i\s+am\s+learning|i'?m\s+learning|i\s+want\s+to\s+learn|i\s+am\s+preparing\s+for|i'?m\s+preparing\s+for)\b""")
        private val OCCUPATION_OR_LOCATION_REGEX = Regex("""\b(?:i\s+work\s+as|i\s+am\s+a\s+|i'?m\s+a\s+|i\s+live\s+in|i'?m\s+based\s+in|my\s+native\s+language\s+is)\b""")

        private val PREFERENCE_OBJECT_REGEX = Regex(
            pattern = """\bi\s+(?:prefer|dislike|don'?t\s+like)\s+(.+)$""",
            option = RegexOption.IGNORE_CASE
        )

        private val WORKING_ON_OBJECT_REGEX = Regex(
            pattern = """\b(?:working\s+on|building)\s+(.+)$""",
            option = RegexOption.IGNORE_CASE
        )
    }
}


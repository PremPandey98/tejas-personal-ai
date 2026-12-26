package com.prem.tejas.domain.conversation

/**
 * Lightweight tail-window detector for sustained consecutive repetition loops in streamed LLM text.
 *
 * Operates on the raw generated text buffer (not UI-rendered text) with conservative thresholds so
 * legitimate numbered lists, code indentation, and common words are never falsely aborted.
 */
class RepetitionLoopDetector(
    val minPatternLength: Int = DEFAULT_MIN_PATTERN_LENGTH,
    val maxPatternLength: Int = DEFAULT_MAX_PATTERN_LENGTH,
    val minConsecutiveRepeats: Int = DEFAULT_MIN_CONSECUTIVE_REPEATS,
    val maxTailLength: Int = DEFAULT_MAX_TAIL_LENGTH
) {
    init {
        require(minPatternLength >= 8) { "minPatternLength must be >= 8" }
        require(maxPatternLength >= minPatternLength) {
            "maxPatternLength ($maxPatternLength) must be >= minPatternLength ($minPatternLength)"
        }
        require(minConsecutiveRepeats >= 3) { "minConsecutiveRepeats must be >= 3" }
        require(maxTailLength >= maxPatternLength * minConsecutiveRepeats) {
            "maxTailLength ($maxTailLength) must hold at least maxPatternLength * minConsecutiveRepeats"
        }
    }

    sealed interface Result {
        data object None : Result

        /**
         * @param trimmedContent Content keeping only the first occurrence of the repeating span
         *                       so persisted partial output stays readable.
         * @param repeatedSpan The detected repeating substring.
         * @param repeatCount Number of consecutive occurrences found at the tail.
         */
        data class Detected(
            val trimmedContent: String,
            val repeatedSpan: String,
            val repeatCount: Int
        ) : Result
    }

    /**
     * Inspects the trailing window of [text] for a non-trivial substring repeating
     * [minConsecutiveRepeats] or more consecutive times.
     */
    fun check(text: String): Result {
        if (text.length < minPatternLength * minConsecutiveRepeats) return Result.None

        val windowStart = (text.length - maxTailLength).coerceAtLeast(0)
        val tail = text.substring(windowStart)
        val tailLen = tail.length
        val upperPatternLen = minOf(maxPatternLength, tailLen / minConsecutiveRepeats)

        for (patternLen in minPatternLength..upperPatternLen) {
            val patternStart = tailLen - patternLen
            val pattern = tail.substring(patternStart, tailLen)

            // Skip whitespace-only or punctuation-only runs (e.g. indentation or horizontal rules).
            if (pattern.count { it.isLetterOrDigit() } < MIN_ALPHANUMERIC_CHARS) continue

            var count = 1
            var pos = patternStart - patternLen
            while (pos >= 0 && tail.regionMatches(pos, pattern, 0, patternLen)) {
                count++
                pos -= patternLen
            }

            if (count >= minConsecutiveRepeats) {
                val firstOccurrenceStart = windowStart + (pos + patternLen)
                val firstOccurrenceEnd = firstOccurrenceStart + patternLen
                val trimmed = text.substring(0, firstOccurrenceEnd).trimEnd()
                return Result.Detected(
                    trimmedContent = trimmed,
                    repeatedSpan = pattern,
                    repeatCount = count
                )
            }
        }

        return Result.None
    }

    companion object {
        const val DEFAULT_MIN_PATTERN_LENGTH: Int = 20
        const val DEFAULT_MAX_PATTERN_LENGTH: Int = 140
        const val DEFAULT_MIN_CONSECUTIVE_REPEATS: Int = 4
        const val DEFAULT_MAX_TAIL_LENGTH: Int = 640
        private const val MIN_ALPHANUMERIC_CHARS: Int = 6
    }
}


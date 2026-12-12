package com.prem.tejas.data.search

import com.prem.tejas.domain.model.KnowledgeSearchResult

object KnowledgeSearchQueryHelper {

    fun normalizeQuery(rawQuery: String): String =
        rawQuery.trim().replace(Regex("\\s+"), " ")

    fun extractTokens(rawQuery: String): List<String> =
        normalizeQuery(rawQuery)
            .split(Regex("[^\\p{L}\\p{N}_]+"))
            .map { it.lowercase().trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun isQuotedPhraseQuery(rawQuery: String): Boolean {
        val trimmed = rawQuery.trim()
        return trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')
    }

    fun extractPhraseTerm(rawQuery: String): String {
        val trimmed = normalizeQuery(rawQuery)
        return if (isQuotedPhraseQuery(trimmed)) {
            trimmed.substring(1, trimmed.length - 1).trim()
        } else {
            trimmed
        }
    }

    /**
     * Converts arbitrary user input into a safe SQLite FTS4 prefix query.
     * Lowercases tokens so FTS boolean keywords (AND/OR/NOT/NEAR) are never interpreted as operators.
     */
    fun buildFtsQuery(rawQuery: String): String? {
        val tokens = extractTokens(rawQuery)
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }

    fun buildLikePattern(rawQuery: String): String? {
        val phrase = extractPhraseTerm(rawQuery)
        if (phrase.isBlank() || extractTokens(phrase).isEmpty()) return null
        val escaped = phrase
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }

    fun extractSnippet(
        text: String,
        rawQuery: String,
        maxLength: Int = 140
    ): String {
        val normalizedText = text.replace(Regex("\\s+"), " ").trim()
        if (normalizedText.isEmpty()) return ""
        if (normalizedText.length <= maxLength) return normalizedText

        val phrase = extractPhraseTerm(rawQuery)
        val tokens = extractTokens(rawQuery)
        val lowerText = normalizedText.lowercase()

        var matchIndex = -1
        if (phrase.isNotBlank()) {
            matchIndex = lowerText.indexOf(phrase.lowercase())
        }
        if (matchIndex < 0) {
            for (token in tokens) {
                val idx = lowerText.indexOf(token)
                if (idx >= 0 && (matchIndex < 0 || idx < matchIndex)) {
                    matchIndex = idx
                }
            }
        }

        if (matchIndex < 0) {
            return normalizedText.take(maxLength - 1).trimEnd() + "…"
        }

        val leadingContext = (maxLength / 3).coerceAtLeast(20)
        val start = (matchIndex - leadingContext).coerceAtLeast(0)
        val end = (start + maxLength).coerceAtMost(normalizedText.length)
        val adjustedStart = if (end == normalizedText.length) {
            (end - maxLength).coerceAtLeast(0)
        } else {
            start
        }

        val slice = normalizedText.substring(adjustedStart, end).trim()
        return buildString {
            if (adjustedStart > 0) append("…")
            append(slice)
            if (end < normalizedText.length) append("…")
        }
    }

    fun scoreNote(
        title: String,
        content: String,
        tags: List<String>,
        categoryLabel: String,
        isPinned: Boolean,
        rawQuery: String
    ): Int {
        val phrase = extractPhraseTerm(rawQuery).lowercase()
        val tokens = extractTokens(rawQuery)
        val lowerTitle = title.lowercase()
        val lowerContent = content.lowercase()
        val lowerTags = tags.joinToString(" ").lowercase()
        val lowerCategory = categoryLabel.lowercase()

        var score = 20
        if (phrase.isNotEmpty()) {
            if (lowerTitle == phrase) score += 160
            else if (lowerTitle.contains(phrase)) score += 120
            if (lowerTags.contains(phrase)) score += 85
            if (lowerCategory.contains(phrase)) score += 70
            if (lowerContent.contains(phrase)) score += 55
        }
        for (token in tokens) {
            if (lowerTitle.contains(token)) score += 30
            if (lowerTags.contains(token)) score += 20
            if (lowerCategory.contains(token)) score += 15
            if (lowerContent.contains(token)) score += 10
        }
        if (isPinned) score += 15
        return score
    }

    fun scoreDocument(
        title: String,
        originalFileName: String,
        sourceDisplayName: String?,
        categoryLabel: String,
        fileExtension: String,
        rawQuery: String
    ): Int {
        val phrase = extractPhraseTerm(rawQuery).lowercase()
        val tokens = extractTokens(rawQuery)
        val lowerTitle = title.lowercase()
        val lowerOriginal = originalFileName.lowercase()
        val lowerSource = sourceDisplayName.orEmpty().lowercase()
        val lowerCategory = categoryLabel.lowercase()
        val lowerExt = fileExtension.lowercase()

        var score = 15
        if (phrase.isNotEmpty()) {
            if (lowerTitle == phrase) score += 140
            else if (lowerTitle.contains(phrase)) score += 105
            if (lowerOriginal.contains(phrase)) score += 85
            if (lowerSource.contains(phrase)) score += 75
            if (lowerCategory.contains(phrase)) score += 60
            if (lowerExt == phrase) score += 50
        }
        for (token in tokens) {
            if (lowerTitle.contains(token)) score += 25
            if (lowerOriginal.contains(token)) score += 18
            if (lowerCategory.contains(token)) score += 12
        }
        return score
    }

    fun scoreOcrPage(
        recognizedText: String,
        documentTitle: String,
        rawQuery: String
    ): Int {
        val phrase = extractPhraseTerm(rawQuery).lowercase()
        val tokens = extractTokens(rawQuery)
        val lowerText = recognizedText.lowercase()
        val lowerTitle = documentTitle.lowercase()

        var score = 10
        if (phrase.isNotEmpty() && lowerText.contains(phrase)) {
            score += 75
        }
        if (phrase.isNotEmpty() && lowerTitle.contains(phrase)) {
            score += 20
        }
        var matchedTokens = 0
        for (token in tokens) {
            if (lowerText.contains(token)) {
                matchedTokens++
                score += 12
            }
        }
        if (tokens.size > 1 && matchedTokens == tokens.size) {
            score += 20
        }
        return score
    }

    fun deduplicateAndRank(results: List<KnowledgeSearchResult>): List<KnowledgeSearchResult> {
        val bestByKey = LinkedHashMap<String, KnowledgeSearchResult>(results.size)
        for (result in results) {
            val existing = bestByKey[result.stableKey]
            if (existing == null || result.relevanceScore > existing.relevanceScore) {
                bestByKey[result.stableKey] = result
            }
        }
        return bestByKey.values.sortedWith(
            compareByDescending<KnowledgeSearchResult> { it.relevanceScore }
                .thenByDescending { it.updatedAtMillis }
                .thenBy { it.stableKey }
        )
    }
}


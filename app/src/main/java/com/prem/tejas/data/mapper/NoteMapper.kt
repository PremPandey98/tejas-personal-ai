package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.model.Note

object NoteMapper {

    private const val TAG_SEPARATOR = "\u001F"

    fun toDomain(entity: NoteEntity): Note = Note(
        id = entity.id,
        title = entity.title,
        content = entity.content,
        category = entity.category,
        tags = decodeTags(entity.tags),
        isPinned = entity.isPinned,
        isArchived = entity.isArchived,
        isTrashed = entity.isTrashed,
        trashedAtMillis = entity.trashedAtMillis,
        createdAtMillis = entity.createdAtMillis,
        updatedAtMillis = entity.updatedAtMillis
    )

    fun toEntity(domain: Note): NoteEntity = NoteEntity(
        id = domain.id,
        title = domain.title.trim(),
        content = domain.content,
        category = domain.category,
        tags = encodeTags(domain.tags),
        isPinned = domain.isPinned,
        isArchived = domain.isArchived,
        isTrashed = domain.isTrashed,
        trashedAtMillis = domain.trashedAtMillis,
        createdAtMillis = domain.createdAtMillis,
        updatedAtMillis = domain.updatedAtMillis
    )

    fun normalizeTags(rawTags: List<String>): List<String> {
        val seen = HashSet<String>()
        val result = ArrayList<String>(rawTags.size)
        for (raw in rawTags) {
            val cleaned = raw
                .replace(TAG_SEPARATOR, "")
                .replace("\n", " ")
                .replace("\r", " ")
                .trim()
            if (cleaned.isNotEmpty()) {
                val key = cleaned.lowercase()
                if (seen.add(key)) {
                    result.add(cleaned)
                }
            }
        }
        return result
    }

    fun parseTagsInput(input: String): List<String> =
        normalizeTags(input.split(','))

    fun encodeTags(tags: List<String>): String =
        normalizeTags(tags).joinToString(TAG_SEPARATOR)

    fun decodeTags(encoded: String): List<String> {
        if (encoded.isEmpty()) return emptyList()
        return normalizeTags(encoded.split(TAG_SEPARATOR))
    }

    /**
     * Converts user search input into a safe FTS4 prefix query (e.g. "kotlin room" -> "kotlin* room*").
     * Returns null when no valid alphanumeric tokens remain.
     */
    fun buildFtsQuery(rawQuery: String): String? {
        val tokens = rawQuery
            .trim()
            .split(Regex("\\s+"))
            .map { token -> token.filter { it.isLetterOrDigit() || it == '_' } }
            .filter { it.isNotEmpty() }
            .distinct()
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }
}


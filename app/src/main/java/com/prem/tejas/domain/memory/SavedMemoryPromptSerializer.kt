package com.prem.tejas.domain.memory

/**
 * Pure Kotlin single-pass sanitizer/serializer for saved-memory text inserted into the
 * `<saved_memories>` prompt boundary.
 *
 * Security guarantees:
 * - Single-pass encoding prevents double escaping (`&` -> `&amp;`, `<` -> `&lt;`, `>` -> `&gt;`).
 * - Flattens `\r`, `\n`, `\t`, and all ISO control characters into single spaces so untrusted
 *   memory content cannot forge new prompt lines or sections.
 * - Preserves ordinary text, Unicode, Devanagari, and Romanized Hindi.
 * - Never includes internal IDs, profile IDs, or source metadata.
 */
object SavedMemoryPromptSerializer {

    /**
     * Sanitizes raw user-controlled memory text into a single safe line.
     * Returns an empty string if the input contains only whitespace or control characters.
     */
    fun sanitize(raw: String): String {
        if (raw.isEmpty()) return ""
        val out = StringBuilder(raw.length)
        var pendingSpace = false

        for (ch in raw) {
            when {
                ch == '\r' || ch == '\n' || ch == '\t' || ch.isISOControl() || ch.isWhitespace() -> {
                    if (out.isNotEmpty()) pendingSpace = true
                }
                ch == '&' -> {
                    if (pendingSpace) {
                        out.append(' ')
                        pendingSpace = false
                    }
                    out.append("&amp;")
                }
                ch == '<' -> {
                    if (pendingSpace) {
                        out.append(' ')
                        pendingSpace = false
                    }
                    out.append("&lt;")
                }
                ch == '>' -> {
                    if (pendingSpace) {
                        out.append(' ')
                        pendingSpace = false
                    }
                    out.append("&gt;")
                }
                else -> {
                    if (pendingSpace) {
                        out.append(' ')
                        pendingSpace = false
                    }
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }

    /**
     * Formats a sanitized memory entry as a single bullet line, or returns `null` if either
     * sanitized title or content is empty.
     */
    fun formatLine(title: String, content: String): String? {
        val safeTitle = sanitize(title)
        val safeContent = sanitize(content)
        if (safeTitle.isEmpty() || safeContent.isEmpty()) return null
        return "- $safeTitle: $safeContent"
    }

    /**
     * Formats an **already sanitized** title and content pair without re-escaping entities.
     */
    internal fun formatSanitizedLine(safeTitle: String, safeContent: String): String =
        "- $safeTitle: $safeContent"
}


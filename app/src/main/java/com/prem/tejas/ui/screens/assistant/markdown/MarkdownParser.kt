package com.prem.tejas.ui.screens.assistant.markdown

sealed interface MarkdownInline {
    data class Text(val text: String) : MarkdownInline
    data class Bold(val children: List<MarkdownInline>) : MarkdownInline
    data class Italic(val children: List<MarkdownInline>) : MarkdownInline
    data class BoldItalic(val children: List<MarkdownInline>) : MarkdownInline
    data class InlineCode(val code: String) : MarkdownInline
    data class Link(val label: String, val url: String) : MarkdownInline
}

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Paragraph(val inlines: List<MarkdownInline>) : MarkdownBlock
    data class UnorderedListItem(
        val inlines: List<MarkdownInline>,
        val indentLevel: Int = 0
    ) : MarkdownBlock
    data class OrderedListItem(
        val marker: String,
        val inlines: List<MarkdownInline>,
        val indentLevel: Int = 0
    ) : MarkdownBlock
    data class Blockquote(val inlines: List<MarkdownInline>) : MarkdownBlock
    data class CodeBlock(
        val language: String?,
        val code: String,
        val isClosed: Boolean
    ) : MarkdownBlock
    data object HorizontalRule : MarkdownBlock
}

/**
 * Pure Kotlin, zero-dependency, streaming-safe Markdown parser for Assistant responses.
 *
 * Design guarantees:
 * - Never throws on partial/unclosed syntax while tokens stream in.
 * - Does not parse or execute arbitrary HTML.
 * - Only permits safe link schemes (`http`, `https`, `mailto`).
 * - Leaves raw persisted message text untouched (copy always preserves original text).
 */
object MarkdownParser {

    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
    private val ORDERED_LIST_REGEX = Regex("^(\\s*)(\\d+[.)])\\s+(.*)$")
    private val UNORDERED_LIST_REGEX = Regex("^(\\s*)[-*•]\\s+(.*)$")
    private val BLOCKQUOTE_REGEX = Regex("^>\\s?(.*)$")
    private val HORIZONTAL_RULE_REGEX = Regex("^\\s*([-*_])(?:\\s*\\1){2,}\\s*$")
    private val CODE_FENCE_REGEX = Regex("^\\s*```([A-Za-z0-9_+.#-]*)\\s*$")

    fun parse(raw: String): List<MarkdownBlock> {
        if (raw.isEmpty()) return emptyList()
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = ArrayList<MarkdownBlock>()
        val paragraphLines = ArrayList<String>()
        val quoteLines = ArrayList<String>()

        fun flushParagraph() {
            if (paragraphLines.isNotEmpty()) {
                val joined = paragraphLines.joinToString("\n").trimEnd()
                if (joined.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Paragraph(parseInlines(joined)))
                }
                paragraphLines.clear()
            }
        }

        fun flushQuote() {
            if (quoteLines.isNotEmpty()) {
                val joined = quoteLines.joinToString("\n").trimEnd()
                if (joined.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Blockquote(parseInlines(joined)))
                }
                quoteLines.clear()
            }
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]

            // Fenced code block (handles unclosed fence gracefully during streaming)
            val fenceMatch = CODE_FENCE_REGEX.matchEntire(line)
            if (fenceMatch != null) {
                flushParagraph()
                flushQuote()
                val language = fenceMatch.groupValues[1].takeIf { it.isNotBlank() }
                val codeLines = ArrayList<String>()
                var closed = false
                i++
                while (i < lines.size) {
                    val codeLine = lines[i]
                    if (codeLine.trim() == "```") {
                        closed = true
                        i++
                        break
                    }
                    codeLines.add(codeLine)
                    i++
                }
                blocks.add(
                    MarkdownBlock.CodeBlock(
                        language = language,
                        code = codeLines.joinToString("\n"),
                        isClosed = closed
                    )
                )
                continue
            }

            if (line.isBlank()) {
                flushParagraph()
                flushQuote()
                i++
                continue
            }

            val quoteMatch = BLOCKQUOTE_REGEX.matchEntire(line)
            if (quoteMatch != null) {
                flushParagraph()
                quoteLines.add(quoteMatch.groupValues[1])
                i++
                continue
            } else {
                flushQuote()
            }

            if (HORIZONTAL_RULE_REGEX.matches(line)) {
                flushParagraph()
                blocks.add(MarkdownBlock.HorizontalRule)
                i++
                continue
            }

            val headingMatch = HEADING_REGEX.matchEntire(line)
            if (headingMatch != null) {
                flushParagraph()
                val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
                blocks.add(MarkdownBlock.Heading(level, parseInlines(headingMatch.groupValues[2])))
                i++
                continue
            }

            val orderedMatch = ORDERED_LIST_REGEX.matchEntire(line)
            if (orderedMatch != null) {
                flushParagraph()
                val indent = (orderedMatch.groupValues[1].length / 2).coerceIn(0, 3)
                blocks.add(
                    MarkdownBlock.OrderedListItem(
                        marker = orderedMatch.groupValues[2],
                        inlines = parseInlines(orderedMatch.groupValues[3]),
                        indentLevel = indent
                    )
                )
                i++
                continue
            }

            val unorderedMatch = UNORDERED_LIST_REGEX.matchEntire(line)
            if (unorderedMatch != null) {
                flushParagraph()
                val indent = (unorderedMatch.groupValues[1].length / 2).coerceIn(0, 3)
                blocks.add(
                    MarkdownBlock.UnorderedListItem(
                        inlines = parseInlines(unorderedMatch.groupValues[2]),
                        indentLevel = indent
                    )
                )
                i++
                continue
            }

            paragraphLines.add(line)
            i++
        }

        flushParagraph()
        flushQuote()
        return blocks
    }

    fun parseInlines(input: String): List<MarkdownInline> {
        if (input.isEmpty()) return emptyList()
        val result = ArrayList<MarkdownInline>()
        val textBuffer = StringBuilder()

        fun flushText() {
            if (textBuffer.isNotEmpty()) {
                result.add(MarkdownInline.Text(textBuffer.toString()))
                textBuffer.setLength(0)
            }
        }

        var i = 0
        val len = input.length
        while (i < len) {
            val ch = input[i]

            // Inline code: `code`
            if (ch == '`') {
                val end = input.indexOf('`', startIndex = i + 1)
                if (end > i + 1) {
                    flushText()
                    result.add(MarkdownInline.InlineCode(input.substring(i + 1, end)))
                    i = end + 1
                    continue
                }
            }

            // Link: [label](url)
            if (ch == '[') {
                val closeBracket = input.indexOf(']', startIndex = i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < len && input[closeBracket + 1] == '(') {
                    val closeParen = input.indexOf(')', startIndex = closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = input.substring(i + 1, closeBracket)
                        val url = input.substring(closeBracket + 2, closeParen).trim()
                        if (isSafeUrl(url)) {
                            flushText()
                            result.add(MarkdownInline.Link(label = label, url = url))
                            i = closeParen + 1
                            continue
                        }
                    }
                }
            }

            // Bold + italic: ***text***
            if (i + 2 < len && input[i] == '*' && input[i + 1] == '*' && input[i + 2] == '*') {
                val end = input.indexOf("***", startIndex = i + 3)
                if (end > i + 3) {
                    flushText()
                    result.add(MarkdownInline.BoldItalic(parseInlines(input.substring(i + 3, end))))
                    i = end + 3
                    continue
                }
            }

            // Bold: **text** or __text__
            if (i + 1 < len && ((ch == '*' && input[i + 1] == '*') || (ch == '_' && input[i + 1] == '_'))) {
                val marker = if (ch == '*') "**" else "__"
                val end = input.indexOf(marker, startIndex = i + 2)
                if (end > i + 2) {
                    flushText()
                    result.add(MarkdownInline.Bold(parseInlines(input.substring(i + 2, end))))
                    i = end + 2
                    continue
                }
            }

            // Italic: *text* or _text_ (avoid treating snake_case underscores as italics)
            if (ch == '*' || (ch == '_' && (i == 0 || !input[i - 1].isLetterOrDigit()))) {
                val end = findSingleEmphasisClose(input, i + 1, ch)
                if (end > i + 1) {
                    flushText()
                    result.add(MarkdownInline.Italic(parseInlines(input.substring(i + 1, end))))
                    i = end + 1
                    continue
                }
            }

            textBuffer.append(ch)
            i++
        }

        flushText()
        return result
    }

    private fun findSingleEmphasisClose(input: String, start: Int, marker: Char): Int {
        var idx = start
        while (idx < input.length) {
            if (input[idx] == marker) {
                if (marker == '_' && idx + 1 < input.length && input[idx + 1].isLetterOrDigit()) {
                    idx++
                    continue
                }
                if (idx > start && !input[idx - 1].isWhitespace()) {
                    return idx
                }
            }
            if (input[idx] == '`') {
                val nextTick = input.indexOf('`', startIndex = idx + 1)
                if (nextTick > idx) {
                    idx = nextTick + 1
                    continue
                }
            }
            idx++
        }
        return -1
    }

    internal fun isSafeUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("https://") ||
            lower.startsWith("http://") ||
            lower.startsWith("mailto:")
    }
}


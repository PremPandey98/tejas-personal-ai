package com.prem.tejas.ui.screens.assistant.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parsesHeadingsParagraphsBoldItalicAndInlineCode() {
        val raw = """
            # Gravity
            ## Overview
            ### Formula
            **Gravity** is an *attractive* force with `F = G * m1 * m2 / r^2`.
        """.trimIndent()

        val blocks = MarkdownParser.parse(raw)
        assertEquals(4, blocks.size)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals(2, (blocks[1] as MarkdownBlock.Heading).level)
        assertEquals(3, (blocks[2] as MarkdownBlock.Heading).level)

        val para = blocks[3] as MarkdownBlock.Paragraph
        assertTrue(para.inlines.any { it is MarkdownInline.Bold })
        assertTrue(para.inlines.any { it is MarkdownInline.Italic })
        assertTrue(para.inlines.any { it is MarkdownInline.InlineCode && it.code == "F = G * m1 * m2 / r^2" })
    }

    @Test
    fun parsesOrderedUnorderedListsBlockquotesAndHorizontalRule() {
        val raw = """
            - First bullet
            * Second bullet
            1. First step
            2. Second step
            > Quoted note
            ---
        """.trimIndent()

        val blocks = MarkdownParser.parse(raw)
        assertEquals(6, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.UnorderedListItem)
        assertTrue(blocks[1] is MarkdownBlock.UnorderedListItem)
        assertEquals("1.", (blocks[2] as MarkdownBlock.OrderedListItem).marker)
        assertEquals("2.", (blocks[3] as MarkdownBlock.OrderedListItem).marker)
        assertTrue(blocks[4] is MarkdownBlock.Blockquote)
        assertTrue(blocks[5] is MarkdownBlock.HorizontalRule)
    }

    @Test
    fun parsesClosedAndStreamingUnclosedCodeBlocks() {
        val closed = """
            ```kotlin
            val x = 1
            ```
        """.trimIndent()
        val closedBlock = MarkdownParser.parse(closed).single() as MarkdownBlock.CodeBlock
        assertEquals("kotlin", closedBlock.language)
        assertEquals("val x = 1", closedBlock.code)
        assertTrue(closedBlock.isClosed)

        val streaming = "```python\nprint('hi')"
        val openBlock = MarkdownParser.parse(streaming).single() as MarkdownBlock.CodeBlock
        assertEquals("python", openBlock.language)
        assertEquals("print('hi')", openBlock.code)
        assertFalse(openBlock.isClosed)
    }

    @Test
    fun handlesIncompleteStreamingSyntaxGracefully() {
        val partial = "Here is **unclosed bold and *unclosed italic and `unclosed code and [link](https://ex"
        val blocks = MarkdownParser.parse(partial)
        assertEquals(1, blocks.size)
        val para = blocks.single() as MarkdownBlock.Paragraph
        assertTrue(para.inlines.isNotEmpty())
    }

    @Test
    fun allowsOnlySafeLinkSchemesAndRejectsJavascript() {
        val safe = MarkdownParser.parseInlines("Visit [TEJAS](https://example.com) or [mail](mailto:a@b.com)")
        assertEquals(2, safe.count { it is MarkdownInline.Link })

        val unsafe = MarkdownParser.parseInlines("[click](javascript:alert(1))")
        assertEquals(0, unsafe.count { it is MarkdownInline.Link })
    }

    @Test
    fun doesNotFormatSnakeCaseUnderscoresAsItalics() {
        val inlines = MarkdownParser.parseInlines("Use repeat_penalty and repeat_last_n.")
        assertEquals(0, inlines.count { it is MarkdownInline.Italic })
    }
}


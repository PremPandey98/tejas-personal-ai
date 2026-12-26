package com.prem.tejas.domain.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepetitionLoopDetectorTest {

    private val detector = RepetitionLoopDetector()

    @Test
    fun detectsConsecutiveSentenceLoopAndTrimsDuplicateTail() {
        val prefix = "Here is the answer. "
        val loopSpan = "Kya hai, apni guru ki kya hai? "
        val text = prefix + loopSpan.repeat(4)

        val result = detector.check(text)
        assertTrue(result is RepetitionLoopDetector.Result.Detected)
        val detected = result as RepetitionLoopDetector.Result.Detected
        assertEquals(4, detected.repeatCount)
        assertEquals("Here is the answer. Kya hai, apni guru ki kya hai?", detected.trimmedContent)
    }

    @Test
    fun detectsLlamaPhraseLoopObservedInStep12() {
        val loopSpan = "vishesh vishayon par "
        val text = "Gurutvakarshan ek kshetra hai jismein " + loopSpan.repeat(5)

        val result = detector.check(text)
        assertTrue(result is RepetitionLoopDetector.Result.Detected)
        val detected = result as RepetitionLoopDetector.Result.Detected
        assertEquals(5, detected.repeatCount)
        assertTrue(detected.trimmedContent.endsWith("vishesh vishayon par"))
    }

    @Test
    fun detectsRepeatedNumberedListLineLoop() {
        val line = "1. Vyakti ko apne lakshyon ko prapt karne ke liye kuch mahatvapoorn karyon ko chunna.\n"
        val text = "Steps:\n" + line.repeat(4)

        val result = detector.check(text)
        assertTrue(result is RepetitionLoopDetector.Result.Detected)
    }

    @Test
    fun allowsLegitimateNumberedListWithDistinctItems() {
        val text = """
            1. Lower screen brightness and enable adaptive brightness.
            2. Turn off unused radios like Bluetooth and NFC when idle.
            3. Restrict background activity for battery-heavy applications.
            4. Use dark mode on OLED displays to cut pixel power draw.
            5. Keep Android and installed applications updated regularly.
        """.trimIndent()

        assertEquals(RepetitionLoopDetector.Result.None, detector.check(text))
    }

    @Test
    fun allowsCodeBlocksWithRepeatedKeywordsAndIndentation() {
        val text = """
            fun example(items: List<Int>): Int {
                var total = 0
                for (item in items) {
                    if (item > 0) {
                        total += item
                    }
                }
                return total
            }
        """.trimIndent()

        assertEquals(RepetitionLoopDetector.Result.None, detector.check(text))
    }

    @Test
    fun allowsWhitespaceAndPunctuationRuns() {
        val text = "Section A\n" + "------------------------\n".repeat(6) + " ".repeat(120)
        assertEquals(RepetitionLoopDetector.Result.None, detector.check(text))
    }

    @Test
    fun allowsRepeatsBelowConsecutiveThreshold() {
        val span = "This phrase is repeated intentionally twice. "
        assertEquals(RepetitionLoopDetector.Result.None, detector.check(span.repeat(3)))
    }
}


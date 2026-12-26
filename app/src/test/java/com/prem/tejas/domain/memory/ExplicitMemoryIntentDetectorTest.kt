package com.prem.tejas.domain.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplicitMemoryIntentDetectorTest {

    private val detector = ExplicitMemoryIntentDetector()

    @Test
    fun detectsExplicitRememberThatCommand() {
        val result = detector.detect("Remember that I prefer concise answers.")
        assertTrue(result is ExplicitMemoryIntent.RememberCommand)
        assertEquals("I prefer concise answers", (result as ExplicitMemoryIntent.RememberCommand).statement)
    }

    @Test
    fun detectsPleaseRememberCommand() {
        val result = detector.detect("Please remember my project is called TEJAS.")
        assertTrue(result is ExplicitMemoryIntent.RememberCommand)
        assertEquals("my project is called TEJAS", (result as ExplicitMemoryIntent.RememberCommand).statement)
    }

    @Test
    fun detectsImplicitRememberThisForNextTime() {
        val result = detector.detect("Remember this for next time.")
        assertTrue(result is ExplicitMemoryIntent.RememberCommand)
        assertNull((result as ExplicitMemoryIntent.RememberCommand).statement)
    }

    @Test
    fun detectsSaveAsPreferenceCommand() {
        val result = detector.detect("Save this as my preference: short bullet points")
        assertTrue(result is ExplicitMemoryIntent.RememberCommand)
        assertEquals("short bullet points", (result as ExplicitMemoryIntent.RememberCommand).statement)
    }

    @Test
    fun detectsDontForgetCommand() {
        val result = detector.detect("Don't forget that I live in Bengaluru")
        assertTrue(result is ExplicitMemoryIntent.RememberCommand)
        assertEquals("I live in Bengaluru", (result as ExplicitMemoryIntent.RememberCommand).statement)
    }

    @Test
    fun distinguishesRecallQuestions() {
        assertEquals(
            ExplicitMemoryIntent.RecallQuestion,
            detector.detect("What do you remember about me?")
        )
        assertEquals(
            ExplicitMemoryIntent.RecallQuestion,
            detector.detect("Do you remember my project name?")
        )
    }

    @Test
    fun distinguishesDeleteRequests() {
        assertEquals(
            ExplicitMemoryIntent.DeleteMemoryRequest,
            detector.detect("Forget that")
        )
        assertEquals(
            ExplicitMemoryIntent.DeleteMemoryRequest,
            detector.detect("Please delete my memory")
        )
    }

    @Test
    fun distinguishesMetaQuestions() {
        assertEquals(
            ExplicitMemoryIntent.MemoryMetaQuestion,
            detector.detect("How does your memory work?")
        )
    }

    @Test
    fun ignoresOrdinaryUsesOfRememberAndBlankText() {
        assertEquals(ExplicitMemoryIntent.None, detector.detect(""))
        assertEquals(ExplicitMemoryIntent.None, detector.detect("   "))
        assertEquals(ExplicitMemoryIntent.None, detector.detect("I remember going to Delhi last year."))
        assertEquals(ExplicitMemoryIntent.None, detector.detect("What is gravity?"))
    }
}


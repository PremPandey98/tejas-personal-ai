package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.MemoryCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryCandidateExtractorTest {

    private val extractor = MemoryCandidateExtractor()

    @Test
    fun extractsDurablePreference() {
        val candidate = extractor.extract(
            "I prefer concise answers when coding.",
            ChatMessageRole.USER
        )
        assertNotNull(candidate)
        assertEquals(MemoryCategory.PREFERENCES, candidate!!.category)
        assertTrue(candidate.confidence in 0.60f..0.85f)
    }

    @Test
    fun extractsProjectAndContext() {
        val candidate = extractor.extract(
            "My project is called TEJAS.",
            ChatMessageRole.USER
        )
        assertNotNull(candidate)
        assertEquals(MemoryCategory.PERSONAL_CONTEXT, candidate!!.category)
        assertEquals("Current Project", candidate.title)
    }

    @Test
    fun extractsOccupationAndLocation() {
        val occ = extractor.extract("I work as an Android developer.", ChatMessageRole.USER)
        assertNotNull(occ)
        assertEquals(MemoryCategory.PERSONAL_CONTEXT, occ!!.category)
        assertEquals("Occupation", occ.title)

        val loc = extractor.extract("I live in Pune.", ChatMessageRole.USER)
        assertNotNull(loc)
        assertEquals("Location", loc!!.title)
    }

    @Test
    fun extractsBirthdayAsImportantDate() {
        val candidate = extractor.extract("My birthday is October 12.", ChatMessageRole.USER)
        assertNotNull(candidate)
        assertEquals(MemoryCategory.IMPORTANT_DATES, candidate!!.category)
    }

    @Test
    fun rejectsAssistantAndSystemMessages() {
        assertNull(extractor.extract("I prefer concise answers.", ChatMessageRole.ASSISTANT))
        assertNull(extractor.extract("I prefer concise answers.", ChatMessageRole.SYSTEM))
    }

    @Test
    fun rejectsGreetingsQuestionsTransientAndUncertainStatements() {
        assertNull(extractor.extract("Hello there!", ChatMessageRole.USER))
        assertNull(extractor.extract("Thanks", ChatMessageRole.USER))
        assertNull(extractor.extract("What do I prefer?", ChatMessageRole.USER))
        assertNull(extractor.extract("I prefer short answers right now.", ChatMessageRole.USER))
        assertNull(extractor.extract("Maybe I prefer Kotlin.", ChatMessageRole.USER))
        assertNull(extractor.extract("Summarize my notes for me.", ChatMessageRole.USER))
    }

    @Test
    fun rejectsExplicitRememberCommandsFromPassiveExtraction() {
        assertNull(
            extractor.extract("Remember that I prefer concise answers.", ChatMessageRole.USER)
        )
    }

    @Test
    fun rejectsSensitiveOrMedicalDisclosures() {
        assertNull(
            extractor.extract("My password is superSecretValue123", ChatMessageRole.USER)
        )
        assertNull(
            extractor.extract("I prefer doctors after being diagnosed with asthma", ChatMessageRole.USER)
        )
    }
}


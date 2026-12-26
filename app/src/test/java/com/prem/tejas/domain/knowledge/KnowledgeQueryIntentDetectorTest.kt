package com.prem.tejas.domain.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeQueryIntentDetectorTest {

    private val detector = KnowledgeQueryIntentDetector()

    @Test
    fun detectsKnowledgeSeekingQueries() {
        assertEquals(
            KnowledgeQueryIntent.KNOWLEDGE_SEEKING,
            detector.detect("What does my resume say about my experience?")
        )
        assertEquals(
            KnowledgeQueryIntent.KNOWLEDGE_SEEKING,
            detector.detect("Find my notes about Android.")
        )
        assertEquals(
            KnowledgeQueryIntent.KNOWLEDGE_SEEKING,
            detector.detect("What did I write about my project?")
        )
        assertEquals(
            KnowledgeQueryIntent.KNOWLEDGE_SEEKING,
            detector.detect("Mere notes mein Android project ke baare mein kya hai?")
        )
        assertTrue(detector.shouldRetrieveKnowledge("Show my notes about Kotlin"))
    }

    @Test
    fun detectsAdjectiveBasedNaturalDocumentAndNoteQueries() {
        val positiveQueries = listOf(
            "Find my scanned PDF about notice period",
            "Show my saved PDF",
            "Check my imported document",
            "Read my recent notes",
            "Summarize my scanned document",
            "Find my PDF about architecture",
            "Find information in my notes about Kotlin",
            "What is in my recent work notes?"
        )
        for (query in positiveQueries) {
            assertEquals(
                "Expected KNOWLEDGE_SEEKING for: $query",
                KnowledgeQueryIntent.KNOWLEDGE_SEEKING,
                detector.detect(query)
            )
            assertTrue(
                "Expected shouldRetrieveKnowledge=true for: $query",
                detector.shouldRetrieveKnowledge(query)
            )
        }
    }

    @Test
    fun preventsFalsePositivesAndPreservesPrecedenceWithAdjectiveQueries() {
        assertEquals(KnowledgeQueryIntent.GENERAL_CHAT, detector.detect("What is a PDF file?"))
        assertEquals(KnowledgeQueryIntent.GENERAL_CHAT, detector.detect("Tell me about scanned barcodes"))
        assertEquals(KnowledgeQueryIntent.DEVICE_ACTION, detector.detect("Check battery while reading my recent notes"))
        assertEquals(KnowledgeQueryIntent.PRODUCTIVITY_ACTION, detector.detect("Set a reminder to check my recent notes"))
        assertEquals(KnowledgeQueryIntent.MEMORY_COMMAND, detector.detect("Remember that I prefer concise summaries from my scanned PDF"))
        assertEquals(KnowledgeQueryIntent.ONLINE_INFORMATION, detector.detect("Search the web for Kotlin PDF"))
        assertEquals(
            KnowledgeQueryIntent.CONFIRMATION_ONLY,
            detector.detect("Yes, save it", hasPendingMemoryConfirmation = true)
        )
    }

    @Test
    fun classifiesGeneralChatDeviceProductivityAndOnlineRequestsWithoutRag() {
        assertEquals(KnowledgeQueryIntent.GENERAL_CHAT, detector.detect("Hello TEJAS"))
        assertEquals(KnowledgeQueryIntent.GENERAL_CHAT, detector.detect("Tell me a joke"))
        assertEquals(KnowledgeQueryIntent.DEVICE_ACTION, detector.detect("What is my battery percentage?"))
        assertEquals(KnowledgeQueryIntent.DEVICE_ACTION, detector.detect("Check my Wi-Fi and bluetooth"))
        assertEquals(KnowledgeQueryIntent.PRODUCTIVITY_ACTION, detector.detect("Set a reminder for tomorrow"))
        assertEquals(KnowledgeQueryIntent.ONLINE_INFORMATION, detector.detect("What's the weather today?"))
        assertFalse(detector.shouldRetrieveKnowledge("Check my battery percentage"))
        assertFalse(detector.shouldRetrieveKnowledge("Hello TEJAS"))
    }

    @Test
    fun enforcesStrictPrecedenceForConfirmationAndMemoryCommands() {
        assertEquals(
            KnowledgeQueryIntent.CONFIRMATION_ONLY,
            detector.detect("Yes, save it", hasPendingMemoryConfirmation = true)
        )
        assertEquals(
            KnowledgeQueryIntent.CONFIRMATION_ONLY,
            detector.detect("Haan", hasPendingMemoryConfirmation = true)
        )
        assertEquals(
            KnowledgeQueryIntent.MEMORY_COMMAND,
            detector.detect("Remember that I prefer Kotlin")
        )
        assertEquals(
            KnowledgeQueryIntent.MEMORY_COMMAND,
            detector.detect("Remember that I prefer Kotlin", hasPendingMemoryConfirmation = true)
        )
        assertFalse(detector.shouldRetrieveKnowledge("Yes, save it", hasPendingMemoryConfirmation = true))
        assertFalse(detector.shouldRetrieveKnowledge("Remember that I prefer Kotlin"))
    }
}


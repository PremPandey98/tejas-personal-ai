package com.prem.tejas.domain.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeQueryNormalizerTest {

    private val normalizer = KnowledgeQueryNormalizer()

    @Test
    fun normalizesEnglishKnowledgeQueriesAndBuildsSafeFtsQueries() {
        val res = normalizer.normalize("What does my PDF say about my previous project?")
        assertEquals(listOf("pdf", "project"), res.meaningfulTokens)
        assertEquals("pdf* project*", res.primaryFtsQuery)
        assertEquals("pdf* OR project*", res.fallbackOrFtsQuery)
        assertFalse(res.isStopWordOnly)
    }

    @Test
    fun handlesHinglishAndUnicodeAndTechnicalTokens() {
        val hinglish = normalizer.normalize("Mere notes mein Android project ke baare mein kya hai?")
        assertEquals(listOf("notes", "android", "project"), hinglish.meaningfulTokens)
        assertEquals("notes* android* project*", hinglish.primaryFtsQuery)

        val qwen = normalizer.normalize("Find Qwen2.5 configuration.")
        assertTrue(qwen.meaningfulTokens.contains("qwen2"))
        assertTrue(qwen.meaningfulTokens.contains("configuration"))

        val efCore = normalizer.normalize("Search for EF Core migrations.")
        assertEquals(listOf("ef", "core", "migrations"), efCore.meaningfulTokens)

        val unicode = normalizer.normalize("मेरा प्रोजेक्ट Android")
        assertTrue(unicode.meaningfulTokens.contains("android"))
        assertNotNull(unicode.primaryFtsQuery)
    }

    @Test
    fun neutralizesFtsOperatorsAndHandlesStopWordsAndEmptyInput() {
        val op = normalizer.normalize("Android AND NOT OR NEAR Kotlin")
        assertEquals(listOf("android", "kotlin"), op.meaningfulTokens)
        assertEquals("android* kotlin*", op.primaryFtsQuery)

        val empty = normalizer.normalize("   ")
        assertNull(empty.primaryFtsQuery)
        assertNull(empty.fallbackOrFtsQuery)

        val stopOnly = normalizer.normalize("what is the for my")
        assertTrue(stopOnly.isStopWordOnly)
        assertNull(stopOnly.primaryFtsQuery)
        assertNull(stopOnly.fallbackOrFtsQuery)
    }

    @Test
    fun deduplicatesRepeatedTermsAndBoundsVeryLongQueries() {
        val dup = normalizer.normalize("resume resume RESUME experience")
        assertEquals(listOf("resume", "experience"), dup.meaningfulTokens)

        val longQuery = (1..30).joinToString(" ") { "term$it" }
        val bounded = normalizer.normalize(longQuery)
        assertEquals(KnowledgeQueryNormalizer.MAX_QUERY_TOKENS, bounded.meaningfulTokens.size)
        assertEquals(
            KnowledgeQueryNormalizer.MAX_FALLBACK_TOKENS,
            bounded.fallbackOrFtsQuery!!.split(" OR ").size
        )
    }

    @Test
    fun singleMeaningfulTermDoesNotProduceBroadOrFallback() {
        val single = normalizer.normalize("Find my resume.")
        assertEquals(listOf("resume"), single.meaningfulTokens)
        assertEquals("resume*", single.primaryFtsQuery)
        assertNull(single.fallbackOrFtsQuery)
    }
}


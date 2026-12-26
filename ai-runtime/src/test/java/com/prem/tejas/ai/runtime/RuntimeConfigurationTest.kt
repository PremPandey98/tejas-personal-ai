package com.prem.tejas.ai.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeConfigurationTest {

    @Test
    fun `default configuration reflects Phase 5_4_2 conversational sampling defaults`() {
        val cfg = RuntimeConfiguration(modelPath = "/tmp/model.gguf")
        assertEquals(2048, cfg.contextLength)
        assertEquals(4, cfg.threadCount)
        assertEquals(512, cfg.batchSize)
        assertEquals(512, cfg.maxOutputTokens)
        assertEquals(0.65f, cfg.temperature)
        assertEquals(0.9f, cfg.topP)
        assertEquals(40, cfg.sampling.topK)
        assertEquals(0.05f, cfg.sampling.minP)
        assertEquals(1.12f, cfg.sampling.repeatPenalty)
        assertEquals(128, cfg.sampling.repeatLastN)
        assertEquals(-1, cfg.seed)
    }

    @Test
    fun `explicit deterministic seed and sampling overrides are preserved`() {
        val custom = SamplingParameters(
            temperature = 0.0f,
            topP = 1.0f,
            repeatPenalty = 1.05f,
            repeatLastN = 256,
            seed = 12345
        )
        assertEquals(12345, custom.seed)
        assertEquals(1.05f, custom.repeatPenalty)
        assertEquals(256, custom.repeatLastN)
        assertEquals(0.0f, custom.temperature)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects seed below negative one`() {
        SamplingParameters(seed = -2)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects repeatPenalty above range`() {
        SamplingParameters(repeatPenalty = 2.5f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects negative repeatLastN`() {
        SamplingParameters(repeatLastN = -1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects context length below minimum`() {
        RuntimeConfiguration(contextLength = 128)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects zero thread count`() {
        RuntimeConfiguration(threadCount = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects maxOutputTokens exceeding contextLength`() {
        RuntimeConfiguration(contextLength = 512, maxOutputTokens = 1024)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects invalid temperature above range`() {
        RuntimeConfiguration(sampling = SamplingParameters(temperature = 2.5f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects zero topP`() {
        RuntimeConfiguration(sampling = SamplingParameters(topP = 0.0f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects blank grammar when provided`() {
        SamplingParameters(grammar = "   ")
    }

    @Test
    fun `requiresNativeReload detects structural load parameter changes`() {
        val base = RuntimeConfiguration(modelPath = "/models/a.gguf", contextLength = 2048, threadCount = 4)
        val samplingChangeOnly = base.copy(sampling = SamplingParameters(temperature = 0.7f))
        val contextChange = base.copy(contextLength = 4096)
        val modelChange = base.copy(modelPath = "/models/b.gguf")

        assertFalse(base.requiresNativeReload(samplingChangeOnly))
        assertTrue(base.requiresNativeReload(contextChange))
        assertTrue(base.requiresNativeReload(modelChange))
    }
}


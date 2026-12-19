package com.prem.tejas.ai.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetricsCalculatorTest {

    @Test
    fun `returns null speeds when counts or durations are non-actionable`() {
        assertNull(MetricsCalculator.computePromptTokensPerSec(0, 100.0))
        assertNull(MetricsCalculator.computePromptTokensPerSec(512, 0.0))
        assertNull(MetricsCalculator.computeGenerationTokensPerSec(0, 100.0))
        assertNull(MetricsCalculator.computeGenerationTokensPerSec(1, 100.0))
        assertNull(MetricsCalculator.computeGenerationTokensPerSec(10, 0.0))
    }

    @Test
    fun `computes separate prefill and decode tokens per second accurately`() {
        val ppTps = MetricsCalculator.computePromptTokensPerSec(512, 4621.0)!!
        val tgTps = MetricsCalculator.computeGenerationTokensPerSec(128, 7122.0)!!

        assertEquals(110.7985, ppTps, 0.01)
        assertEquals(17.8320, tgTps, 0.01)
    }
}


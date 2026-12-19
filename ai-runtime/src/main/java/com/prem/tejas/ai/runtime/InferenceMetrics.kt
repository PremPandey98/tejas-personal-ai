package com.prem.tejas.ai.runtime

/**
 * Telemetry snapshot for the latest model load and inference execution.
 *
 * Unavailable counters are explicitly `null` rather than estimated or hardcoded.
 */
data class InferenceMetrics(
    val modelPath: String,
    val requestId: String?,
    val modelLoadDurationMs: Double,
    val contextInitDurationMs: Double,
    val timeToFirstTokenMs: Double?,
    val promptTokenCount: Int,
    val generatedTokenCount: Int,
    val promptEvalDurationMs: Double,
    val generationDurationMs: Double,
    val totalDurationMs: Double,
    val promptProcessingSpeedTokPerSec: Double?,
    val generationSpeedTokPerSec: Double?,
    val peakRssBytes: Long?,
    val currentRssBytes: Long?,
    val availableSystemMemoryBytesAfter: Long?,
    val finishReason: FinishReason?
)

/** Pure deterministic metrics calculation keeping prefill, TTFT, and decode speeds strictly separate. */
object MetricsCalculator {

    /**
     * Computes prompt-processing throughput (`promptTokenCount / promptEvalDurationMs`) or `null`
     * when prompt timing/tokens are not meaningful.
     */
    fun computePromptTokensPerSec(promptTokenCount: Int, promptEvalDurationMs: Double): Double? {
        if (promptTokenCount <= 0 || promptEvalDurationMs <= 0.0) return null
        return (promptTokenCount * 1000.0) / promptEvalDurationMs
    }

    /**
     * Computes decode token generation speed across generated tokens after the first sampled token
     * (`(generatedTokenCount - 1) / generationDurationMs`), matching Task 5.1 llama.cpp semantics
     * when TTFT includes sampling of the first token. Returns `null` if <= 1 token or non-positive duration.
     */
    fun computeGenerationTokensPerSec(generatedTokenCount: Int, generationDurationMs: Double): Double? {
        if (generatedTokenCount <= 1 || generationDurationMs <= 0.0) return null
        return ((generatedTokenCount - 1) * 1000.0) / generationDurationMs
    }
}


package com.prem.tejas.ai.runtime

/**
 * Sampling controls for GGUF text generation.
 *
 * Defaults are tuned for conversational stability on small quantized models (Phase 5.4.2):
 * `temperature = 0.65f`, `topK = 40`, `topP = 0.9f`, `minP = 0.05f`, `repeatPenalty = 1.12f`,
 * `repeatLastN = 128`, `seed = -1` (non-deterministic random seed via `LLAMA_DEFAULT_SEED`).
 * Pass an explicit non-negative [seed] for deterministic tests/benchmarks, or `temperature = 0f`
 * for greedy decoding.
 */
data class SamplingParameters(
    val temperature: Float = 0.65f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val minP: Float = 0.05f,
    val repeatPenalty: Float = 1.12f,
    val repeatLastN: Int = 128,
    val seed: Int = DEFAULT_SEED,
    val grammar: String? = null,
    val grammarRoot: String = "root"
) {
    init {
        validate()
    }

    /** Validates all sampling bounds eagerly so invalid configs fail fast. */
    fun validate() {
        require(!temperature.isNaN() && temperature in 0.0f..2.0f) {
            "temperature must be in [0.0, 2.0], got $temperature"
        }
        require(!topP.isNaN() && topP > 0.0f && topP <= 1.0f) {
            "topP must be in (0.0, 1.0], got $topP"
        }
        require(topK in 0..1000) {
            "topK must be in [0, 1000], got $topK"
        }
        require(!minP.isNaN() && minP in 0.0f..1.0f) {
            "minP must be in [0.0, 1.0], got $minP"
        }
        require(!repeatPenalty.isNaN() && repeatPenalty in 0.5f..2.0f) {
            "repeatPenalty must be in [0.5, 2.0], got $repeatPenalty"
        }
        require(repeatLastN in 0..4096) {
            "repeatLastN must be in [0, 4096], got $repeatLastN"
        }
        require(seed >= -1) {
            "seed must be >= -1 (-1 for non-deterministic seed), got $seed"
        }
        if (grammar != null) {
            require(grammar.isNotBlank()) { "grammar must not be blank when specified" }
            require(grammarRoot.isNotBlank()) { "grammarRoot must not be blank when grammar is set" }
        }
    }

    companion object {
        const val DEFAULT_SEED: Int = -1
    }
}

/**
 * Validated runtime configuration for [LocalModelRuntime].
 *
 * Task 5.1 baseline defaults for Snapdragon 8+ Gen 1 (`SM8475`):
 * - CPU execution only (`useGpu = false`)
 * - `4` inference threads (`threadCount = 4`)
 * - `2048` default context window (`4096` optional within device RAM/thermal budget)
 */
data class RuntimeConfiguration(
    val modelPath: String = "",
    val contextLength: Int = DEFAULT_CONTEXT_LENGTH,
    val threadCount: Int = DEFAULT_THREAD_COUNT,
    val batchSize: Int = DEFAULT_BATCH_SIZE,
    val maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
    val sampling: SamplingParameters = SamplingParameters(),
    val useMmap: Boolean = true,
    val flashAttentionAuto: Boolean = true,
    val minAvailableMemoryBytes: Long = DEFAULT_MIN_AVAILABLE_MEMORY_BYTES
) {
    init {
        validate()
    }

    /** Convenience secondary properties for direct access without nested sampling lookup. */
    val temperature: Float get() = sampling.temperature
    val topP: Float get() = sampling.topP
    val seed: Int get() = sampling.seed

    /** Validates configuration bounds before touching native memory. */
    fun validate() {
        require(contextLength in MIN_CONTEXT_LENGTH..MAX_CONTEXT_LENGTH) {
            "contextLength must be in [$MIN_CONTEXT_LENGTH, $MAX_CONTEXT_LENGTH], got $contextLength"
        }
        require(threadCount in MIN_THREADS..MAX_THREADS) {
            "threadCount must be in [$MIN_THREADS, $MAX_THREADS], got $threadCount"
        }
        require(batchSize in MIN_BATCH_SIZE..contextLength) {
            "batchSize must be in [$MIN_BATCH_SIZE, contextLength=$contextLength], got $batchSize"
        }
        require(maxOutputTokens in 1..contextLength) {
            "maxOutputTokens must be in [1, contextLength=$contextLength], got $maxOutputTokens"
        }
        require(minAvailableMemoryBytes >= 0L) {
            "minAvailableMemoryBytes must be >= 0, got $minAvailableMemoryBytes"
        }
        sampling.validate()
    }

    /** Returns a copy bound to [resolvedModelPath] and validated. */
    fun withModelPath(resolvedModelPath: String): RuntimeConfiguration {
        require(resolvedModelPath.isNotBlank()) { "modelPath must not be blank" }
        return copy(modelPath = resolvedModelPath)
    }

    /** Checks whether reloading requires tearing down and recreating the native model/context. */
    internal fun requiresNativeReload(other: RuntimeConfiguration): Boolean =
        modelPath != other.modelPath ||
            contextLength != other.contextLength ||
            threadCount != other.threadCount ||
            batchSize != other.batchSize ||
            useMmap != other.useMmap ||
            flashAttentionAuto != other.flashAttentionAuto

    companion object {
        const val MIN_CONTEXT_LENGTH: Int = 256
        const val MAX_CONTEXT_LENGTH: Int = 32768
        const val DEFAULT_CONTEXT_LENGTH: Int = 2048
        const val OPTIONAL_EXTENDED_CONTEXT_LENGTH: Int = 4096

        const val MIN_THREADS: Int = 1
        const val MAX_THREADS: Int = 16
        const val DEFAULT_THREAD_COUNT: Int = 4

        const val MIN_BATCH_SIZE: Int = 32
        const val DEFAULT_BATCH_SIZE: Int = 512

        const val DEFAULT_MAX_OUTPUT_TOKENS: Int = 512

        // Conservative 2.4 GiB floor before loading a ~1.04 GiB Q4_K_M model (~2.08 GiB peak VmHWM).
        const val DEFAULT_MIN_AVAILABLE_MEMORY_BYTES: Long = 2_400_000_000L
    }
}


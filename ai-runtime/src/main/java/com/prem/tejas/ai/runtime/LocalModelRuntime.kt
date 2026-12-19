package com.prem.tejas.ai.runtime

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Core interface for isolated offline local LLM execution in TEJAS.
 *
 * Implementations enforce:
 * - Only one loaded large model resident in RAM at a time.
 * - Single active generation stream per runtime instance.
 * - Native cancellation propagation without waiting exclusively on coroutine cancellation.
 * - Deterministic resource cleanup via [close].
 */
interface LocalModelRuntime : AutoCloseable {

    /** Hot state stream reflecting lifecycle transitions across init, generation, cancellation, error, and close. */
    val runtimeState: StateFlow<RuntimeState>

    /**
     * Loads and prepares the GGUF model at [modelPath] according to [configuration].
     *
     * Avoids redundant reloads when the identical model and load configuration are already active,
     * and releases any prior model before loading a different one.
     */
    suspend fun initialize(
        modelPath: String,
        configuration: RuntimeConfiguration = RuntimeConfiguration(modelPath = modelPath)
    ): RuntimeInitResult

    /**
     * Executes offline streaming generation for [request].
     *
     * Rejects concurrent requests while already generating and propagates cancellation immediately to native code.
     */
    fun generate(request: GenerationRequest): Flow<Token>

    /**
     * Signals the native runtime to abort any active initialization or generation as soon as possible.
     */
    suspend fun cancel()

    /** Returns the instantaneous [RuntimeState]. */
    fun getRuntimeState(): RuntimeState

    /** Returns the most recent [InferenceMetrics] snapshot, or `null` if no model/inference has recorded metrics yet. */
    fun getInferenceMetrics(): InferenceMetrics?

    /** Safely cancels active work (if any) and releases all native model and context memory. Idempotent. */
    override fun close()
}


# TEJAS Phase 5 — `:ai-runtime` Local LLM Inference Engine (Task 5.2)

## 1. Runtime Architecture

The `:ai-runtime` Android library module (`com.prem.tejas.ai.runtime`) provides an isolated, offline-only local inference engine separated cleanly from `:app` UI, Room persistence, and Android automation modules.

### Module & Package Structure
- **`com.prem.tejas.ai.runtime`**
  - [`LocalModelRuntime`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/LocalModelRuntime.kt): `AutoCloseable` public interface exposing `runtimeState: StateFlow<RuntimeState>`, `initialize(...)`, `generate(...): Flow<Token>`, `cancel()`, `getRuntimeState()`, `getInferenceMetrics()`, and `close()`.
  - [`RuntimeConfiguration`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/RuntimeConfiguration.kt) & `SamplingParameters`: Eagerly validated inference and sampling bounds (`contextLength = 2048` default / `4096` optional, `threadCount = 4`, `batchSize = 512`, `maxOutputTokens = 512`, `temperature`, `topP`, `topK`, `minP`, `repeatPenalty`, `seed`, `grammar`, `minAvailableMemoryBytes = 2,400,000,000L`).
  - [`GenerationRequest`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/GenerationRequest.kt): Structured prompt (`systemPrompt`, optional `conversationHistory` of `ChatMessage`, `userPrompt`), per-request token/sampling overrides, and context-window validation.
  - [`RuntimeState`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/RuntimeState.kt): `Uninitialized`, `Initializing`, `Ready`, `Generating`, `Cancelling`, `Error`, `Closed` plus structured `RuntimeInitResult` and `RuntimeErrorCode`.
  - [`Token`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/Token.kt): Streamed text piece, token ID, monotonic index, `isFinal`, and `FinishReason` (`EOS`, `MAX_TOKENS`, `CONTEXT_LIMIT`, `CANCELLED`, `ERROR`).
  - [`InferenceMetrics`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/InferenceMetrics.kt) & `MetricsCalculator`: Strictly separated load duration, context init duration, TTFT, prompt token count & prefill speed (`tok/s`), generated token count & decode speed (`tok/s`), and process RSS/available RAM (`null` when unavailable).
- **`com.prem.tejas.ai.runtime.validation`**
  - [`ModelFileValidator`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/validation/ModelFileValidator.kt): Verifies existence, regular file, read access, minimum size, `GGUF` magic header (`0x47 0x47 0x55 0x46`), supported versions (`1..3`), and valid tensor/KV counts before native allocation.
- **`com.prem.tejas.ai.runtime.memory`**
  - [`MemoryAvailabilityProvider`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/memory/MemoryAvailabilityProvider.kt) / `AndroidMemoryAvailabilityProvider`: Reads `ActivityManager.MemoryInfo.availMem` and `/proc/self/status` (`VmHWM`, `VmRSS`).
- **`com.prem.tejas.ai.runtime.nativebridge`**
  - [`LlamaNativeEngine`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/nativebridge/LlamaNativeBridge.kt) & `JniLlamaNativeBridge`: JNI seam loading `libtejas_llama.so` without passing unsafe JNI references across threads.
- **`com.prem.tejas.ai.runtime.engine`**
  - [`LlamaCppLocalModelRuntime`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/engine/LlamaCppLocalModelRuntime.kt): Thread-safe production implementation enforcing single-resident-model policy and single active generation.
- **`com.prem.tejas.ai.runtime.di`**
  - [`AiRuntimeModule`](../ai-runtime/src/main/java/com/prem/tejas/ai/runtime/di/AiRuntimeModule.kt): Hilt `@Singleton` bindings for `LocalModelRuntime`, `MemoryAvailabilityProvider`, `ModelFileValidator`, and `LlamaNativeEngine`.

---

## 2. Native Build Configuration

Configured in [`ai-runtime/build.gradle.kts`](../ai-runtime/build.gradle.kts) and [`ai-runtime/src/main/cpp/CMakeLists.txt`](../ai-runtime/src/main/cpp/CMakeLists.txt):
- **NDK:** `28.2.13676358`, `minSdk = 26`, `ANDROID_STL = c++_shared`, ABI filter `arm64-v8a` only.
- **CMake:** `3.31.6`, `-DCMAKE_BUILD_TYPE=Release` passed even in `debug` app builds so `llama.cpp`, `ggml-cpu`, and KleidiAI run with full `-O3` optimizations instead of `-O0`.
- **Target CPU ISA:** `GGML_CPU=ON`, `GGML_CPU_ARM_ARCH="armv8.2-a+dotprod+i8mm+fp16"`, `GGML_CPU_KLEIDIAI=ON`, `GGML_CPU_REPACK=ON`.
- **Disabled Backends & Bloat:** `GGML_OPENCL=OFF`, `GGML_VULKAN=OFF`, `GGML_CUDA=OFF`, `GGML_METAL=OFF`, `GGML_RPC=OFF`, `GGML_OPENMP=OFF`, `GGML_LLAMAFILE=OFF`, `LLAMA_BUILD_TESTS=OFF`, `LLAMA_BUILD_EXAMPLES=OFF`, `LLAMA_BUILD_TOOLS=OFF`, `LLAMA_BUILD_SERVER=OFF`, `LLAMA_BUILD_COMMON=OFF`, `LLAMA_CURL=OFF`.
- **Output Binary:** Self-contained `libtejas_llama.so` (~`5.87 MiB` in `app-debug.apk` `lib/arm64-v8a/`).

---

## 3. Pinned Upstream Sources & Third-Party License Notices

| Dependency | Pinned Source / Version | Verification Hash | License |
|---|---|---|---|
| **llama.cpp** | `https://github.com/ggml-org/llama.cpp` tag `v1.1.1`, commit `1579b02545274244eb159d204218d8dfab37baf0` | Archive SHA-256: `4dbb399c78926173db017bf6305c2293193d6701def327ecb886790ec8016862` | **MIT License** (Copyright (c) 2023-2026 The ggml authors) |
| **KleidiAI** *(fetched by llama.cpp `ggml-cpu` CMake)* | `https://github.com/ARM-software/kleidiai` tag `v1.32.0` (`kleidiai-v1.32.0-src.tar.gz`) | Archive MD5: `05f1953428ffe8e8c7f585dc6d508887` | **Apache License 2.0** (Copyright 2024-2026 Arm Limited and contributors) |

Attribution requirement: Retain MIT copyright/permission notices for `llama.cpp` (`ggml-org/llama.cpp`) and Apache-2.0 notices for `Arm KleidiAI` in application third-party license disclosures. Model weights are external user/app-managed files (`Qwen2.5-1.5B-Instruct`: Apache-2.0; `Llama-3.2-1B-Instruct`: Llama 3.2 Community License — never bundled into APK assets).

---

## 4. JNI API Design & Memory Safety

Native files: [`tejas_llama_engine.hpp`](../ai-runtime/src/main/cpp/tejas_llama_engine.hpp), [`tejas_llama_engine.cpp`](../ai-runtime/src/main/cpp/tejas_llama_engine.cpp), [`tejas_llama_jni.cpp`](../ai-runtime/src/main/cpp/tejas_llama_jni.cpp).

- **Handle Isolation:** `TejasLlamaHandle` owns `llama_model*`, `llama_context*`, `std::mutex lifecycle_mutex_`, and `std::atomic<bool> cancel_requested_`. An opaque `jlong` pointer is held atomically in `LlamaCppLocalModelRuntime`.
- **Thread-Safe JNI References:** No `JNIEnv*` or local references are cached across threads. Each JNI call resolves methods using the invoking thread's `JNIEnv*`. Per-token `jbyteArray` emission is scoped inside `PushLocalFrame(4)` / `PopLocalFrame(nullptr)` to prevent ART local reference table overflow on long sequences and avoid ART Modified UTF-8 issues on supplementary emojis / multi-byte scripts.
- **Incremental UTF-8 Streaming:** Incomplete trailing multi-byte sequences across BPE token pieces (e.g., Devanagari or 4-byte emojis) are buffered in `pending_utf8` and emitted only when complete.
- **Stateless Request Isolation:** `llama_memory_clear(llama_get_memory(ctx), true)` resets KV state cleanly before each standalone `GenerationRequest`.

---

## 5. Lifecycle, Streaming, Cancellation & Error Handling

### Model Loading Lifecycle
1. Guards against active generation (`RUNTIME_BUSY`).
2. Validates `RuntimeConfiguration` bounds (`INVALID_CONFIGURATION`).
3. Validates file path & GGUF header (`MODEL_NOT_FOUND`, `INVALID_MODEL_FILE`, `MODEL_UNREADABLE`).
4. Deduplicates reloads: identical canonical path + structural load config returns `RuntimeInitResult.AlreadyLoaded` without reallocating.
5. Unloads any prior resident model before allocating the next one (enforcing single-model residency).
6. Checks `MemoryAvailabilityProvider.getAvailableSystemMemoryBytes()` against `max(minAvailableMemoryBytes, fileSizeBytes)` (`INSUFFICIENT_MEMORY`).
7. Loads model & context natively (`Initializing -> Ready`). If `cancel()` is invoked during init, `llama_model_params.progress_callback` aborts loading and frees partial allocations safely (`CANCELLED`).

### Streaming & Cancellation
- `generate()` executes on `ioDispatcher` inside `channelFlow`, emitting each UTF-8 token chunk immediately as `NativeTokenSink.onToken` fires.
- Concurrent `generate()` calls fail fast with `AiRuntimeException(RUNTIME_BUSY)` without disturbing the active stream.
- Calling `cancel()`, terminating downstream collection (`flow.take(k)`), or calling `close()` sets the native `std::atomic<bool> cancel_requested_` flag immediately:
  - `llama_context_params.abort_callback` aborts active GGML graph compute (`llama_process`) cleanly during prefill or decode.
  - Prompt prefill checks `cancel_requested_` in `<= 128`-token sub-chunks.
  - Decode loop checks `cancel_requested_` before and after every token step.
- `close()` signals native cancellation, waits on `activeGenerationLatch` (`CountDownLatch`) for C++ unwind before calling `nativeReleaseHandle`, transitions to `RuntimeState.Closed`, and is idempotent. Calling `initialize()` after `close()` reloads cleanly.

### Error Handling
No invalid file path, corrupt GGUF, insufficient RAM condition, invalid config, or native error throws uncaught native crashes; failures map to `RuntimeErrorCode` + `RuntimeState.Error` (recoverable on next valid `initialize()`) or `AiRuntimeException`.

---

## 6. Executing Tests

```powershell
# 1. Pure JVM unit tests for :ai-runtime (32 tests, fake native engine + GGUF validator + metrics)
.\gradlew.bat :ai-runtime:testDebugUnitTest --no-daemon

# 2. Full existing :app regression unit test suite (235 tests across 54 suites)
.\gradlew.bat :app:testMigrationTestUnitTest --no-daemon

# 3. Build Debug APK (includes lib/arm64-v8a/libtejas_llama.so)
.\gradlew.bat :app:assembleDebug --no-daemon

# 4. Physical-device JNI + GGUF instrumentation test (optional external staged GGUF via -e tejasModelPath)
.\gradlew.bat :ai-runtime:assembleDebugAndroidTest --no-daemon
adb shell am instrument -w -r -e class com.prem.tejas.ai.runtime.LlamaNativeEngineInstrumentedTest com.prem.tejas.ai.runtime.test/androidx.test.runner.AndroidJUnitRunner
```

---

## 7. Known Limitations (Scoped Out Until Tasks 5.3 / 5.9)
- Dynamic model catalogue, SHA-256 download/import verification UI, and runtime model switching policies belong to **Task 5.3**.
- Dynamic thermal/battery/RAM throttling (`ResourceManager`) belongs to **Task 5.9**; Task 5.2 includes only the configurable `minAvailableMemoryBytes` admission floor.
- `minAvailableMemoryBytes` uses `ActivityManager.MemoryInfo.availMem`, which is intentionally not a hard OS swap/LMK guarantee if external apps spike RAM concurrently during inference.
- `use_mmap` maps to `LLAMA_LOAD_MODE_AUTO` vs `LLAMA_LOAD_MODE_NONE` in `llama.cpp v1.1.1`.
- Zero-shot GBNF grammar constraints on Qwen2.5-1.5B remain supported via `SamplingParameters.grammar`, subject to the ~2x decode slowdown measured in Task 5.1.


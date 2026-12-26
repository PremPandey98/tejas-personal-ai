#pragma once

#include "llama.h"

#include <atomic>
#include <cstdint>
#include <functional>
#include <mutex>
#include <string>
#include <vector>

namespace tejas::llama_runtime {

enum class FinishReasonCode : int32_t {
    EOS = 0,
    MAX_TOKENS = 1,
    CONTEXT_LIMIT = 2,
    CANCELLED = 3,
    ERROR = 4
};

struct ChatMessageInput {
    std::string role;
    std::string content;
};

struct SamplingConfigInput {
    float temperature = 0.65f;
    float top_p = 0.9f;
    int32_t top_k = 40;
    float min_p = 0.05f;
    float repeat_penalty = 1.12f;
    int32_t repeat_last_n = 128;
    int32_t seed = -1;
    std::string grammar;
    std::string grammar_root = "root";
};

struct ModelMetadataResult {
    bool ok = false;
    int32_t error_code = 0; // 0=ok, 1=cancelled, 2=load_failed
    std::string error_message;
    int32_t vocab_size = 0;
    int32_t trained_context_length = 0;
    bool has_chat_template = false;
    bool kleidiai_enabled = false;
    double model_load_duration_ms = 0.0;
    double context_init_duration_ms = 0.0;
};

struct GenerationSummaryResult {
    int32_t prompt_token_count = 0;
    int32_t generated_token_count = 0;
    bool has_first_token = false;
    double time_to_first_token_ms = -1.0;
    double prompt_eval_duration_ms = 0.0;
    double generation_duration_ms = 0.0;
    double total_duration_ms = 0.0;
    FinishReasonCode finish_reason = FinishReasonCode::ERROR;
    int64_t peak_rss_bytes = -1;
    int64_t current_rss_bytes = -1;
    std::string error_message;
};

using TokenCallback = std::function<bool(const uint8_t * bytes, size_t len, int32_t token_id, int32_t index)>;

class TejasLlamaHandle {
public:
    TejasLlamaHandle();
    ~TejasLlamaHandle();

    TejasLlamaHandle(const TejasLlamaHandle &) = delete;
    TejasLlamaHandle & operator=(const TejasLlamaHandle &) = delete;

    ModelMetadataResult load_model(
        const std::string & model_path,
        int32_t n_ctx,
        int32_t n_threads,
        int32_t n_batch,
        bool use_mmap,
        bool flash_attn_auto
    );

    GenerationSummaryResult generate(
        const std::vector<ChatMessageInput> & messages,
        int32_t max_output_tokens,
        const SamplingConfigInput & sampling,
        const TokenCallback & on_token
    );

    void request_cancel();
    void reset_cancel();
    void release_resources();

private:
    std::mutex lifecycle_mutex_;
    std::atomic<bool> cancel_requested_{false};
    llama_model * model_ = nullptr;
    llama_context * ctx_ = nullptr;
    int32_t n_ctx_ = 2048;
    int32_t n_threads_ = 4;
    int32_t n_batch_ = 512;
};

} // namespace tejas::llama_runtime


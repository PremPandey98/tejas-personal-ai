#include "tejas_llama_engine.hpp"

#include <android/log.h>

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <memory>
#include <mutex>
#include <random>

namespace tejas::llama_runtime {

namespace {

constexpr const char * kLogTag = "TejasLlamaNative";
using SteadyClock = std::chrono::steady_clock;

std::once_flag g_backend_init_once;

void ensure_llama_backend_initialized() {
    std::call_once(g_backend_init_once, []() {
        llama_log_set([](enum ggml_log_level level, const char * text, void *) {
            if (level >= GGML_LOG_LEVEL_ERROR && text != nullptr) {
                __android_log_print(ANDROID_LOG_ERROR, kLogTag, "%s", text);
            }
        }, nullptr);
        llama_backend_init();
    });
}

double elapsed_ms(SteadyClock::time_point t0, SteadyClock::time_point t1) {
    return std::chrono::duration<double, std::milli>(t1 - t0).count();
}

int64_t read_proc_status_bytes(const char * key) {
    std::ifstream f("/proc/self/status");
    if (!f) {
        return -1;
    }
    std::string line;
    const size_t key_len = std::strlen(key);
    while (std::getline(f, line)) {
        if (line.rfind(key, 0) == 0) {
            long kb = 0;
            if (std::sscanf(line.c_str() + key_len, "%ld", &kb) == 1 && kb >= 0) {
                return static_cast<int64_t>(kb) * 1024LL;
            }
        }
    }
    return -1;
}

bool on_model_load_progress(float /*progress*/, void * user_data) {
    auto * cancel_flag = static_cast<std::atomic<bool> *>(user_data);
    return !cancel_flag->load(std::memory_order_acquire);
}

bool on_eval_abort(void * user_data) {
    auto * cancel_flag = static_cast<std::atomic<bool> *>(user_data);
    return cancel_flag->load(std::memory_order_acquire);
}

size_t utf8_char_expected_len(uint8_t lead) {
    if ((lead & 0x80) == 0x00) return 1;
    if ((lead & 0xE0) == 0xC0) return 2;
    if ((lead & 0xF0) == 0xE0) return 3;
    if ((lead & 0xF8) == 0xF0) return 4;
    return 1;
}

// Extracts only complete UTF-8 scalar sequences from buffer, keeping any trailing partial sequence.
std::string pop_complete_utf8(std::string & pending) {
    if (pending.empty()) {
        return {};
    }
    size_t valid_end = 0;
    size_t pos = 0;
    const size_t total = pending.size();
    while (pos < total) {
        const size_t seq_len = utf8_char_expected_len(static_cast<uint8_t>(pending[pos]));
        if (pos + seq_len <= total) {
            pos += seq_len;
            valid_end = pos;
        } else {
            break;
        }
    }
    if (valid_end == 0) {
        return {};
    }
    std::string out = pending.substr(0, valid_end);
    pending.erase(0, valid_end);
    return out;
}

std::string format_chat_prompt(
    const llama_model * model,
    const std::vector<ChatMessageInput> & messages
) {
    const char * tmpl = llama_model_chat_template(model, nullptr);
    std::vector<llama_chat_message> c_msgs;
    c_msgs.reserve(messages.size());
    for (const auto & msg : messages) {
        c_msgs.push_back({msg.role.c_str(), msg.content.c_str()});
    }

    size_t est_size = 512;
    for (const auto & msg : messages) {
        est_size += msg.content.size() * 2 + 64;
    }
    std::vector<char> buf(est_size);
    int32_t len = llama_chat_apply_template(
        tmpl,
        c_msgs.data(),
        c_msgs.size(),
        true,
        buf.data(),
        static_cast<int32_t>(buf.size())
    );
    if (len > static_cast<int32_t>(buf.size())) {
        buf.resize(static_cast<size_t>(len) + 32);
        len = llama_chat_apply_template(
            tmpl,
            c_msgs.data(),
            c_msgs.size(),
            true,
            buf.data(),
            static_cast<int32_t>(buf.size())
        );
    }

    if (len > 0) {
        return std::string(buf.data(), static_cast<size_t>(len));
    }

    // Fallback ChatML-neutral formatting when GGUF omits an embedded template.
    std::string fallback;
    for (const auto & msg : messages) {
        fallback += msg.role;
        fallback += ": ";
        fallback += msg.content;
        fallback += "\n";
    }
    fallback += "assistant: ";
    return fallback;
}

void batch_set_tokens(llama_batch_ext * batch, const llama_token * tokens, int32_t n_tokens, llama_pos pos_0) {
    llama_batch_ext_clear(batch);
    for (int32_t i = 0; i < n_tokens; ++i) {
        const int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
        const llama_pos pos = pos_0 + i;
        llama_batch_ext_set_pos(batch, idx, &pos);
    }
    llama_batch_ext_set_output_logits(batch, n_tokens - 1, true);
}

struct SamplerDeleter {
    void operator()(llama_sampler * s) const {
        if (s != nullptr) {
            llama_sampler_free(s);
        }
    }
};

struct BatchExtDeleter {
    void operator()(llama_batch_ext * b) const {
        if (b != nullptr) {
            llama_batch_ext_free(b);
        }
    }
};

} // namespace

TejasLlamaHandle::TejasLlamaHandle() = default;

TejasLlamaHandle::~TejasLlamaHandle() {
    release_resources();
}

void TejasLlamaHandle::request_cancel() {
    cancel_requested_.store(true, std::memory_order_release);
}

void TejasLlamaHandle::reset_cancel() {
    cancel_requested_.store(false, std::memory_order_release);
}

void TejasLlamaHandle::release_resources() {
    cancel_requested_.store(true, std::memory_order_release);
    std::lock_guard<std::mutex> lock(lifecycle_mutex_);
    if (ctx_ != nullptr) {
        llama_free(ctx_);
        ctx_ = nullptr;
    }
    if (model_ != nullptr) {
        llama_model_free(model_);
        model_ = nullptr;
    }
}

ModelMetadataResult TejasLlamaHandle::load_model(
    const std::string & model_path,
    int32_t n_ctx,
    int32_t n_threads,
    int32_t n_batch,
    bool use_mmap,
    bool flash_attn_auto
) {
    ModelMetadataResult result;
    result.kleidiai_enabled = (TEJAS_KLEIDIAI_ENABLED != 0);

    std::lock_guard<std::mutex> lock(lifecycle_mutex_);

    if (ctx_ != nullptr) {
        llama_free(ctx_);
        ctx_ = nullptr;
    }
    if (model_ != nullptr) {
        llama_model_free(model_);
        model_ = nullptr;
    }

    if (cancel_requested_.load(std::memory_order_acquire)) {
        result.error_code = 1;
        result.error_message = "Initialization cancelled before loading.";
        return result;
    }

    ensure_llama_backend_initialized();

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0; // Approved CPU-only execution.
    mparams.load_mode = use_mmap ? LLAMA_LOAD_MODE_AUTO : LLAMA_LOAD_MODE_NONE;
    mparams.progress_callback = on_model_load_progress;
    mparams.progress_callback_user_data = &cancel_requested_;

    const auto t_load_0 = SteadyClock::now();
    llama_model * loaded_model = llama_model_load_from_file(model_path.c_str(), mparams);
    const auto t_load_1 = SteadyClock::now();
    result.model_load_duration_ms = elapsed_ms(t_load_0, t_load_1);

    if (cancel_requested_.load(std::memory_order_acquire)) {
        if (loaded_model != nullptr) {
            llama_model_free(loaded_model);
        }
        result.error_code = 1;
        result.error_message = "Model load cancelled.";
        return result;
    }

    if (loaded_model == nullptr) {
        result.error_code = 2;
        result.error_message = "llama_model_load_from_file failed for path: " + model_path;
        return result;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(n_ctx);
    cparams.n_batch = static_cast<uint32_t>(n_batch);
    cparams.n_ubatch = static_cast<uint32_t>(n_batch);
    cparams.n_threads = n_threads;
    cparams.n_threads_batch = n_threads;
    cparams.flash_attn_type = flash_attn_auto ? LLAMA_FLASH_ATTN_TYPE_AUTO : LLAMA_FLASH_ATTN_TYPE_DISABLED;
    cparams.abort_callback = on_eval_abort;
    cparams.abort_callback_data = &cancel_requested_;

    const auto t_ctx_0 = SteadyClock::now();
    llama_context * created_ctx = llama_init_from_model(loaded_model, cparams);
    const auto t_ctx_1 = SteadyClock::now();
    result.context_init_duration_ms = elapsed_ms(t_ctx_0, t_ctx_1);

    if (cancel_requested_.load(std::memory_order_acquire)) {
        if (created_ctx != nullptr) {
            llama_free(created_ctx);
        }
        llama_model_free(loaded_model);
        result.error_code = 1;
        result.error_message = "Context initialization cancelled.";
        return result;
    }

    if (created_ctx == nullptr) {
        llama_model_free(loaded_model);
        result.error_code = 2;
        result.error_message = "llama_init_from_model failed for requested context length.";
        return result;
    }

    model_ = loaded_model;
    ctx_ = created_ctx;
    n_ctx_ = n_ctx;
    n_threads_ = n_threads;
    n_batch_ = n_batch;

    const llama_vocab * vocab = llama_model_get_vocab(model_);
    result.vocab_size = vocab != nullptr ? llama_vocab_n_tokens(vocab) : 0;
    result.trained_context_length = llama_model_n_ctx_train(model_);
    result.has_chat_template = llama_model_chat_template(model_, nullptr) != nullptr;
    result.ok = true;
    return result;
}

GenerationSummaryResult TejasLlamaHandle::generate(
    const std::vector<ChatMessageInput> & messages,
    int32_t max_output_tokens,
    const SamplingConfigInput & sampling,
    const TokenCallback & on_token
) {
    GenerationSummaryResult summary;
    std::lock_guard<std::mutex> lock(lifecycle_mutex_);

    const auto t_start = SteadyClock::now();

    if (model_ == nullptr || ctx_ == nullptr) {
        summary.finish_reason = FinishReasonCode::ERROR;
        summary.error_message = "Native model/context is not initialized.";
        return summary;
    }

    if (cancel_requested_.load(std::memory_order_acquire)) {
        summary.finish_reason = FinishReasonCode::CANCELLED;
        summary.total_duration_ms = elapsed_ms(t_start, SteadyClock::now());
        return summary;
    }

    // Clear KV state so each standalone GenerationRequest runs cleanly with pos starting at 0.
    llama_memory_t mem = llama_get_memory(ctx_);
    if (mem != nullptr) {
        llama_memory_clear(mem, true);
    }

    const llama_vocab * vocab = llama_model_get_vocab(model_);
    if (vocab == nullptr) {
        summary.finish_reason = FinishReasonCode::ERROR;
        summary.error_message = "Failed acquiring vocabulary from loaded model.";
        return summary;
    }

    const std::string formatted = format_chat_prompt(model_, messages);
    const int32_t n_req = -llama_tokenize(
        vocab,
        formatted.c_str(),
        static_cast<int32_t>(formatted.size()),
        nullptr,
        0,
        true,
        true
    );
    if (n_req <= 0) {
        summary.finish_reason = FinishReasonCode::ERROR;
        summary.error_message = "Prompt tokenization returned non-positive length.";
        return summary;
    }

    std::vector<llama_token> prompt_tokens(static_cast<size_t>(n_req));
    if (llama_tokenize(
            vocab,
            formatted.c_str(),
            static_cast<int32_t>(formatted.size()),
            prompt_tokens.data(),
            n_req,
            true,
            true) < 0) {
        summary.finish_reason = FinishReasonCode::ERROR;
        summary.error_message = "Prompt tokenization failed.";
        return summary;
    }

    const int32_t n_prompt = static_cast<int32_t>(prompt_tokens.size());
    summary.prompt_token_count = n_prompt;

    if (n_prompt >= n_ctx_) {
        summary.finish_reason = FinishReasonCode::CONTEXT_LIMIT;
        summary.error_message = "Prompt tokens (" + std::to_string(n_prompt) +
            ") reached or exceeded context length (" + std::to_string(n_ctx_) + ").";
        summary.total_duration_ms = elapsed_ms(t_start, SteadyClock::now());
        return summary;
    }

    std::unique_ptr<llama_sampler, SamplerDeleter> sampler(
        llama_sampler_chain_init(llama_sampler_chain_default_params())
    );
    if (!sampler) {
        summary.finish_reason = FinishReasonCode::ERROR;
        summary.error_message = "Failed allocating llama_sampler chain.";
        return summary;
    }

    if (!sampling.grammar.empty()) {
        llama_sampler * g_smpl = llama_sampler_init_grammar(
            vocab,
            sampling.grammar.c_str(),
            sampling.grammar_root.c_str()
        );
        if (g_smpl == nullptr) {
            summary.finish_reason = FinishReasonCode::ERROR;
            summary.error_message = "Failed initializing GBNF grammar sampler.";
            return summary;
        }
        llama_sampler_chain_add(sampler.get(), g_smpl);
    }

    if (sampling.repeat_penalty != 1.0f && sampling.repeat_last_n > 0) {
        llama_sampler_chain_add(
            sampler.get(),
            llama_sampler_init_penalties(
                llama_vocab_n_tokens(vocab),
                sampling.repeat_last_n,
                sampling.repeat_penalty,
                0.0f,
                0.0f
            )
        );
    }

    if (sampling.temperature <= 0.0f) {
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_greedy());
    } else {
        if (sampling.top_k > 0) {
            llama_sampler_chain_add(sampler.get(), llama_sampler_init_top_k(sampling.top_k));
        }
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_top_p(sampling.top_p, 1));
        if (sampling.min_p > 0.0f) {
            llama_sampler_chain_add(sampler.get(), llama_sampler_init_min_p(sampling.min_p, 1));
        }
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_temp(sampling.temperature));
        // Pinned llama.h specifies LLAMA_DEFAULT_SEED (0xFFFFFFFF) for a random seed.
        const uint32_t resolved_seed = (sampling.seed >= 0)
            ? static_cast<uint32_t>(sampling.seed)
            : LLAMA_DEFAULT_SEED;
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_dist(resolved_seed));
    }

    std::unique_ptr<llama_batch_ext, BatchExtDeleter> batch(llama_batch_ext_init(ctx_));
    if (!batch) {
        summary.finish_reason = FinishReasonCode::ERROR;
        summary.error_message = "Failed initializing llama_batch_ext.";
        return summary;
    }

    // Sub-chunk prefill (<= min(n_batch_, 128)) so long prompts check cancellation responsively.
    const int32_t prefill_chunk_cap = std::max<int32_t>(1, std::min<int32_t>(n_batch_, 128));
    int32_t n_past = 0;
    const auto t_pp_0 = SteadyClock::now();
    while (n_past < n_prompt) {
        if (cancel_requested_.load(std::memory_order_acquire)) {
            summary.finish_reason = FinishReasonCode::CANCELLED;
            summary.prompt_eval_duration_ms = elapsed_ms(t_pp_0, SteadyClock::now());
            summary.total_duration_ms = elapsed_ms(t_start, SteadyClock::now());
            return summary;
        }
        const int32_t chunk = std::min<int32_t>(prefill_chunk_cap, n_prompt - n_past);
        batch_set_tokens(batch.get(), prompt_tokens.data() + n_past, chunk, n_past);
        const int rc = llama_process(ctx_, LLAMA_PROCESS_TYPE_DECODE, batch.get());
        if (cancel_requested_.load(std::memory_order_acquire)) {
            summary.finish_reason = FinishReasonCode::CANCELLED;
            summary.prompt_eval_duration_ms = elapsed_ms(t_pp_0, SteadyClock::now());
            summary.total_duration_ms = elapsed_ms(t_start, SteadyClock::now());
            return summary;
        }
        if (rc != 0) {
            summary.finish_reason = FinishReasonCode::ERROR;
            summary.error_message = "Prompt evaluation llama_process failed rc=" + std::to_string(rc);
            summary.total_duration_ms = elapsed_ms(t_start, SteadyClock::now());
            return summary;
        }
        n_past += chunk;
    }
    const auto t_pp_1 = SteadyClock::now();
    summary.prompt_eval_duration_ms = elapsed_ms(t_pp_0, t_pp_1);

    SteadyClock::time_point t_first_tok = t_pp_1;
    std::string pending_utf8;
    int32_t emit_index = 0;
    FinishReasonCode finish_reason = FinishReasonCode::MAX_TOKENS;

    for (int32_t step = 0; step < max_output_tokens; ++step) {
        if (cancel_requested_.load(std::memory_order_acquire)) {
            finish_reason = FinishReasonCode::CANCELLED;
            break;
        }
        if (n_past >= n_ctx_) {
            finish_reason = FinishReasonCode::CONTEXT_LIMIT;
            break;
        }

        // llama_sampler_sample accepts the sampled token internally; do not call llama_sampler_accept again.
        const llama_token tok = llama_sampler_sample(sampler.get(), ctx_, -1);

        if (!summary.has_first_token) {
            t_first_tok = SteadyClock::now();
            summary.has_first_token = true;
            summary.time_to_first_token_ms = elapsed_ms(t_start, t_first_tok);
        }

        if (llama_vocab_is_eog(vocab, tok)) {
            finish_reason = FinishReasonCode::EOS;
            break;
        }

        summary.generated_token_count++;

        char piece_buf[256];
        int piece_len = llama_token_to_piece(vocab, tok, piece_buf, sizeof(piece_buf), 0, true);
        if (piece_len < 0) {
            std::vector<char> large_buf(static_cast<size_t>(-piece_len) + 4);
            piece_len = llama_token_to_piece(vocab, tok, large_buf.data(), static_cast<int>(large_buf.size()), 0, true);
            if (piece_len > 0) {
                pending_utf8.append(large_buf.data(), static_cast<size_t>(piece_len));
            }
        } else if (piece_len > 0) {
            pending_utf8.append(piece_buf, static_cast<size_t>(piece_len));
        }

        const std::string ready_chunk = pop_complete_utf8(pending_utf8);
        if (!ready_chunk.empty() && on_token) {
            const bool keep_going = on_token(
                reinterpret_cast<const uint8_t *>(ready_chunk.data()),
                ready_chunk.size(),
                static_cast<int32_t>(tok),
                emit_index++
            );
            if (!keep_going || cancel_requested_.load(std::memory_order_acquire)) {
                cancel_requested_.store(true, std::memory_order_release);
                finish_reason = FinishReasonCode::CANCELLED;
                break;
            }
        }

        if (step + 1 >= max_output_tokens) {
            finish_reason = FinishReasonCode::MAX_TOKENS;
            break;
        }
        if (n_past + 1 >= n_ctx_) {
            finish_reason = FinishReasonCode::CONTEXT_LIMIT;
            break;
        }

        batch_set_tokens(batch.get(), &tok, 1, n_past);
        const int rc = llama_process(ctx_, LLAMA_PROCESS_TYPE_DECODE, batch.get());
        if (cancel_requested_.load(std::memory_order_acquire)) {
            finish_reason = FinishReasonCode::CANCELLED;
            break;
        }
        if (rc != 0) {
            finish_reason = FinishReasonCode::ERROR;
            summary.error_message = "Decode llama_process failed rc=" + std::to_string(rc);
            break;
        }
        n_past++;
    }

    // Flush any remaining buffered bytes on normal completion.
    if (finish_reason != FinishReasonCode::CANCELLED &&
        finish_reason != FinishReasonCode::ERROR &&
        !pending_utf8.empty() &&
        on_token) {
        on_token(
            reinterpret_cast<const uint8_t *>(pending_utf8.data()),
            pending_utf8.size(),
            -1,
            emit_index++
        );
    }

    const auto t_end = SteadyClock::now();
    summary.generation_duration_ms = summary.has_first_token ? elapsed_ms(t_first_tok, t_end) : 0.0;
    summary.total_duration_ms = elapsed_ms(t_start, t_end);
    summary.finish_reason = finish_reason;
    summary.peak_rss_bytes = read_proc_status_bytes("VmHWM:");
    summary.current_rss_bytes = read_proc_status_bytes("VmRSS:");
    return summary;
}

} // namespace tejas::llama_runtime


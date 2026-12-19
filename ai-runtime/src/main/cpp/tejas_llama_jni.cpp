#include "tejas_llama_engine.hpp"

#include <jni.h>

#include <cstdint>
#include <string>
#include <vector>

using tejas::llama_runtime::ChatMessageInput;
using tejas::llama_runtime::FinishReasonCode;
using tejas::llama_runtime::GenerationSummaryResult;
using tejas::llama_runtime::ModelMetadataResult;
using tejas::llama_runtime::SamplingConfigInput;
using tejas::llama_runtime::TejasLlamaHandle;

namespace {

constexpr const char * kBridgeClassName = "com/prem/tejas/ai/runtime/nativebridge/JniLlamaNativeBridge";
constexpr const char * kRuntimeExceptionClassName = "com/prem/tejas/ai/runtime/nativebridge/NativeRuntimeException";

std::string jstring_to_std(JNIEnv * env, jstring str) {
    if (str == nullptr) {
        return {};
    }
    const char * utf = env->GetStringUTFChars(str, nullptr);
    if (utf == nullptr) {
        return {};
    }
    std::string out(utf);
    env->ReleaseStringUTFChars(str, utf);
    return out;
}

void throw_native_runtime_exception(JNIEnv * env, int32_t error_code_ordinal, const std::string & message) {
    jclass ex_cls = env->FindClass(kRuntimeExceptionClassName);
    jclass err_enum_cls = env->FindClass("com/prem/tejas/ai/runtime/RuntimeErrorCode");
    if (ex_cls == nullptr || err_enum_cls == nullptr) {
        if (ex_cls != nullptr) env->DeleteLocalRef(ex_cls);
        if (err_enum_cls != nullptr) env->DeleteLocalRef(err_enum_cls);
        jclass fallback = env->FindClass("java/lang/IllegalStateException");
        if (fallback != nullptr) {
            env->ThrowNew(fallback, message.c_str());
            env->DeleteLocalRef(fallback);
        }
        return;
    }

    jmethodID values_mid = env->GetStaticMethodID(
        err_enum_cls,
        "values",
        "()[Lcom/prem/tejas/ai/runtime/RuntimeErrorCode;"
    );
    jobjectArray values = static_cast<jobjectArray>(env->CallStaticObjectMethod(err_enum_cls, values_mid));
    jobject enum_val = env->GetObjectArrayElement(values, error_code_ordinal);
    jmethodID ctor = env->GetMethodID(
        ex_cls,
        "<init>",
        "(Lcom/prem/tejas/ai/runtime/RuntimeErrorCode;Ljava/lang/String;Ljava/lang/Throwable;)V"
    );
    jstring jmsg = env->NewStringUTF(message.c_str());
    jthrowable ex_obj = static_cast<jthrowable>(env->NewObject(ex_cls, ctor, enum_val, jmsg, nullptr));
    if (ex_obj != nullptr) {
        env->Throw(ex_obj);
        env->DeleteLocalRef(ex_obj);
    }

    if (jmsg != nullptr) env->DeleteLocalRef(jmsg);
    if (enum_val != nullptr) env->DeleteLocalRef(enum_val);
    if (values != nullptr) env->DeleteLocalRef(values);
    env->DeleteLocalRef(err_enum_cls);
    env->DeleteLocalRef(ex_cls);
}

// RuntimeErrorCode ordinals matching Kotlin enum declaration order:
// 6 = CANCELLED, 11 = NATIVE_LOAD_FAILED, 12 = NATIVE_INFERENCE_FAILED
constexpr int32_t kErrCancelled = 6;
constexpr int32_t kErrNativeLoadFailed = 11;

TejasLlamaHandle * from_handle(jlong handle) {
    return reinterpret_cast<TejasLlamaHandle *>(static_cast<uintptr_t>(handle));
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_prem_tejas_ai_runtime_nativebridge_JniLlamaNativeBridge_nativeCreateHandle(
    JNIEnv * /*env*/,
    jobject /*thiz*/
) {
    auto * handle = new (std::nothrow) TejasLlamaHandle();
    return static_cast<jlong>(reinterpret_cast<uintptr_t>(handle));
}

JNIEXPORT jobject JNICALL
Java_com_prem_tejas_ai_runtime_nativebridge_JniLlamaNativeBridge_nativeLoadModel(
    JNIEnv * env,
    jobject /*thiz*/,
    jlong handle,
    jstring model_path,
    jint n_ctx,
    jint n_threads,
    jint n_batch,
    jboolean use_mmap,
    jboolean flash_attn_auto
) {
    auto * engine = from_handle(handle);
    if (engine == nullptr) {
        throw_native_runtime_exception(env, kErrNativeLoadFailed, "Null native handle in nativeLoadModel.");
        return nullptr;
    }

    const std::string path_str = jstring_to_std(env, model_path);
    const ModelMetadataResult meta = engine->load_model(
        path_str,
        static_cast<int32_t>(n_ctx),
        static_cast<int32_t>(n_threads),
        static_cast<int32_t>(n_batch),
        use_mmap == JNI_TRUE,
        flash_attn_auto == JNI_TRUE
    );

    if (!meta.ok) {
        const int32_t ordinal = (meta.error_code == 1) ? kErrCancelled : kErrNativeLoadFailed;
        throw_native_runtime_exception(env, ordinal, meta.error_message);
        return nullptr;
    }

    jclass bridge_cls = env->FindClass(kBridgeClassName);
    if (bridge_cls == nullptr) {
        return nullptr;
    }
    jmethodID factory_mid = env->GetStaticMethodID(
        bridge_cls,
        "createModelMetadata",
        "(IIZZDD)Lcom/prem/tejas/ai/runtime/nativebridge/NativeModelMetadata;"
    );
    jobject obj = nullptr;
    if (factory_mid != nullptr) {
        obj = env->CallStaticObjectMethod(
            bridge_cls,
            factory_mid,
            static_cast<jint>(meta.vocab_size),
            static_cast<jint>(meta.trained_context_length),
            meta.has_chat_template ? JNI_TRUE : JNI_FALSE,
            meta.kleidiai_enabled ? JNI_TRUE : JNI_FALSE,
            static_cast<jdouble>(meta.model_load_duration_ms),
            static_cast<jdouble>(meta.context_init_duration_ms)
        );
    }
    env->DeleteLocalRef(bridge_cls);
    return obj;
}

JNIEXPORT jobject JNICALL
Java_com_prem_tejas_ai_runtime_nativebridge_JniLlamaNativeBridge_nativeGenerate(
    JNIEnv * env,
    jobject /*thiz*/,
    jlong handle,
    jobjectArray roles,
    jobjectArray contents,
    jint max_output_tokens,
    jfloat temperature,
    jfloat top_p,
    jint top_k,
    jfloat min_p,
    jfloat repeat_penalty,
    jint repeat_last_n,
    jint seed,
    jstring grammar,
    jstring grammar_root,
    jobject callback
) {
    auto * engine = from_handle(handle);
    if (engine == nullptr) {
        throw_native_runtime_exception(env, 12, "Null native handle in nativeGenerate.");
        return nullptr;
    }

    const jsize n_msgs = roles != nullptr ? env->GetArrayLength(roles) : 0;
    std::vector<ChatMessageInput> messages;
    messages.reserve(static_cast<size_t>(n_msgs));
    for (jsize i = 0; i < n_msgs; ++i) {
        auto jrole = static_cast<jstring>(env->GetObjectArrayElement(roles, i));
        auto jcontent = static_cast<jstring>(env->GetObjectArrayElement(contents, i));
        messages.push_back({jstring_to_std(env, jrole), jstring_to_std(env, jcontent)});
        if (jrole != nullptr) env->DeleteLocalRef(jrole);
        if (jcontent != nullptr) env->DeleteLocalRef(jcontent);
    }

    SamplingConfigInput sampling;
    sampling.temperature = static_cast<float>(temperature);
    sampling.top_p = static_cast<float>(top_p);
    sampling.top_k = static_cast<int32_t>(top_k);
    sampling.min_p = static_cast<float>(min_p);
    sampling.repeat_penalty = static_cast<float>(repeat_penalty);
    sampling.repeat_last_n = static_cast<int32_t>(repeat_last_n);
    sampling.seed = static_cast<int32_t>(seed);
    sampling.grammar = jstring_to_std(env, grammar);
    sampling.grammar_root = grammar_root != nullptr ? jstring_to_std(env, grammar_root) : "root";

    jclass sink_cls = callback != nullptr ? env->GetObjectClass(callback) : nullptr;
    jmethodID on_token_mid = sink_cls != nullptr
        ? env->GetMethodID(sink_cls, "onToken", "([BII)Z")
        : nullptr;

    const GenerationSummaryResult summary = engine->generate(
        messages,
        static_cast<int32_t>(max_output_tokens),
        sampling,
        [&](const uint8_t * bytes, size_t len, int32_t token_id, int32_t index) -> bool {
            if (callback == nullptr || on_token_mid == nullptr || env->ExceptionCheck()) {
                return false;
            }
            if (env->PushLocalFrame(4) != JNI_OK) {
                return false;
            }
            jbyteArray arr = env->NewByteArray(static_cast<jsize>(len));
            bool keep_going = false;
            if (arr != nullptr) {
                if (len > 0) {
                    env->SetByteArrayRegion(arr, 0, static_cast<jsize>(len), reinterpret_cast<const jbyte *>(bytes));
                }
                const jboolean res = env->CallBooleanMethod(
                    callback,
                    on_token_mid,
                    arr,
                    static_cast<jint>(token_id),
                    static_cast<jint>(index)
                );
                keep_going = (!env->ExceptionCheck()) && (res == JNI_TRUE);
            }
            env->PopLocalFrame(nullptr);
            return keep_going;
        }
    );

    if (sink_cls != nullptr) {
        env->DeleteLocalRef(sink_cls);
    }

    if (env->ExceptionCheck()) {
        return nullptr;
    }

    jclass bridge_cls = env->FindClass(kBridgeClassName);
    if (bridge_cls == nullptr) {
        return nullptr;
    }
    jmethodID summary_mid = env->GetStaticMethodID(
        bridge_cls,
        "createGenerationSummary",
        "(IIZDDDDIJJLjava/lang/String;)Lcom/prem/tejas/ai/runtime/nativebridge/NativeGenerationSummary;"
    );

    jstring err_str = !summary.error_message.empty() ? env->NewStringUTF(summary.error_message.c_str()) : nullptr;
    jobject result_obj = nullptr;
    if (summary_mid != nullptr) {
        result_obj = env->CallStaticObjectMethod(
            bridge_cls,
            summary_mid,
            static_cast<jint>(summary.prompt_token_count),
            static_cast<jint>(summary.generated_token_count),
            summary.has_first_token ? JNI_TRUE : JNI_FALSE,
            static_cast<jdouble>(summary.time_to_first_token_ms),
            static_cast<jdouble>(summary.prompt_eval_duration_ms),
            static_cast<jdouble>(summary.generation_duration_ms),
            static_cast<jdouble>(summary.total_duration_ms),
            static_cast<jint>(summary.finish_reason),
            static_cast<jlong>(summary.peak_rss_bytes),
            static_cast<jlong>(summary.current_rss_bytes),
            err_str
        );
    }
    if (err_str != nullptr) {
        env->DeleteLocalRef(err_str);
    }
    env->DeleteLocalRef(bridge_cls);
    return result_obj;
}

JNIEXPORT void JNICALL
Java_com_prem_tejas_ai_runtime_nativebridge_JniLlamaNativeBridge_nativeCancel(
    JNIEnv * /*env*/,
    jobject /*thiz*/,
    jlong handle
) {
    if (auto * engine = from_handle(handle)) {
        engine->request_cancel();
    }
}

JNIEXPORT void JNICALL
Java_com_prem_tejas_ai_runtime_nativebridge_JniLlamaNativeBridge_nativeResetCancel(
    JNIEnv * /*env*/,
    jobject /*thiz*/,
    jlong handle
) {
    if (auto * engine = from_handle(handle)) {
        engine->reset_cancel();
    }
}

JNIEXPORT void JNICALL
Java_com_prem_tejas_ai_runtime_nativebridge_JniLlamaNativeBridge_nativeReleaseHandle(
    JNIEnv * /*env*/,
    jobject /*thiz*/,
    jlong handle
) {
    if (auto * engine = from_handle(handle)) {
        engine->release_resources();
        delete engine;
    }
}

} // extern "C"

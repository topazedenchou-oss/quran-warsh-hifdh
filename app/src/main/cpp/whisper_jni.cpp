#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <string>
#include <thread>
#include <vector>
#include "whisper.h"

#define TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_warshhifdh_app_speech_WhisperEngine_initContextNative(
        JNIEnv *env,
        jobject /* thiz */,
        jstring model_path) {
    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (!path) {
        return 0L;
    }

    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;

    struct whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    env->ReleaseStringUTFChars(model_path, path);

    if (!ctx) {
        LOGE("Failed to initialize whisper context");
        return 0L;
    }
    LOGI("Whisper context initialized successfully");
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT jstring JNICALL
Java_com_warshhifdh_app_speech_WhisperEngine_transcribeNative(
        JNIEnv *env,
        jobject /* thiz */,
        jlong context_ptr,
        jfloatArray pcm_data,
        jstring prompt_text) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    if (!ctx || !pcm_data) {
        return env->NewStringUTF("");
    }

    jsize len = env->GetArrayLength(pcm_data);
    if (len <= 0) {
        return env->NewStringUTF("");
    }

    std::vector<float> samples(static_cast<size_t>(len));
    env->GetFloatArrayRegion(pcm_data, 0, len, samples.data());

    const char *promptCStr = prompt_text ? env->GetStringUTFChars(prompt_text, nullptr) : nullptr;
    const std::string promptStr = (promptCStr && promptCStr[0] != '\0')
        ? std::string(promptCStr)
        : std::string("بسم الله الرحمن الرحيم");
    if (promptCStr) {
        env->ReleaseStringUTFChars(prompt_text, promptCStr);
    }

    struct whisper_full_params wparams = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    const unsigned int hwThreads = std::thread::hardware_concurrency();
    // Cap to 4 threads so ARM64 big.LITTLE chips avoid slow LITTLE-core sync barriers
    const int nThreads = hwThreads >= 6 ? 4 : std::max(2, static_cast<int>(hwThreads) - 1);
    wparams.n_threads = nThreads;
    wparams.language = "ar";
    wparams.translate = false;
    wparams.no_context = false;
    wparams.single_segment = false;
    wparams.no_timestamps = true;
    wparams.suppress_blank = true;
    wparams.suppress_non_speech_tokens = true;
    wparams.greedy.best_of = 1;
    const double durationSec = static_cast<double>(len) / 16000.0;
    wparams.audio_ctx = (durationSec < 25.0)
        ? std::min(1500, std::max(128, static_cast<int>(durationSec * 50.0) + 64))
        : 0;
    wparams.initial_prompt = promptStr.c_str();
    wparams.print_progress = false;
    wparams.print_realtime = false;
    wparams.print_timestamps = false;

    if (whisper_full(ctx, wparams, samples.data(), static_cast<int>(samples.size())) != 0) {
        LOGE("whisper_full failed");
        return env->NewStringUTF("");
    }

    std::string result;
    const int n_segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < n_segments; ++i) {
        const char *text = whisper_full_get_segment_text(ctx, i);
        if (text) {
            if (!result.empty()) result += " ";
            result += text;
        }
    }

    return env->NewStringUTF(result.c_str());
}

JNIEXPORT void JNICALL
Java_com_warshhifdh_app_speech_WhisperEngine_freeContextNative(
        JNIEnv * /* env */,
        jobject /* thiz */,
        jlong context_ptr) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    if (ctx) {
        whisper_free(ctx);
        LOGI("Whisper context freed");
    }
}

} // extern "C"

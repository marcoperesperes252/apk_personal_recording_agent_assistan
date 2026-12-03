#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <fstream>
#include <string>
#include <vector>

#include "whisper.h"

namespace {

constexpr const char *kLogTag = "WhisperJNI";

struct ProgressBridge {
    JNIEnv *env;
    jobject listener;
    jmethodID method;
};

void onWhisperProgress(
    whisper_context *,
    whisper_state *,
    int progress,
    void *userData
) {
    auto *bridge = static_cast<ProgressBridge *>(userData);
    if (bridge == nullptr || bridge->env == nullptr ||
        bridge->listener == nullptr || bridge->method == nullptr) {
        return;
    }
    bridge->env->CallVoidMethod(
        bridge->listener,
        bridge->method,
        static_cast<jfloat>(progress) / 100.0f
    );
    if (bridge->env->ExceptionCheck()) {
        bridge->env->ExceptionClear();
    }
}

bool readWav16kMono(const std::string &path, std::vector<float> &pcm, std::string &error) {
    std::ifstream file(path, std::ios::binary);
    if (!file) {
        error = "No se pudo abrir el archivo WAV";
        return false;
    }

    char riff[4];
    char wave[4];
    uint32_t riffSize = 0;
    file.read(riff, 4);
    file.read(reinterpret_cast<char *>(&riffSize), 4);
    file.read(wave, 4);
    if (!file || std::string(riff, 4) != "RIFF" || std::string(wave, 4) != "WAVE") {
        error = "El archivo no es un WAV válido";
        return false;
    }

    uint16_t audioFormat = 0;
    uint16_t channels = 0;
    uint16_t bitsPerSample = 0;
    uint32_t sampleRate = 0;
    bool haveFmt = false;

    while (file) {
        char id[4];
        uint32_t chunkSize = 0;
        file.read(id, 4);
        file.read(reinterpret_cast<char *>(&chunkSize), 4);
        if (!file) break;

        const std::string chunk(id, 4);
        if (chunk == "fmt ") {
            std::vector<char> buffer(chunkSize);
            file.read(buffer.data(), static_cast<std::streamsize>(chunkSize));
            if (!file || chunkSize < 16) {
                error = "Cabecera WAV incompleta";
                return false;
            }
            audioFormat = *reinterpret_cast<uint16_t *>(&buffer[0]);
            channels = *reinterpret_cast<uint16_t *>(&buffer[2]);
            sampleRate = *reinterpret_cast<uint32_t *>(&buffer[4]);
            bitsPerSample = *reinterpret_cast<uint16_t *>(&buffer[14]);
            if (audioFormat == 0xFFFE && chunkSize >= 40) {
                const uint32_t subFormat = *reinterpret_cast<uint32_t *>(&buffer[24]);
                if (subFormat == 1) audioFormat = 1;
            }
            haveFmt = true;
            if ((chunkSize & 1u) != 0u) file.seekg(1, std::ios::cur);
            continue;
        }

        if (chunk == "data") {
            if (!haveFmt) {
                error = "El WAV no tiene bloque fmt";
                return false;
            }
            if (audioFormat != 1 || channels != 1 || sampleRate != 16000 || bitsPerSample != 16) {
                error = "El WAV debe ser PCM 16 bits, mono y 16 kHz";
                return false;
            }
            const size_t sampleCount = chunkSize / sizeof(int16_t);
            pcm.resize(sampleCount);
            std::vector<int16_t> buffer(4096);
            size_t offset = 0;
            while (offset < sampleCount) {
                const size_t take = std::min(buffer.size(), sampleCount - offset);
                file.read(
                    reinterpret_cast<char *>(buffer.data()),
                    static_cast<std::streamsize>(take * sizeof(int16_t))
                );
                if (!file) {
                    error = "El WAV está truncado";
                    return false;
                }
                for (size_t i = 0; i < take; ++i) {
                    pcm[offset + i] = static_cast<float>(buffer[i]) / 32768.0f;
                }
                offset += take;
            }
            return true;
        }

        // Chunk desconocido: se salta respetando el byte de relleno.
        file.seekg(chunkSize + (chunkSize & 1u), std::ios::cur);
    }

    error = "El WAV no contiene datos de audio";
    return false;
}

std::string sanitize(const char *raw) {
    if (raw == nullptr) return {};
    std::string text(raw);
    for (char &c : text) {
        if (c == '\n' || c == '\r' || c == '\t') c = ' ';
    }
    const auto first = text.find_first_not_of(' ');
    if (first == std::string::npos) return {};
    const auto last = text.find_last_not_of(' ');
    return text.substr(first, last - first + 1);
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_localstudy_assistant_engine_NativeWhisper_nativeInit(
    JNIEnv *env,
    jclass,
    jstring modelPath
) {
    if (modelPath == nullptr) return 0L;
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    if (path == nullptr) return 0L;

    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    params.flash_attn = false;
    whisper_context *context = whisper_init_from_file_with_params(path, params);
    env->ReleaseStringUTFChars(modelPath, path);

    if (context == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "No se pudo cargar el modelo");
        return 0L;
    }
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "Modelo Whisper cargado");
    return reinterpret_cast<jlong>(context);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localstudy_assistant_engine_NativeWhisper_nativeTranscribe(
    JNIEnv *env,
    jclass,
    jlong contextPtr,
    jstring wavPath,
    jstring language,
    jint threads,
    jobject progressListener
) {
    auto *context = reinterpret_cast<whisper_context *>(contextPtr);
    if (context == nullptr) {
        return env->NewStringUTF("ERROR:El modelo Whisper no está cargado");
    }
    if (wavPath == nullptr) {
        return env->NewStringUTF("ERROR:Falta la ruta del audio");
    }

    const char *wavChars = env->GetStringUTFChars(wavPath, nullptr);
    const char *langChars = language != nullptr
        ? env->GetStringUTFChars(language, nullptr)
        : nullptr;
    std::string wav = wavChars != nullptr ? wavChars : "";
    std::string lang = langChars != nullptr ? langChars : "es";
    if (wavChars != nullptr) env->ReleaseStringUTFChars(wavPath, wavChars);
    if (langChars != nullptr) env->ReleaseStringUTFChars(language, langChars);

    std::vector<float> pcm;
    std::string error;
    if (!readWav16kMono(wav, pcm, error)) {
        return env->NewStringUTF(("ERROR:" + error).c_str());
    }
    if (pcm.empty()) {
        return env->NewStringUTF("ERROR:El audio está vacío");
    }

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.no_context = true;
    params.single_segment = false;
    params.n_threads = threads > 0 ? threads : 4;
    params.greedy.best_of = 1;
    params.beam_search.beam_size = 1;

    // Whisper siempre rellena la ventana a 30 s. Para audios cortos se reduce el
    // contexto del encoder a los frames reales: mismo texto, mucho menos cómputo.
    const int audioFrames = static_cast<int>(
        std::ceil(static_cast<double>(pcm.size()) / 320.0)
    );
    if (audioFrames > 0 && audioFrames < 1500) {
        int audioCtx = audioFrames + 2;
        if ((audioCtx & 1) != 0) audioCtx += 1;
        params.audio_ctx = std::max(64, audioCtx);
    }

    ProgressBridge progressBridge{env, progressListener, nullptr};
    if (progressListener != nullptr) {
        jclass listenerClass = env->GetObjectClass(progressListener);
        if (listenerClass != nullptr) {
            progressBridge.method = env->GetMethodID(listenerClass, "onProgress", "(F)V");
            env->DeleteLocalRef(listenerClass);
        }
        if (progressBridge.method != nullptr) {
            params.progress_callback = onWhisperProgress;
            params.progress_callback_user_data = &progressBridge;
        } else if (env->ExceptionCheck()) {
            env->ExceptionClear();
        }
    }

    if (lang == "auto" || lang.empty()) {
        params.language = nullptr;
        params.detect_language = true;
    } else {
        params.language = lang.c_str();
        params.detect_language = false;
    }

    float peak = 0.0f;
    double sumSquares = 0.0;
    for (float sample : pcm) {
        const float magnitude = std::fabs(sample);
        if (magnitude > peak) peak = magnitude;
        sumSquares += static_cast<double>(sample) * sample;
    }
    const double rms = std::sqrt(sumSquares / static_cast<double>(pcm.size()));
    __android_log_print(ANDROID_LOG_INFO, kLogTag,
        "Transcribiendo %s: %zu muestras, %.2f s, peak=%.4f, rms=%.4f, "
        "lang=%s, threads=%d, audio_ctx=%d",
        wav.c_str(), pcm.size(), static_cast<double>(pcm.size()) / 16000.0,
        peak, rms, lang.c_str(), params.n_threads, params.audio_ctx);

    const auto startedAt = std::chrono::steady_clock::now();
    const int result = whisper_full(context, params, pcm.data(), static_cast<int>(pcm.size()));
    const auto elapsedMs = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now() - startedAt
    ).count();
    if (result != 0) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "whisper_full falló: %d", result);
        return env->NewStringUTF("ERROR:Whisper no pudo procesar el audio");
    }

    const char *detected = whisper_lang_str(whisper_full_lang_id(context));
    std::string output = (detected != nullptr && std::string(detected) != "?")
        ? detected
        : lang;
    output += "\n";

    const int segments = whisper_full_n_segments(context);
    __android_log_print(ANDROID_LOG_INFO, kLogTag,
        "whisper_full result=%d, segments=%d, detected=%s, elapsed=%lld ms",
        result, segments, detected != nullptr ? detected : "(null)",
        static_cast<long long>(elapsedMs));
    if (segments == 0) {
        __android_log_print(ANDROID_LOG_WARN, kLogTag, "Sin segmentos reconocidos");
    }
    for (int i = 0; i < segments; ++i) {
        const int64_t startMs = whisper_full_get_segment_t0(context, i) * 10;
        const int64_t endMs = whisper_full_get_segment_t1(context, i) * 10;
        const std::string text = sanitize(whisper_full_get_segment_text(context, i));
        if (text.empty()) continue;
        output += std::to_string(startMs);
        output += '\t';
        output += std::to_string(endMs);
        output += '\t';
        output += text;
        output += '\n';
    }

    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_localstudy_assistant_engine_NativeWhisper_nativeFree(
    JNIEnv *,
    jclass,
    jlong contextPtr
) {
    if (contextPtr != 0L) {
        whisper_free(reinterpret_cast<whisper_context *>(contextPtr));
    }
}

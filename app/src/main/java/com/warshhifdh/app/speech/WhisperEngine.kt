package com.warshhifdh.app.speech

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WhisperEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val ASSET_MODEL_PATH = "models/ggml-whisper-base-ar-quran-q8_0.bin"
        const val LOCAL_MODEL_NAME = "ggml-whisper-base-ar-quran-q8_0.bin"
        const val DEFAULT_PROMPT = "بسم الله الرحمن الرحيم"

        init {
            runCatching { System.loadLibrary("whisper_jni") }
        }
    }

    private val mutex = Mutex()
    @Volatile
    private var contextPtr: Long = 0L

    private external fun initContextNative(modelPath: String): Long
    private external fun transcribeNative(
        contextPtr: Long,
        pcmFloatArray: FloatArray,
        promptText: String
    ): String
    private external fun freeContextNative(contextPtr: Long)

    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (contextPtr != 0L) return@withContext true
            val modelFile = resolveModelFile() ?: return@withContext false
            val ptr = runCatching { initContextNative(modelFile.absolutePath) }.getOrDefault(0L)
            contextPtr = ptr
            ptr != 0L
        }
    }

    suspend fun transcribe(
        pcmFloatArray: FloatArray,
        prompt: String = DEFAULT_PROMPT
    ): String = withContext(Dispatchers.Default) {
        if (pcmFloatArray.isEmpty()) return@withContext ""
        val effectivePrompt = prompt.ifBlank { DEFAULT_PROMPT }
        mutex.withLock {
            val ptr = contextPtr
            if (ptr == 0L) return@withContext ""
            runCatching { transcribeNative(ptr, pcmFloatArray, effectivePrompt) }
                .getOrDefault("")
                .trim()
        }
    }

    suspend fun transcribeWavFile(
        wavFile: File,
        prompt: String = DEFAULT_PROMPT
    ): String = withContext(Dispatchers.IO) {
        val raw = AudioRecorder.readWavAsFloatArray(wavFile)
        if (raw.isEmpty()) return@withContext ""
        val trimmed = trimSilence(raw)
        if (trimmed.isEmpty()) return@withContext ""
        transcribe(trimmed, prompt)
    }

    private fun trimSilence(samples: FloatArray, threshold: Float = 0.008f): FloatArray {
        var start = 0
        while (start < samples.size && kotlin.math.abs(samples[start]) < threshold) {
            start++
        }
        var end = samples.size - 1
        while (end > start && kotlin.math.abs(samples[end]) < threshold) {
            end--
        }
        if (start >= end) return FloatArray(0)
        // Garder 0,25 s de marge (4000 échantillons à 16 kHz)
        val paddedStart = (start - 4000).coerceAtLeast(0)
        val paddedEnd = (end + 4000).coerceAtMost(samples.size - 1)
        return samples.copyOfRange(paddedStart, paddedEnd + 1)
    }

    suspend fun releaseSafely() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val ptr = contextPtr
            if (ptr != 0L) {
                contextPtr = 0L
                runCatching { freeContextNative(ptr) }
            }
        }
    }

    fun hasModelFile(): Boolean {
        val dest = File(context.filesDir, LOCAL_MODEL_NAME)
        if (dest.exists() && dest.length() > 0L) return true
        return runCatching {
            context.assets.open(ASSET_MODEL_PATH).use { true }
        }.getOrDefault(false)
    }

    private fun resolveModelFile(): File? {
        val dest = File(context.filesDir, LOCAL_MODEL_NAME)
        if (dest.exists() && dest.length() > 0L) return dest

        val tmp = File(context.filesDir, "$LOCAL_MODEL_NAME.tmp")
        return runCatching {
            context.assets.open(ASSET_MODEL_PATH).use { input ->
                BufferedOutputStream(tmp.outputStream(), 64 * 1024).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            if (tmp.renameTo(dest)) dest else tmp
        }.getOrNull()
    }
}

package com.warshhifdh.app.speech

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoicePipeline @Inject constructor(
    @ApplicationContext private val context: Context,
    private val whisperEngine: WhisperEngine
) {
    private val recorder = AudioRecorder()

    fun getRecordingFile(): File = File(context.filesDir, "tasmii_last.wav")

    fun isModelAvailable(): Boolean = whisperEngine.hasModelFile()

    suspend fun prepareModel(): Boolean = whisperEngine.ensureInitialized()

    suspend fun recordWithIncrementalChunks(
        append: Boolean,
        onDurationSeconds: (Int) -> Unit,
        onSpeechChunk: (SpeechChunk) -> Unit
    ) {
        recorder.recordToWavWithIncrementalChunks(
            outputFile = getRecordingFile(),
            append = append,
            onDurationSeconds = onDurationSeconds,
            onSpeechChunk = onSpeechChunk
        )
    }

    suspend fun transcribeChunk(
        samples: FloatArray,
        prompt: String = WhisperEngine.DEFAULT_PROMPT
    ): String {
        return whisperEngine.transcribe(samples, prompt)
    }

    suspend fun transcribeRecordedFile(prompt: String = WhisperEngine.DEFAULT_PROMPT): String {
        return whisperEngine.transcribeWavFile(getRecordingFile(), prompt)
    }

    suspend fun releaseEngine() {
        whisperEngine.releaseSafely()
    }
}

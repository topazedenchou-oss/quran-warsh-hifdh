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

    suspend fun recordWithLiveWindows(
        append: Boolean,
        onDurationSeconds: (Int) -> Unit,
        onSpeechWindow: (SpeechWindow) -> Unit
    ) {
        recorder.recordToWavWithLiveWindows(
            outputFile = getRecordingFile(),
            append = append,
            onDurationSeconds = onDurationSeconds,
            onSpeechWindow = onSpeechWindow
        )
    }

    suspend fun transcribeWindow(samples: FloatArray): String {
        return whisperEngine.transcribe(samples)
    }

    suspend fun transcribeRecordedFile(): String {
        return whisperEngine.transcribeWavFile(getRecordingFile())
    }

    suspend fun releaseEngine() {
        whisperEngine.releaseSafely()
    }
}

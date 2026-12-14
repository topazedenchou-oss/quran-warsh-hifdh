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

    suspend fun recordToFile(
        append: Boolean,
        onDurationSeconds: (Int) -> Unit
    ) {
        recorder.recordToWavFile(
            outputFile = getRecordingFile(),
            append = append,
            onDurationSeconds = onDurationSeconds
        )
    }

    suspend fun transcribeRecordedFile(): String {
        return whisperEngine.transcribeWavFile(getRecordingFile())
    }

    suspend fun releaseEngine() {
        whisperEngine.releaseSafely()
    }
}

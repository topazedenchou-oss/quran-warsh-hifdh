package com.warshhifdh.app.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

data class SpeechWindow(
    val samples: FloatArray,
    val startMs: Int,
    val endMs: Int
)

class AudioRecorder(
    private val sampleRate: Int = 16_000,
    private val windowSeconds: Float = 3.5f,
    private val rmsSilenceThreshold: Float = 0.009f
) {
    @SuppressLint("MissingPermission")
    suspend fun recordToWavWithLiveWindows(
        outputFile: File,
        append: Boolean,
        onDurationSeconds: (Int) -> Unit,
        onSpeechWindow: (SpeechWindow) -> Unit
    ) = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 2)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuffer * 2
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext
        }

        if (!append || !outputFile.exists() || outputFile.length() < 44L) {
            outputFile.parentFile?.mkdirs()
            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.setLength(0L)
                raf.write(ByteArray(44))
            }
        }

        val raf = RandomAccessFile(outputFile, "rw")
        raf.seek(raf.length())
        var totalPcmBytes = (raf.length() - 44L).coerceAtLeast(0L)

        val targetSamples = (sampleRate * windowSeconds).toInt()
        val keepSamples = sampleRate / 2 // 0,5 s de recouvrement
        val windowBuffer = FloatArray(targetSamples)
        var windowFilled = 0
        var windowStartMs = ((totalPcmBytes / 2L) * 1000L / sampleRate).toInt()

        val byteChunk = ByteArray(2048)
        var lastReportedSec = -1

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = recorder.read(byteChunk, 0, byteChunk.size)
                if (read > 0) {
                    raf.write(byteChunk, 0, read)
                    totalPcmBytes += read

                    val currentTotalMs = ((totalPcmBytes / 2L) * 1000L / sampleRate).toInt()
                    val seconds = currentTotalMs / 1000
                    if (seconds != lastReportedSec) {
                        lastReportedSec = seconds
                        onDurationSeconds(seconds)
                    }

                    val sampleCount = read / 2
                    val shortBuf = ByteBuffer.wrap(byteChunk, 0, sampleCount * 2)
                        .order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until sampleCount) {
                        windowBuffer[windowFilled++] = shortBuf.short / 32768.0f
                        if (windowFilled >= targetSamples) {
                            if (computeRms(windowBuffer) >= rmsSilenceThreshold) {
                                val endMs = currentTotalMs
                                onSpeechWindow(
                                    SpeechWindow(
                                        samples = windowBuffer.copyOf(),
                                        startMs = windowStartMs,
                                        endMs = endMs
                                    )
                                )
                            }
                            System.arraycopy(
                                windowBuffer,
                                targetSamples - keepSamples,
                                windowBuffer,
                                0,
                                keepSamples
                            )
                            windowFilled = keepSamples
                            windowStartMs = (currentTotalMs - 500).coerceAtLeast(0)
                        }
                    }
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            runCatching {
                writeWavHeader(raf, totalPcmBytes, sampleRate, channels = 1, bitsPerSample = 16)
            }
            runCatching { raf.close() }
        }
    }

    private fun computeRms(samples: FloatArray): Float {
        if (samples.isEmpty()) return 0f
        var sumSq = 0.0
        for (s in samples) sumSq += s * s
        return sqrt(sumSq / samples.size).toFloat()
    }

    private fun writeWavHeader(
        raf: RandomAccessFile,
        pcmDataSize: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt((36L + pcmDataSize).toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcmDataSize.toInt())

        raf.seek(0L)
        raf.write(header.array())
    }

    companion object {
        fun readWavAsFloatArray(wavFile: File): FloatArray {
            if (!wavFile.exists() || wavFile.length() <= 44L) return FloatArray(0)
            val bytes = wavFile.readBytes()
            val pcmLen = bytes.size - 44
            val sampleCount = pcmLen / 2
            val floats = FloatArray(sampleCount)
            val buf = ByteBuffer.wrap(bytes, 44, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until sampleCount) {
                floats[i] = buf.short / 32768.0f
            }
            return floats
        }
    }
}

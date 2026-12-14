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

class AudioRecorder(
    private val sampleRate: Int = 16_000
) {
    @SuppressLint("MissingPermission")
    suspend fun recordToWavFile(
        outputFile: File,
        append: Boolean,
        onDurationSeconds: (Int) -> Unit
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
                raf.write(ByteArray(44)) // Placeholder pour en-tête WAV
            }
        }

        val raf = RandomAccessFile(outputFile, "rw")
        raf.seek(raf.length())
        var totalPcmBytes = (raf.length() - 44L).coerceAtLeast(0L)
        val chunk = ByteArray(2048)
        var lastReportedSec = -1

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    raf.write(chunk, 0, read)
                    totalPcmBytes += read
                    val seconds = (totalPcmBytes / (sampleRate * 2L)).toInt()
                    if (seconds != lastReportedSec) {
                        lastReportedSec = seconds
                        onDurationSeconds(seconds)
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
        header.putShort(1) // PCM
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

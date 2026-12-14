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

data class SpeechChunk(
    val index: Int,
    val samples: FloatArray,
    val startMs: Int,
    val endMs: Int,
    val isFinalTail: Boolean = false
)

class AudioRecorder(
    private val sampleRate: Int = 16_000,
    private val minPauseCutSeconds: Float = 2.4f,
    private val maxChunkSeconds: Float = 8.0f,
    private val rmsSilenceThreshold: Float = 0.009f
) {
    @SuppressLint("MissingPermission")
    suspend fun recordToWavWithIncrementalChunks(
        outputFile: File,
        append: Boolean,
        onDurationSeconds: (Int) -> Unit,
        onSpeechChunk: (SpeechChunk) -> Unit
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

        val maxChunkSamples = (sampleRate * maxChunkSeconds).toInt()
        val minPauseCutSamples = (sampleRate * minPauseCutSeconds).toInt()
        val overlapSamples = (sampleRate * 0.35f).toInt()
        val preRollSamples = (sampleRate * 0.30f).toInt()
        val vadFrameSamples = sampleRate / 10 // 100 ms
        val minTailSamples = (sampleRate * 0.40f).toInt()

        val chunkBuffer = FloatArray(maxChunkSamples)
        var chunkFilled = 0
        var chunkIndex = 0
        var chunkStartMs = ((totalPcmBytes / 2L) * 1000L / sampleRate).toInt()

        var frameSqSum = 0.0
        var frameCount = 0
        var hasSpeechInChunk = false
        var consecutiveSilentFrames = 0

        val byteChunk = ByteArray(2048)
        var lastReportedSec = -1

        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = recorder.read(byteChunk, 0, byteChunk.size)
                if (read <= 0) continue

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
                    val sample = shortBuf.short / 32768.0f
                    chunkBuffer[chunkFilled++] = sample
                    frameSqSum += sample * sample
                    frameCount++

                    if (frameCount >= vadFrameSamples) {
                        val frameRms = sqrt(frameSqSum / frameCount).toFloat()
                        frameSqSum = 0.0
                        frameCount = 0

                        if (frameRms >= rmsSilenceThreshold) {
                            hasSpeechInChunk = true
                            consecutiveSilentFrames = 0
                        } else {
                            consecutiveSilentFrames++
                        }

                        // Skip idle silence so Whisper never wastes CPU on quiet pauses
                        if (!hasSpeechInChunk && chunkFilled > sampleRate) {
                            System.arraycopy(
                                chunkBuffer,
                                chunkFilled - preRollSamples,
                                chunkBuffer,
                                0,
                                preRollSamples
                            )
                            chunkFilled = preRollSamples
                            chunkStartMs = (currentTotalMs - 300).coerceAtLeast(0)
                        } else if (hasSpeechInChunk &&
                            chunkFilled >= minPauseCutSamples &&
                            consecutiveSilentFrames >= 4
                        ) {
                            onSpeechChunk(
                                SpeechChunk(
                                    index = chunkIndex++,
                                    samples = chunkBuffer.copyOf(chunkFilled),
                                    startMs = chunkStartMs,
                                    endMs = currentTotalMs
                                )
                            )
                            chunkFilled = 0
                            hasSpeechInChunk = false
                            consecutiveSilentFrames = 0
                            chunkStartMs = currentTotalMs
                        }
                    }

                    if (chunkFilled >= maxChunkSamples) {
                        if (hasSpeechInChunk) {
                            onSpeechChunk(
                                SpeechChunk(
                                    index = chunkIndex++,
                                    samples = chunkBuffer.copyOf(chunkFilled),
                                    startMs = chunkStartMs,
                                    endMs = currentTotalMs
                                )
                            )
                        }
                        System.arraycopy(
                            chunkBuffer,
                            maxChunkSamples - overlapSamples,
                            chunkBuffer,
                            0,
                            overlapSamples
                        )
                        chunkFilled = overlapSamples
                        hasSpeechInChunk = false
                        consecutiveSilentFrames = 0
                        chunkStartMs = (currentTotalMs - 350).coerceAtLeast(0)
                    }
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            val finalTotalMs = ((totalPcmBytes / 2L) * 1000L / sampleRate).toInt()
            if (hasSpeechInChunk && chunkFilled >= minTailSamples) {
                onSpeechChunk(
                    SpeechChunk(
                        index = chunkIndex,
                        samples = chunkBuffer.copyOf(chunkFilled),
                        startMs = chunkStartMs,
                        endMs = finalTotalMs,
                        isFinalTail = true
                    )
                )
            }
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

package com.warshhifdh.app.speech

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TasmiiPlayer @Inject constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var segmentStopJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    fun togglePlay(file: File) {
        if (!file.exists() || file.length() <= 44L) return
        segmentStopJob?.cancel()
        segmentStopJob = null

        val current = mediaPlayer
        if (current != null && _isPlaying.value) {
            runCatching { current.pause() }
            _isPlaying.value = false
            return
        }
        if (current != null) {
            runCatching {
                current.start()
                _isPlaying.value = true
            }
            return
        }

        startFresh(file, startMs = 0, endMs = null)
    }

    fun playSegment(file: File, startMs: Int, endMs: Int) {
        if (!file.exists() || file.length() <= 44L) return
        stopAndRelease()
        startFresh(file, startMs = startMs.coerceAtLeast(0), endMs = endMs.coerceAtLeast(startMs + 500))
    }

    private fun startFresh(file: File, startMs: Int, endMs: Int?) {
        val player = MediaPlayer()
        runCatching {
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener {
                _isPlaying.value = false
                segmentStopJob?.cancel()
                runCatching { it.seekTo(0) }
            }
            player.prepare()
            if (startMs > 0 && startMs < player.duration) {
                player.seekTo(startMs)
            }
            player.start()
            mediaPlayer = player
            _isPlaying.value = true

            if (endMs != null) {
                val clipDuration = (endMs - startMs).coerceAtLeast(500).toLong()
                segmentStopJob = scope.launch {
                    delay(clipDuration)
                    runCatching {
                        if (player.isPlaying) player.pause()
                    }
                    _isPlaying.value = false
                }
            }
        }.onFailure {
            runCatching { player.release() }
            _isPlaying.value = false
        }
    }

    fun stopAndRelease() {
        segmentStopJob?.cancel()
        segmentStopJob = null
        mediaPlayer?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
            runCatching { p.release() }
        }
        mediaPlayer = null
        _isPlaying.value = false
    }
}

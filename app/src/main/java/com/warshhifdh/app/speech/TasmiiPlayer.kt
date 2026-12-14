package com.warshhifdh.app.speech

import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TasmiiPlayer @Inject constructor() {
    private var mediaPlayer: MediaPlayer? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    fun togglePlay(file: File) {
        if (!file.exists() || file.length() <= 44L) return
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

        val player = MediaPlayer()
        runCatching {
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener {
                _isPlaying.value = false
                it.seekTo(0)
            }
            player.prepare()
            player.start()
            mediaPlayer = player
            _isPlaying.value = true
        }.onFailure {
            runCatching { player.release() }
            _isPlaying.value = false
        }
    }

    fun stopAndRelease() {
        mediaPlayer?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
            runCatching { p.release() }
        }
        mediaPlayer = null
        _isPlaying.value = false
    }
}

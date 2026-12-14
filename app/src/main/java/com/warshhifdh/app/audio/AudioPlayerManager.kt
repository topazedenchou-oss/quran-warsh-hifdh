package com.warshhifdh.app.audio

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.repository.QuranRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class AudioPlaybackState(
    val isPlaying: Boolean = false,
    val hasMedia: Boolean = false,
    val activeAyahId: Int? = null,
    val selectedReciter: WarshReciter = WarshReciters.all.first(),
    val speed: Float = 1.0f,
    val repeatPerAyah: Int = 1,
    val loopStartAyahId: Int? = null,
    val loopEndAyahId: Int? = null
)

@Singleton
class AudioPlayerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val quranRepository: QuranRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private var currentAyahList: List<AyahEntity> = emptyList()
    private var currentSurahNames: Map<Int, String> = emptyMap()
    private var currentIndex: Int = 0
    private var currentAyahRepeatCounter: Int = 1

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val ctrl = controller ?: return
            val newIndex = ctrl.currentMediaItemIndex
            val s = _state.value

            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                if (currentAyahRepeatCounter < s.repeatPerAyah && currentIndex in currentAyahList.indices) {
                    currentAyahRepeatCounter++
                    ctrl.seekTo(currentIndex, 0L)
                    return
                }
                currentAyahRepeatCounter = 1

                val loopStart = s.loopStartAyahId
                val loopEnd = s.loopEndAyahId
                if (loopStart != null && loopEnd != null) {
                    val endIdx = currentAyahList.indexOfFirst { it.id == loopEnd }
                    val startIdx = currentAyahList.indexOfFirst { it.id == loopStart }
                    if (startIdx >= 0 && endIdx >= startIdx && newIndex > endIdx) {
                        currentIndex = startIdx
                        ctrl.seekTo(startIdx, 0L)
                        return
                    }
                }
            } else {
                currentAyahRepeatCounter = 1
            }

            currentIndex = newIndex
            val activeId = currentAyahList.getOrNull(newIndex)?.id
            _state.update { it.copy(activeAyahId = activeId) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                val ctrl = controller ?: return
                val s = _state.value
                if (currentAyahRepeatCounter < s.repeatPerAyah && currentIndex in currentAyahList.indices) {
                    currentAyahRepeatCounter++
                    ctrl.seekTo(currentIndex, 0L)
                    ctrl.play()
                    return
                }
                val loopStart = s.loopStartAyahId
                val loopEnd = s.loopEndAyahId
                if (loopStart != null && loopEnd != null) {
                    val startIdx = currentAyahList.indexOfFirst { it.id == loopStart }
                    if (startIdx >= 0) {
                        currentAyahRepeatCounter = 1
                        currentIndex = startIdx
                        ctrl.seekTo(startIdx, 0L)
                        ctrl.play()
                        return
                    }
                }
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    private fun ensureController(onReady: (MediaController) -> Unit) {
        val existing = controller
        if (existing != null) {
            onReady(existing)
            return
        }
        val future = controllerFuture ?: MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, QuranAudioService::class.java))
        ).buildAsync().also { controllerFuture = it }

        future.addListener({
            val ctrl = runCatching { future.get() }.getOrNull() ?: return@addListener
            if (controller == null) {
                controller = ctrl
                ctrl.addListener(playerListener)
            }
            onReady(ctrl)
        }, ContextCompat.getMainExecutor(context))
    }

    fun playHosaryAyahCorrection(ayahId: Int) {
        scope.launch {
            val ayah = quranRepository.getAyahById(ayahId) ?: return@launch
            val map = quranRepository.getAudioMappings(listOf(ayahId)).firstOrNull() ?: return@launch
            if (map.hosaryEndMs <= map.hosaryStartMs) return@launch

            val surahCode = ayah.surahId.toString().padStart(3, '0')
            val url = "${WarshReciters.hosaryWarsh.baseUrl}$surahCode.mp3"
            val item = MediaItem.Builder()
                .setMediaId(ayah.id.toString())
                .setUri(url)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(map.hosaryStartMs)
                        .setEndPositionMs(map.hosaryEndMs)
                        .build()
                )
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("تصحيح الآية ${ayah.ayahNumber}")
                        .setArtist(WarshReciters.hosaryWarsh.nameAr)
                        .build()
                )
                .build()

            currentAyahList = listOf(ayah)
            currentIndex = 0
            currentAyahRepeatCounter = 1
            ensureController { ctrl ->
                ctrl.setMediaItems(listOf(item), 0, 0L)
                ctrl.setPlaybackSpeed(1.0f)
                ctrl.prepare()
                ctrl.play()
                _state.update {
                    it.copy(
                        selectedReciter = WarshReciters.hosaryWarsh,
                        hasMedia = true,
                        activeAyahId = ayah.id
                    )
                }
            }
        }
    }

    fun playAyahs(
        ayahs: List<AyahEntity>,
        startAyahId: Int? = null,
        surahNames: Map<Int, String> = emptyMap()
    ) {
        if (ayahs.isEmpty()) return
        scope.launch {
            val reciter = _state.value.selectedReciter
            val mappings = quranRepository.getAudioMappings(ayahs.map { it.id })
                .associateBy { it.warshAyahId }

            val mediaItems: List<MediaItem>
            val mappedAyahs: List<AyahEntity>

            if (reciter.hasAyahTimings) {
                val filteredAyahs = mutableListOf<AyahEntity>()
                val items = mutableListOf<MediaItem>()

                for (ayah in ayahs) {
                    val map = mappings[ayah.id] ?: continue
                    if (map.hosaryEndMs <= map.hosaryStartMs) continue
                    filteredAyahs.add(ayah)
                    val surahCode = ayah.surahId.toString().padStart(3, '0')
                    val url = "${reciter.baseUrl}$surahCode.mp3"
                    val surahTitle = surahNames[ayah.surahId]?.let { "سورة $it" } ?: "القرآن الكريم"
                    items.add(
                        MediaItem.Builder()
                            .setMediaId(ayah.id.toString())
                            .setUri(url)
                            .setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(map.hosaryStartMs)
                                    .setEndPositionMs(map.hosaryEndMs)
                                    .build()
                            )
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle("$surahTitle - الآية ${ayah.ayahNumber}")
                                    .setArtist(reciter.nameAr)
                                    .setExtras(Bundle().apply { putInt("ayahId", ayah.id) })
                                    .build()
                            )
                            .build()
                    )
                }
                mappedAyahs = filteredAyahs
                mediaItems = items
            } else {
                val seenCodes = mutableSetOf<String>()
                val filteredAyahs = mutableListOf<AyahEntity>()
                val items = mutableListOf<MediaItem>()

                for (ayah in ayahs) {
                    val map = mappings[ayah.id] ?: continue
                    if (!seenCodes.add(map.mp3FileCode)) continue
                    filteredAyahs.add(ayah)
                    val url = "${reciter.baseUrl}${map.mp3FileCode}.mp3"
                    val surahTitle = surahNames[ayah.surahId]?.let { "سورة $it" } ?: "القرآن الكريم"
                    items.add(
                        MediaItem.Builder()
                            .setMediaId(ayah.id.toString())
                            .setUri(url)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle("$surahTitle - الآية ${ayah.ayahNumber}")
                                    .setArtist(reciter.nameAr)
                                    .setExtras(Bundle().apply { putInt("ayahId", ayah.id) })
                                    .build()
                            )
                            .build()
                    )
                }
                mappedAyahs = filteredAyahs
                mediaItems = items
            }

            if (mediaItems.isEmpty()) return@launch

            currentAyahList = mappedAyahs
            currentSurahNames = surahNames
            val startIndex = if (startAyahId != null) {
                mappedAyahs.indexOfFirst { it.id == startAyahId }.coerceAtLeast(0)
            } else {
                0
            }
            currentIndex = startIndex
            currentAyahRepeatCounter = 1

            ensureController { ctrl ->
                ctrl.setMediaItems(mediaItems, startIndex, 0L)
                ctrl.setPlaybackSpeed(_state.value.speed)
                ctrl.prepare()
                ctrl.play()
                _state.update {
                    it.copy(
                        hasMedia = true,
                        activeAyahId = mappedAyahs.getOrNull(startIndex)?.id
                    )
                }
            }
        }
    }

    fun togglePlayPause() {
        ensureController { ctrl ->
            if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
        }
    }

    fun stopPlayback() {
        controller?.let { ctrl ->
            ctrl.stop()
            ctrl.clearMediaItems()
        }
        currentAyahRepeatCounter = 1
        _state.update {
            it.copy(
                isPlaying = false,
                hasMedia = false,
                activeAyahId = null,
                loopStartAyahId = null,
                loopEndAyahId = null
            )
        }
    }

    fun nextAyah() {
        ensureController { ctrl ->
            if (ctrl.hasNextMediaItem()) ctrl.seekToNextMediaItem()
        }
    }

    fun previousAyah() {
        ensureController { ctrl ->
            if (ctrl.hasPreviousMediaItem()) ctrl.seekToPreviousMediaItem()
        }
    }

    fun setReciter(reciter: WarshReciter) {
        _state.update { it.copy(selectedReciter = reciter) }
        val activeId = _state.value.activeAyahId
        if (currentAyahList.isNotEmpty()) {
            playAyahs(currentAyahList, activeId, currentSurahNames)
        }
    }

    fun setSpeed(speed: Float) {
        _state.update { it.copy(speed = speed) }
        controller?.setPlaybackSpeed(speed)
    }

    fun cycleRepeatPerAyah() {
        val next = when (_state.value.repeatPerAyah) {
            1 -> 3
            3 -> 5
            else -> 1
        }
        currentAyahRepeatCounter = 1
        _state.update { it.copy(repeatPerAyah = next) }
    }

    fun setLoopStart(ayahId: Int?) {
        _state.update { it.copy(loopStartAyahId = ayahId) }
    }

    fun setLoopEnd(ayahId: Int?) {
        _state.update { it.copy(loopEndAyahId = ayahId) }
    }

    fun clearLoop() {
        _state.update { it.copy(loopStartAyahId = null, loopEndAyahId = null) }
    }
}

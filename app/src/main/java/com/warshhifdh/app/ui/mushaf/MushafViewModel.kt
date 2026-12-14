package com.warshhifdh.app.ui.mushaf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.warshhifdh.app.audio.AudioPlaybackState
import com.warshhifdh.app.audio.AudioPlayerManager
import com.warshhifdh.app.audio.WarshReciter
import com.warshhifdh.app.data.local.dao.HizbThumnEntry
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.data.repository.MushafThemeMode
import com.warshhifdh.app.data.repository.PageContent
import com.warshhifdh.app.data.repository.QuranRepository
import com.warshhifdh.app.data.repository.RecognitionEngineMode
import com.warshhifdh.app.data.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BookmarkItem(
    val ayah: AyahEntity,
    val surahNameAr: String
)

data class MushafUiState(
    val initialPage: Int = 1,
    val currentPage: Int = 1,
    val themeMode: MushafThemeMode = MushafThemeMode.SEPIA,
    val surahs: List<SurahEntity> = emptyList(),
    val hizbThumnList: List<HizbThumnEntry> = emptyList(),
    val bookmarkedAyahIds: Set<Int> = emptySet(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val recognitionEngineMode: RecognitionEngineMode = RecognitionEngineMode.OFFLINE_WHISPER,
    val effectiveGeminiApiKey: String = "",
    val effectiveOpenRouterApiKey: String = "",
    val openRouterPaidAudioEnabled: Boolean = false,
    val tajwidColorsEnabled: Boolean = true,
    val isReady: Boolean = false
)

@HiltViewModel
class MushafViewModel @Inject constructor(
    private val quranRepository: QuranRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val audioPlayerManager: AudioPlayerManager
) : ViewModel() {

    val audioState: StateFlow<AudioPlaybackState> = audioPlayerManager.state

    private val _currentPage = MutableStateFlow(1)
    private val _initialPage = MutableStateFlow(1)
    private val _surahs = MutableStateFlow<List<SurahEntity>>(emptyList())
    private val _hizbThumnList = MutableStateFlow<List<HizbThumnEntry>>(emptyList())
    private val _isReady = MutableStateFlow(false)
    private val _pageCache = MutableStateFlow<Map<Int, PageContent>>(emptyMap())

    val pageCache: StateFlow<Map<Int, PageContent>> = _pageCache

    val uiState: StateFlow<MushafUiState> = combine(
        _initialPage,
        _currentPage,
        prefsRepository.themeMode,
        _surahs,
        _hizbThumnList,
        prefsRepository.bookmarkedAyahIds,
        _isReady,
        prefsRepository.recognitionEngineMode,
        prefsRepository.effectiveGeminiApiKey,
        prefsRepository.effectiveOpenRouterApiKey,
        prefsRepository.openRouterPaidAudioEnabled,
        prefsRepository.tajwidColorsEnabled
    ) { values ->
        val initPage = values[0] as Int
        val currPage = values[1] as Int
        val theme = values[2] as MushafThemeMode
        @Suppress("UNCHECKED_CAST")
        val surahs = values[3] as List<SurahEntity>
        @Suppress("UNCHECKED_CAST")
        val hizbList = values[4] as List<HizbThumnEntry>
        @Suppress("UNCHECKED_CAST")
        val bookmarkIds = values[5] as Set<Int>
        val ready = values[6] as Boolean
        val engineMode = values[7] as RecognitionEngineMode
        val apiKey = values[8] as String
        val openRouterKey = values[9] as String
        val openRouterPaidAudio = values[10] as Boolean
        val tajwidEnabled = values[11] as Boolean

        val surahMap = surahs.associateBy { it.id }
        val bookmarkAyahs = if (bookmarkIds.isNotEmpty()) {
            quranRepository.getAyahsByIds(bookmarkIds).map { ayah ->
                BookmarkItem(
                    ayah = ayah,
                    surahNameAr = surahMap[ayah.surahId]?.nameAr ?: ""
                )
            }
        } else {
            emptyList()
        }

        MushafUiState(
            initialPage = initPage,
            currentPage = currPage,
            themeMode = theme,
            surahs = surahs,
            hizbThumnList = hizbList,
            bookmarkedAyahIds = bookmarkIds,
            bookmarks = bookmarkAyahs,
            recognitionEngineMode = engineMode,
            effectiveGeminiApiKey = apiKey,
            effectiveOpenRouterApiKey = openRouterKey,
            openRouterPaidAudioEnabled = openRouterPaidAudio,
            tajwidColorsEnabled = tajwidEnabled,
            isReady = ready
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MushafUiState()
    )

    init {
        viewModelScope.launch {
            val savedPage = prefsRepository.lastPage.first()
            _initialPage.value = savedPage
            _currentPage.value = savedPage
            _surahs.value = quranRepository.getAllSurahs()
            _hizbThumnList.value = quranRepository.getHizbThumnIndex()
            loadPage(savedPage)
            _isReady.value = true
        }
    }

    fun onPageChanged(pageNumber: Int) {
        val clamped = pageNumber.coerceIn(1, 604)
        _currentPage.value = clamped
        viewModelScope.launch {
            prefsRepository.setLastPage(clamped)
            loadPage(clamped)
        }
    }

    fun loadPage(pageNumber: Int) {
        if (_pageCache.value.containsKey(pageNumber)) return
        viewModelScope.launch {
            val content = quranRepository.getPageContent(pageNumber)
            _pageCache.value = _pageCache.value + (pageNumber to content)
        }
    }

    fun setThemeMode(mode: MushafThemeMode) {
        viewModelScope.launch {
            prefsRepository.setThemeMode(mode)
        }
    }

    fun selectStartupEngineMode(
        mode: RecognitionEngineMode,
        customGeminiKey: String? = null,
        customOpenRouterKey: String? = null,
        openRouterPaidAudio: Boolean? = null
    ) {
        viewModelScope.launch {
            if (!customGeminiKey.isNullOrBlank()) {
                prefsRepository.setCustomGeminiApiKey(customGeminiKey)
            }
            if (!customOpenRouterKey.isNullOrBlank()) {
                prefsRepository.setCustomOpenRouterApiKey(customOpenRouterKey)
            }
            if (openRouterPaidAudio != null) {
                prefsRepository.setOpenRouterPaidAudioEnabled(openRouterPaidAudio)
            }
            prefsRepository.setRecognitionEngineMode(mode)
        }
    }

    fun setTajwidColorsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setTajwidColorsEnabled(enabled)
        }
    }

    fun toggleBookmark(ayahId: Int) {
        viewModelScope.launch {
            prefsRepository.toggleBookmark(ayahId)
        }
    }

    fun playFromPage(pageNumber: Int, startAyahId: Int? = null) {
        viewModelScope.launch {
            val content = _pageCache.value[pageNumber] ?: quranRepository.getPageContent(pageNumber)
            val surahMap = _surahs.value.associate { it.id to it.nameAr }
            audioPlayerManager.playAyahs(
                ayahs = content.ayahs,
                startAyahId = startAyahId,
                surahNames = surahMap
            )
        }
    }

    fun togglePlayPause() = audioPlayerManager.togglePlayPause()
    fun stopPlayback() = audioPlayerManager.stopPlayback()
    fun nextAyah() = audioPlayerManager.nextAyah()
    fun previousAyah() = audioPlayerManager.previousAyah()
    fun setReciter(reciter: WarshReciter) = audioPlayerManager.setReciter(reciter)
    fun setSpeed(speed: Float) = audioPlayerManager.setSpeed(speed)
    fun cycleRepeatPerAyah() = audioPlayerManager.cycleRepeatPerAyah()
    fun setLoopStart() = audioPlayerManager.setLoopStart(audioState.value.activeAyahId)
    fun setLoopEnd() = audioPlayerManager.setLoopEnd(audioState.value.activeAyahId)
    fun clearLoop() = audioPlayerManager.clearLoop()
}

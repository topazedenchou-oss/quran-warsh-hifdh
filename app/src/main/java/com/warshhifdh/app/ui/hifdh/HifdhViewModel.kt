package com.warshhifdh.app.ui.hifdh

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.warshhifdh.app.audio.AudioPlaybackState
import com.warshhifdh.app.audio.AudioPlayerManager
import com.warshhifdh.app.audio.WarshReciter
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.data.repository.HifdhRangeContent
import com.warshhifdh.app.data.repository.HifdhRepository
import com.warshhifdh.app.data.repository.MushafThemeMode
import com.warshhifdh.app.data.repository.QuranRepository
import com.warshhifdh.app.data.repository.RecognitionEngineMode
import com.warshhifdh.app.data.repository.UserPreferencesRepository
import com.warshhifdh.app.domain.matching.ArabicWarshNormalizer
import com.warshhifdh.app.domain.matching.WordMatcher
import com.warshhifdh.app.domain.model.HifdhMode
import com.warshhifdh.app.domain.model.HifdhRangeSpec
import com.warshhifdh.app.domain.model.HifdhWordItem
import com.warshhifdh.app.domain.model.WordState
import com.warshhifdh.app.speech.GeminiCallResult
import com.warshhifdh.app.speech.GeminiRecitationAnalysis
import com.warshhifdh.app.speech.GeminiSpeechClient
import com.warshhifdh.app.speech.OpenRouterAnalysisResult
import com.warshhifdh.app.speech.OpenRouterSpeechClient
import com.warshhifdh.app.speech.SpeechChunk
import com.warshhifdh.app.speech.TasmiiPlayer
import com.warshhifdh.app.speech.VoicePipeline
import com.warshhifdh.app.speech.WhisperEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

data class SessionSummary(
    val accuracyPct: Float,
    val correctCount: Int,
    val evaluatedCount: Int,
    val totalWordsCount: Int,
    val analysisDurationMs: Long,
    val geminiFeedback: String = "",
    val missedWords: List<HifdhWordItem>
)

data class HifdhUiState(
    val pageNumber: Int = 1,
    val activeRange: HifdhRangeSpec = HifdhRangeSpec.PageRange(1),
    val rangeLabel: String = "",
    val matchingPrecisionPct: Int = 60,
    val hasConfirmedRange: Boolean = false,
    val engineMode: RecognitionEngineMode = RecognitionEngineMode.OFFLINE_WHISPER,
    val hasGeminiKey: Boolean = false,
    val hasOpenRouterKey: Boolean = false,
    val tajwidColorsEnabled: Boolean = true,
    val isDarkTheme: Boolean = false,
    val geminiFeedback: String = "",
    val geminiFallbackUsed: Boolean = false,
    val openRouterCreditRequired: Boolean = false,
    val surahNames: List<String> = emptyList(),
    val surahsById: Map<Int, SurahEntity> = emptyMap(),
    val allSurahs: List<SurahEntity> = emptyList(),
    val currentPageSurahIds: Set<Int> = emptySet(),
    val totalAyahCount: Int = 0,
    val totalWordsCount: Int = 0,
    val correctWordsCount: Int = 0,
    val processedChunksCount: Int = 0,
    val mode: HifdhMode = HifdhMode.EMPTY_PAGE,
    val words: List<HifdhWordItem> = emptyList(),
    val cursorIndex: Int = 0,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val recordingSeconds: Int = 0,
    val hasRecording: Boolean = false,
    val isAnalyzing: Boolean = false,
    val isModelMissing: Boolean = false,
    val noSpeechDetected: Boolean = false,
    val lastTranscript: String = "",
    val lastAccuracyPct: Float? = null,
    val lastSummary: SessionSummary? = null,
    val showSummaryDialog: Boolean = false,
    val showRangeSheet: Boolean = false,
    val selectedErrorWord: HifdhWordItem? = null,
    val audioSelectMode: Boolean = false,
    val selectedAudioStartAyahId: Int? = null,
    val selectedAudioEndAyahId: Int? = null,
    val selectedAudioAyahIds: Set<Int> = emptySet()
)

@HiltViewModel
class HifdhViewModel @Inject constructor(
    private val quranRepository: QuranRepository,
    private val hifdhRepository: HifdhRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val voicePipeline: VoicePipeline,
    private val geminiSpeechClient: GeminiSpeechClient,
    private val openRouterSpeechClient: OpenRouterSpeechClient,
    private val tasmiiPlayer: TasmiiPlayer,
    private val audioPlayerManager: AudioPlayerManager
) : ViewModel() {

    private var wordMatcher = WordMatcher(similarityThreshold = 0.60f)
    private val _uiState = MutableStateFlow(HifdhUiState())
    val uiState: StateFlow<HifdhUiState> = _uiState.asStateFlow()

    val audioState: StateFlow<AudioPlaybackState> = audioPlayerManager.state
    val isPlayingRecording: StateFlow<Boolean> = tasmiiPlayer.isPlaying

    private val _hapticErrorEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val hapticErrorEvent: SharedFlow<Unit> = _hapticErrorEvent.asSharedFlow()

    private var currentGeminiApiKey: String = ""
    private var currentOpenRouterApiKey: String = ""
    private var openRouterPaidAudioEnabled: Boolean = false
    private var recordingJob: Job? = null
    private var liveAnalyzerJob: Job? = null
    private var speechChannel: Channel<SpeechChunk>? = null
    private var rawRangeWords: List<HifdhWordItem> = emptyList()
    private var loadedAyahs: List<AyahEntity> = emptyList()
    private val ayahTimeRanges = mutableMapOf<Int, Pair<Int, Int>>()
    private val dismissedWordIds = mutableSetOf<Int>()
    private val committedChunkTexts = mutableListOf<String>()
    private var lastChunkTailTokens: List<String> = emptyList()

    init {
        viewModelScope.launch {
            combine(
                prefsRepository.recognitionEngineMode,
                prefsRepository.effectiveGeminiApiKey,
                prefsRepository.effectiveOpenRouterApiKey,
                prefsRepository.openRouterPaidAudioEnabled,
                prefsRepository.tajwidColorsEnabled,
                prefsRepository.themeMode
            ) { values ->
                val mode = values[0] as RecognitionEngineMode
                val geminiKey = values[1] as String
                val orKey = values[2] as String
                val paidOrAudio = values[3] as Boolean
                val tajwidEnabled = values[4] as Boolean
                val theme = values[5] as MushafThemeMode

                currentGeminiApiKey = geminiKey
                currentOpenRouterApiKey = orKey
                openRouterPaidAudioEnabled = paidOrAudio
                _uiState.update {
                    it.copy(
                        engineMode = mode,
                        hasGeminiKey = geminiKey.isNotBlank(),
                        hasOpenRouterKey = orKey.isNotBlank(),
                        tajwidColorsEnabled = tajwidEnabled,
                        isDarkTheme = theme == MushafThemeMode.OLED_DARK
                    )
                }
            }.collect {}
        }
    }

    private fun needsLocalWhisper(mode: RecognitionEngineMode): Boolean {
        return mode == RecognitionEngineMode.OFFLINE_WHISPER ||
            (mode == RecognitionEngineMode.OPENROUTER_API && !openRouterPaidAudioEnabled)
    }

    fun selectEngineMode(mode: RecognitionEngineMode) {
        if (_uiState.value.isRecording || _uiState.value.isAnalyzing) return
        // [LLM API COMMENTED - LOCAL ONLY] Toujours forcer OFFLINE_WHISPER
        val resolvedMode = RecognitionEngineMode.OFFLINE_WHISPER
        /*
        val resolvedMode = when (mode) {
            RecognitionEngineMode.GEMINI_API -> if (currentGeminiApiKey.isNotBlank()) mode else RecognitionEngineMode.OFFLINE_WHISPER
            RecognitionEngineMode.OPENROUTER_API -> if (currentOpenRouterApiKey.isNotBlank()) mode else RecognitionEngineMode.OFFLINE_WHISPER
            RecognitionEngineMode.OFFLINE_WHISPER -> mode
        }
        */
        viewModelScope.launch {
            prefsRepository.setRecognitionEngineMode(resolvedMode)
            _uiState.update { it.copy(openRouterCreditRequired = false, geminiFallbackUsed = false) }
            if (needsLocalWhisper(resolvedMode) && voicePipeline.isModelAvailable()) {
                launch(Dispatchers.IO) { voicePipeline.prepareModel() }
            }
        }
    }

    fun loadPage(pageNumber: Int) {
        loadRangeInternal(
            spec = HifdhRangeSpec.PageRange(startPage = pageNumber, endPage = pageNumber),
            precisionPct = _uiState.value.matchingPrecisionPct,
            confirmed = false,
            openSheet = true
        )
    }

    fun applyConfiguredRange(spec: HifdhRangeSpec, precisionPct: Int) {
        loadRangeInternal(
            spec = spec,
            precisionPct = precisionPct,
            confirmed = true,
            openSheet = false
        )
    }

    private fun loadRangeInternal(
        spec: HifdhRangeSpec,
        precisionPct: Int,
        confirmed: Boolean,
        openSheet: Boolean
    ) {
        stopAndResetRecording()
        val clampedPrecision = precisionPct.coerceIn(50, 95)
        wordMatcher = WordMatcher(similarityThreshold = clampedPrecision / 100f)

        viewModelScope.launch {
            val content = quranRepository.getHifdhRangeContent(spec)
            val allWords = content.words.map { w ->
                val ayah = content.ayahsById[w.ayahId]
                HifdhWordItem(
                    id = w.id,
                    ayahId = w.ayahId,
                    lineNumber = w.lineNumber,
                    wordIndex = w.wordIndex,
                    textWarsh = w.textWarsh,
                    textNormalized = w.textNormalized,
                    state = WordState.HIDDEN,
                    surahId = ayah?.surahId ?: 1,
                    ayahNumber = ayah?.ayahNumber ?: 1,
                    pageNumber = w.pageNumber
                )
            }
            rawRangeWords = allWords
            loadedAyahs = content.words.map { it.ayahId }
                .distinct()
                .mapNotNull { content.ayahsById[it] }

            ayahTimeRanges.clear()
            dismissedWordIds.clear()
            committedChunkTexts.clear()
            lastChunkTailTokens = emptyList()

            val allSurahs = content.surahsById.values.sortedBy { it.id }
            val pageSurahIds = loadedAyahs.map { it.surahId }.toSet()
            val label = buildRangeLabel(content)

            _uiState.update {
                it.copy(
                    pageNumber = content.startPage,
                    activeRange = spec,
                    rangeLabel = label,
                    matchingPrecisionPct = clampedPrecision,
                    hasConfirmedRange = confirmed,
                    geminiFeedback = "",
                    geminiFallbackUsed = false,
                    openRouterCreditRequired = false,
                    surahNames = content.surahNames,
                    surahsById = content.surahsById,
                    allSurahs = allSurahs,
                    currentPageSurahIds = if (!confirmed) pageSurahIds else it.currentPageSurahIds,
                    totalAyahCount = content.ayahCount,
                    totalWordsCount = content.wordCount,
                    correctWordsCount = 0,
                    processedChunksCount = 0,
                    isModelMissing = !voicePipeline.isModelAvailable() && needsLocalWhisper(it.engineMode),
                    lastTranscript = "",
                    noSpeechDetected = false,
                    lastAccuracyPct = null,
                    lastSummary = null,
                    showSummaryDialog = false,
                    showRangeSheet = openSheet,
                    selectedErrorWord = null,
                    audioSelectMode = false,
                    selectedAudioStartAyahId = null,
                    selectedAudioEndAyahId = null,
                    selectedAudioAyahIds = emptySet()
                )
            }
            applyMode(_uiState.value.mode)
            if (needsLocalWhisper(_uiState.value.engineMode) && voicePipeline.isModelAvailable()) {
                launch(Dispatchers.IO) {
                    voicePipeline.prepareModel()
                }
            }
        }
    }

    suspend fun previewRange(spec: HifdhRangeSpec): HifdhRangeContent {
        return quranRepository.getHifdhRangeContent(spec)
    }

    fun openRangeSheet() {
        if (_uiState.value.isRecording || _uiState.value.isAnalyzing) return
        _uiState.update { it.copy(showRangeSheet = true) }
    }

    fun dismissRangeSheet() {
        _uiState.update { it.copy(showRangeSheet = false) }
    }

    private fun buildRangeLabel(content: HifdhRangeContent): String {
        val surahsLabel = content.surahNames.joinToString(" • ") { "سورة $it" }
        return when (val spec = content.spec) {
            is HifdhRangeSpec.AyahRange -> {
                if (spec.startSurahId == spec.endSurahId) {
                    val sName = content.surahsById[spec.startSurahId]?.nameAr ?: ""
                    "سورة $sName (${spec.startAyahNumber}–${spec.endAyahNumber})"
                } else {
                    val s1 = content.surahsById[spec.startSurahId]?.nameAr ?: ""
                    val s2 = content.surahsById[spec.endSurahId]?.nameAr ?: ""
                    "$s1 (${spec.startAyahNumber}) ← $s2 (${spec.endAyahNumber})"
                }
            }
            is HifdhRangeSpec.PageRange -> {
                if (content.startPage == content.endPage) {
                    "$surahsLabel • ص ${content.startPage}"
                } else {
                    "$surahsLabel • ص ${content.startPage}–${content.endPage}"
                }
            }
        }
    }

    fun setMode(mode: HifdhMode) {
        stopAndResetRecording()
        ayahTimeRanges.clear()
        dismissedWordIds.clear()
        committedChunkTexts.clear()
        lastChunkTailTokens = emptyList()
        _uiState.update {
            it.copy(
                mode = mode,
                correctWordsCount = 0,
                processedChunksCount = 0,
                geminiFeedback = "",
                geminiFallbackUsed = false,
                openRouterCreditRequired = false,
                lastTranscript = "",
                noSpeechDetected = false,
                lastAccuracyPct = null,
                lastSummary = null,
                showSummaryDialog = false,
                selectedErrorWord = null
            )
        }
        applyMode(mode)
    }

    private fun applyMode(mode: HifdhMode) {
        val updated = when (mode) {
            HifdhMode.EMPTY_PAGE -> rawRangeWords.map { it.copy(state = WordState.HIDDEN, errorReason = null) }
            HifdhMode.FIRST_WORDS -> {
                val firstAyahId = rawRangeWords.firstOrNull()?.ayahId
                rawRangeWords.map { word ->
                    if (word.ayahId == firstAyahId && word.wordIndex == 1) {
                        word.copy(state = WordState.HINT, errorReason = null)
                    } else {
                        word.copy(state = WordState.HIDDEN, errorReason = null)
                    }
                }
            }
            HifdhMode.FILL_BLANKS -> rawRangeWords.mapIndexed { idx, word ->
                val hide = (idx % 2 == 1) || (Random.nextInt(3) == 0)
                word.copy(state = if (hide) WordState.HIDDEN else WordState.CORRECT, errorReason = null)
            }
        }
        val firstHidden = updated.indexOfFirst { it.state == WordState.HIDDEN }
            .let { if (it < 0) updated.size else it }
        val correctCount = updated.count { it.state == WordState.CORRECT }

        _uiState.update {
            it.copy(words = updated, cursorIndex = firstHidden, correctWordsCount = correctCount)
        }
    }

    fun revealHint() {
        val state = _uiState.value
        val list = state.words.toMutableList()
        val idx = list.indices.drop(state.cursorIndex)
            .firstOrNull { list[it].state == WordState.HIDDEN }
            ?: return

        list[idx] = list[idx].copy(state = WordState.HINT)
        var nextCursor = list.indices.drop(idx + 1)
            .firstOrNull { list[it].state == WordState.HIDDEN }
            ?: list.size

        nextCursor = revealNextAyahFirstWordIfNeeded(state.mode, list, nextCursor)
        _uiState.update { it.copy(words = list, cursorIndex = nextCursor) }
    }

    private fun revealNextAyahFirstWordIfNeeded(
        mode: HifdhMode,
        words: MutableList<HifdhWordItem>,
        cursor: Int
    ): Int {
        if (mode != HifdhMode.FIRST_WORDS || cursor !in words.indices) return cursor
        val word = words[cursor]
        if (word.wordIndex == 1 && word.state == WordState.HIDDEN) {
            words[cursor] = word.copy(state = WordState.HINT)
            return words.indices.drop(cursor + 1)
                .firstOrNull { words[it].state == WordState.HIDDEN }
                ?: words.size
        }
        return cursor
    }

    fun toggleRecording() {
        if (_uiState.value.isAnalyzing) return
        if (!_uiState.value.hasConfirmedRange) {
            _uiState.update { it.copy(showRangeSheet = true) }
            return
        }
        if (_uiState.value.isRecording) {
            pauseRecording()
        } else {
            startOrResumeRecording()
        }
    }

    private fun startOrResumeRecording() {
        tasmiiPlayer.stopAndRelease()
        audioPlayerManager.stopPlayback()
        val shouldAppend = _uiState.value.isPaused
        if (!shouldAppend) {
            ayahTimeRanges.clear()
            dismissedWordIds.clear()
            committedChunkTexts.clear()
            lastChunkTailTokens = emptyList()
            applyMode(_uiState.value.mode)
        }

        val activeEngineMode = _uiState.value.engineMode
        val geminiKey = currentGeminiApiKey
        val openRouterKey = currentOpenRouterApiKey

        speechChannel?.close()
        val channel = Channel<SpeechChunk>(Channel.UNLIMITED)
        speechChannel = channel

        liveAnalyzerJob?.cancel()
        liveAnalyzerJob = viewModelScope.launch(Dispatchers.Default) {
            var openRouterAudioBlocked = !openRouterPaidAudioEnabled
            if (needsLocalWhisper(activeEngineMode) && voicePipeline.isModelAvailable()) {
                voicePipeline.prepareModel()
            }
            for (chunk in channel) {
                val contextPrompt = buildContextPrompt()
                // [LLM API COMMENTED - LOCAL ONLY] Exécution locale Whisper uniquement
                val rawTranscript = if (voicePipeline.isModelAvailable() && voicePipeline.prepareModel()) {
                    voicePipeline.transcribeChunk(chunk.samples, contextPrompt)
                } else {
                    ""
                }
                /*
                val rawTranscript = when (activeEngineMode) {
                    RecognitionEngineMode.GEMINI_API -> {
                        if (geminiKey.isNotBlank()) {
                            geminiSpeechClient.transcribeChunk(chunk.samples, geminiKey, contextPrompt)
                        } else {
                            voicePipeline.transcribeChunk(chunk.samples, contextPrompt)
                        }
                    }
                    RecognitionEngineMode.OPENROUTER_API -> {
                        if (!openRouterAudioBlocked && openRouterKey.isNotBlank()) {
                            val orRes = openRouterSpeechClient.transcribeChunk(chunk.samples, openRouterKey, contextPrompt)
                            if (orRes.paymentRequired) {
                                openRouterAudioBlocked = true
                                _uiState.update { it.copy(openRouterCreditRequired = true) }
                                if (voicePipeline.isModelAvailable() && voicePipeline.prepareModel()) {
                                    voicePipeline.transcribeChunk(chunk.samples, contextPrompt)
                                } else {
                                    ""
                                }
                            } else {
                                orRes.transcript
                            }
                        } else if (voicePipeline.isModelAvailable() && voicePipeline.prepareModel()) {
                            voicePipeline.transcribeChunk(chunk.samples, contextPrompt)
                        } else {
                            ""
                        }
                    }
                    RecognitionEngineMode.OFFLINE_WHISPER -> {
                        voicePipeline.transcribeChunk(chunk.samples, contextPrompt)
                    }
                }
                */
                if (rawTranscript.isBlank()) continue

                val dedupedTranscript = deduplicateBoundaryOverlap(rawTranscript)
                if (dedupedTranscript.isBlank()) continue

                committedChunkTexts.add(dedupedTranscript)

                val current = _uiState.value
                val startCursor = current.cursorIndex
                val result = wordMatcher.matchTranscript(
                    words = current.words,
                    currentIndex = startCursor,
                    transcript = dedupedTranscript
                )
                if (result.hadSkippedError) {
                    _hapticErrorEvent.tryEmit(Unit)
                }

                if (result.matchedAny) {
                    val updatedList = result.updatedWords.toMutableList()
                    for (idx in startCursor until result.nextCursorIndex.coerceAtMost(updatedList.size)) {
                        val aId = updatedList[idx].ayahId
                        val prev = ayahTimeRanges[aId]
                        ayahTimeRanges[aId] = if (prev == null) {
                            chunk.startMs to chunk.endMs
                        } else {
                            minOf(prev.first, chunk.startMs) to maxOf(prev.second, chunk.endMs)
                        }
                    }

                    var nextCursor = updatedList.indices
                        .drop(result.nextCursorIndex)
                        .firstOrNull { updatedList[it].state == WordState.HIDDEN }
                        ?: updatedList.size

                    nextCursor = revealNextAyahFirstWordIfNeeded(current.mode, updatedList, nextCursor)
                    val correctCount = updatedList.count { it.state == WordState.CORRECT }

                    _uiState.update {
                        it.copy(
                            words = updatedList,
                            cursorIndex = nextCursor,
                            correctWordsCount = correctCount,
                            processedChunksCount = committedChunkTexts.size,
                            lastTranscript = committedChunkTexts.joinToString(" ")
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            processedChunksCount = committedChunkTexts.size,
                            lastTranscript = committedChunkTexts.joinToString(" ")
                        )
                    }
                }
            }
        }

        recordingJob?.cancel()
        recordingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRecording = true,
                    isPaused = false,
                    audioSelectMode = false,
                    geminiFeedback = "",
                    geminiFallbackUsed = false,
                    openRouterCreditRequired = false,
                    noSpeechDetected = false,
                    processedChunksCount = if (shouldAppend) it.processedChunksCount else 0,
                    lastTranscript = if (shouldAppend) it.lastTranscript else ""
                )
            }
            voicePipeline.recordWithIncrementalChunks(
                append = shouldAppend,
                onDurationSeconds = { seconds ->
                    _uiState.update {
                        it.copy(recordingSeconds = seconds, hasRecording = true)
                    }
                },
                onSpeechChunk = { chunk ->
                    channel.trySend(chunk)
                }
            )
        }
    }

    private fun buildContextPrompt(): String {
        if (committedChunkTexts.isEmpty()) return WhisperEngine.DEFAULT_PROMPT
        val recentWords = committedChunkTexts.takeLast(2)
            .joinToString(" ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .takeLast(18)
        return recentWords.joinToString(" ").ifBlank { WhisperEngine.DEFAULT_PROMPT }
    }

    private fun deduplicateBoundaryOverlap(rawTranscript: String): String {
        val rawWords = rawTranscript.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (rawWords.isEmpty()) return ""
        val normWords = rawWords.map { ArabicWarshNormalizer.normalize(it) }

        var overlapCount = 0
        if (lastChunkTailTokens.isNotEmpty()) {
            val maxCheck = minOf(2, lastChunkTailTokens.size, normWords.size)
            for (k in maxCheck downTo 1) {
                val tailSlice = lastChunkTailTokens.takeLast(k)
                val headSlice = normWords.take(k)
                if (tailSlice == headSlice) {
                    overlapCount = k
                    break
                }
            }
        }
        lastChunkTailTokens = normWords.filter { it.isNotEmpty() }.takeLast(2)
        return rawWords.drop(overlapCount).joinToString(" ")
    }

    fun pauseRecording() {
        viewModelScope.launch {
            recordingJob?.cancel()
            recordingJob?.join()
            recordingJob = null
            speechChannel?.close()
            liveAnalyzerJob?.join()
            speechChannel = null
            liveAnalyzerJob = null

            val fileExists = voicePipeline.getRecordingFile().let { it.exists() && it.length() > 44L }
            _uiState.update {
                it.copy(
                    isRecording = false,
                    isPaused = true,
                    hasRecording = fileExists
                )
            }
        }
    }

    fun stopAndResetRecording() {
        recordingJob?.cancel()
        recordingJob = null
        speechChannel?.close()
        speechChannel = null
        liveAnalyzerJob?.cancel()
        liveAnalyzerJob = null
        tasmiiPlayer.stopAndRelease()
        _uiState.update {
            it.copy(
                isRecording = false,
                isPaused = false,
                recordingSeconds = 0,
                hasRecording = false,
                isAnalyzing = false
            )
        }
    }

    // --- Audio sur sélection de texte / versets en mode Hifdh ---

    fun toggleAudioSelectMode() {
        if (_uiState.value.isRecording || _uiState.value.isAnalyzing) return
        _uiState.update { it.copy(audioSelectMode = !it.audioSelectMode) }
    }

    fun onAyahSelectedForAudio(ayahId: Int, enterSelectMode: Boolean = false) {
        if (_uiState.value.isRecording || _uiState.value.isAnalyzing) return
        val orderedIds = loadedAyahs.map { it.id }
        if (ayahId !in orderedIds) return

        _uiState.update { state ->
            val currentStart = state.selectedAudioStartAyahId
            val currentEnd = state.selectedAudioEndAyahId
            val (newStart, newEnd) = when {
                currentStart == null -> ayahId to null
                currentEnd == null && ayahId != currentStart -> {
                    val idx1 = orderedIds.indexOf(currentStart)
                    val idx2 = orderedIds.indexOf(ayahId)
                    if (idx1 <= idx2) currentStart to ayahId else ayahId to currentStart
                }
                else -> ayahId to null
            }

            val selectedSet = computeSelectedAyahIds(orderedIds, newStart, newEnd)
            state.copy(
                audioSelectMode = if (enterSelectMode) true else state.audioSelectMode,
                selectedAudioStartAyahId = newStart,
                selectedAudioEndAyahId = newEnd,
                selectedAudioAyahIds = selectedSet
            )
        }
    }

    private fun computeSelectedAyahIds(
        orderedIds: List<Int>,
        startId: Int?,
        endId: Int?
    ): Set<Int> {
        if (startId == null) return emptySet()
        val startIdx = orderedIds.indexOf(startId)
        if (startIdx < 0) return emptySet()
        if (endId == null) return setOf(startId)
        val endIdx = orderedIds.indexOf(endId)
        if (endIdx < 0) return setOf(startId)
        val lo = minOf(startIdx, endIdx)
        val hi = maxOf(startIdx, endIdx)
        return orderedIds.subList(lo, hi + 1).toSet()
    }

    fun clearAudioSelection() {
        _uiState.update {
            it.copy(
                audioSelectMode = false,
                selectedAudioStartAyahId = null,
                selectedAudioEndAyahId = null,
                selectedAudioAyahIds = emptySet()
            )
        }
    }

    fun playSelectedAudio() {
        if (_uiState.value.isRecording || loadedAyahs.isEmpty()) return
        tasmiiPlayer.stopAndRelease()
        val state = _uiState.value
        val ayahsToPlay = if (state.selectedAudioAyahIds.isNotEmpty()) {
            loadedAyahs.filter { it.id in state.selectedAudioAyahIds }
        } else {
            loadedAyahs
        }
        if (ayahsToPlay.isEmpty()) return
        val surahMap = state.surahsById.mapValues { it.value.nameAr }
        audioPlayerManager.playAyahs(
            ayahs = ayahsToPlay,
            startAyahId = ayahsToPlay.first().id,
            surahNames = surahMap
        )
    }

    fun toggleAudioPlayPause() = audioPlayerManager.togglePlayPause()
    fun stopAudioPlayback() = audioPlayerManager.stopPlayback()
    fun nextAudioAyah() = audioPlayerManager.nextAyah()
    fun previousAudioAyah() = audioPlayerManager.previousAyah()
    fun setReciter(reciter: WarshReciter) = audioPlayerManager.setReciter(reciter)
    fun setSpeed(speed: Float) = audioPlayerManager.setSpeed(speed)
    fun cycleRepeatPerAyah() = audioPlayerManager.cycleRepeatPerAyah()
    fun setLoopStart() = audioPlayerManager.setLoopStart(audioState.value.activeAyahId)
    fun setLoopEnd() = audioPlayerManager.setLoopEnd(audioState.value.activeAyahId)
    fun clearLoop() = audioPlayerManager.clearLoop()

    // --- Réécoute & Correction ---

    fun togglePlayMyRecording() {
        audioPlayerManager.stopPlayback()
        tasmiiPlayer.togglePlay(voicePipeline.getRecordingFile())
    }

    fun playUserSegmentForAyah(ayahId: Int) {
        audioPlayerManager.stopPlayback()
        val file = voicePipeline.getRecordingFile()
        if (!file.exists() || file.length() <= 44L) return
        val range = ayahTimeRanges[ayahId]
        if (range != null) {
            tasmiiPlayer.playSegment(file, range.first, range.second)
        } else {
            val ayahs = _uiState.value.words.map { it.ayahId }.distinct()
            val pos = ayahs.indexOf(ayahId).coerceAtLeast(0)
            val totalMs = (_uiState.value.recordingSeconds * 1000).coerceAtLeast(3000)
            val slice = totalMs / ayahs.size.coerceAtLeast(1)
            val start = (pos * slice - 500).coerceAtLeast(0)
            val end = ((pos + 1) * slice + 500).coerceAtMost(totalMs)
            tasmiiPlayer.playSegment(file, start, end)
        }
    }

    fun playHosaryCorrectionForAyah(ayahId: Int) {
        tasmiiPlayer.stopAndRelease()
        audioPlayerManager.playHosaryAyahCorrection(ayahId)
    }

    fun selectErrorWord(word: HifdhWordItem) {
        if (word.state == WordState.ERROR) {
            _uiState.update { it.copy(selectedErrorWord = word) }
        }
    }

    fun clearSelectedErrorWord() {
        _uiState.update { it.copy(selectedErrorWord = null) }
    }

    fun dismissWordError(wordId: Int) {
        dismissedWordIds.add(wordId)
        val prevDuration = _uiState.value.lastSummary?.analysisDurationMs ?: 0L
        val prevFeedback = _uiState.value.geminiFeedback
        _uiState.update { state ->
            val updatedWords = state.words.map { word ->
                if (word.id == wordId && word.state == WordState.ERROR) {
                    word.copy(state = WordState.CORRECT, errorReason = null)
                } else {
                    word
                }
            }
            val summary = computeSummary(updatedWords, prevDuration, prevFeedback)
            state.copy(
                words = updatedWords,
                correctWordsCount = summary.correctCount,
                lastAccuracyPct = summary.accuracyPct,
                lastSummary = summary,
                selectedErrorWord = null
            )
        }
    }

    fun finishAndAnalyzeSession() {
        if (_uiState.value.isAnalyzing) return
        if (!_uiState.value.hasConfirmedRange) {
            _uiState.update { it.copy(showRangeSheet = true) }
            return
        }
        viewModelScope.launch {
            val analysisStartMs = System.currentTimeMillis()
            val file = voicePipeline.getRecordingFile()
            val wasRecordingOrPaused = _uiState.value.isRecording || _uiState.value.isPaused
            val activeMode = _uiState.value.engineMode

            _uiState.update {
                it.copy(
                    isRecording = false,
                    isPaused = false,
                    isAnalyzing = wasRecordingOrPaused || (file.exists() && file.length() > 44L),
                    noSpeechDetected = false,
                    geminiFallbackUsed = false
                )
            }

            recordingJob?.cancel()
            recordingJob?.join()
            recordingJob = null

            speechChannel?.close()
            if (needsLocalWhisper(activeMode)) {
                // En mode local ou OpenRouter gratuit (:free), attendre le petit reliquat local
                liveAnalyzerJob?.join()
            } else {
                // En mode audio cloud direct, annuler les requêtes live résiduelles pour lancer l'analyse finale sans attendre
                liveAnalyzerJob?.cancel()
            }
            speechChannel = null
            liveAnalyzerJob = null

            val hasFile = file.exists() && file.length() > 44L
            _uiState.update { it.copy(hasRecording = hasFile) }

            // [LLM API COMMENTED - LOCAL ONLY]
            /*
            if (hasFile && activeMode == RecognitionEngineMode.GEMINI_API && currentGeminiApiKey.isNotBlank()) {
                val current = _uiState.value
                when (
                    val res = geminiSpeechClient.analyzeFullRecitation(
                        wavFile = file,
                        expectedWords = current.words,
                        precisionPct = current.matchingPrecisionPct,
                        apiKey = currentGeminiApiKey
                    )
                ) {
                    is GeminiCallResult.Success -> {
                        applyCloudAnalysis(res.data, analysisStartMs, openDialogAfter = false)
                        return@launch
                    }
                    is GeminiCallResult.Failure -> {
                        _uiState.update { it.copy(geminiFallbackUsed = true) }
                    }
                }
            } else if (hasFile && activeMode == RecognitionEngineMode.OPENROUTER_API &&
                openRouterPaidAudioEnabled && currentOpenRouterApiKey.isNotBlank()
            ) {
                val current = _uiState.value
                when (
                    val res = openRouterSpeechClient.analyzeFullRecitation(
                        wavFile = file,
                        expectedWords = current.words,
                        precisionPct = current.matchingPrecisionPct,
                        apiKey = currentOpenRouterApiKey
                    )
                ) {
                    is OpenRouterAnalysisResult.Success -> {
                        applyCloudAnalysis(res.data, analysisStartMs, openDialogAfter = false)
                        return@launch
                    }
                    is OpenRouterAnalysisResult.PaymentRequired -> {
                        _uiState.update { it.copy(openRouterCreditRequired = true) }
                    }
                    is OpenRouterAnalysisResult.Failure -> {
                        _uiState.update { it.copy(geminiFallbackUsed = true) }
                    }
                }
            }
            */

            if (hasFile) {
                val incrementalTranscript = committedChunkTexts.joinToString(" ").trim()
                val effectiveTranscript = if (incrementalTranscript.isNotBlank()) {
                    incrementalTranscript
                } else if (voicePipeline.isModelAvailable() && voicePipeline.prepareModel()) {
                    voicePipeline.transcribeRecordedFile()
                } else {
                    ""
                }
                if (effectiveTranscript.isBlank() && !voicePipeline.isModelAvailable()) {
                    _uiState.update { it.copy(isAnalyzing = false, isModelMissing = true) }
                } else {
                    applyFinalAlignment(effectiveTranscript, analysisStartMs)
                }
            } else {
                val durationMs = System.currentTimeMillis() - analysisStartMs
                val finalState = _uiState.value
                val summary = computeSummary(finalState.words, durationMs, "")
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        correctWordsCount = summary.correctCount,
                        lastAccuracyPct = summary.accuracyPct,
                        lastSummary = summary
                    )
                }
            }
        }
    }

    private suspend fun applyCloudAnalysis(
        analysis: GeminiRecitationAnalysis,
        analysisStartMs: Long,
        openDialogAfter: Boolean
    ) {
        val current = _uiState.value
        if (analysis.lastEvaluatedIndex < 0 && analysis.transcript.isBlank()) {
            _uiState.update {
                it.copy(isAnalyzing = false, noSpeechDetected = true, lastTranscript = "")
            }
            finalizeAndPersistSummary(analysisStartMs, analysis.feedbackAr, openDialogAfter)
            return
        }

        val mergedWords = current.words.mapIndexed { idx, existing ->
            when {
                dismissedWordIds.contains(existing.id) ->
                    existing.copy(state = WordState.CORRECT, errorReason = null)
                idx > analysis.lastEvaluatedIndex ->
                    if (existing.state == WordState.HINT) existing else existing.copy(state = WordState.HIDDEN, errorReason = null)
                analysis.errorsByIndex.containsKey(idx) ->
                    existing.copy(state = WordState.ERROR, errorReason = analysis.errorsByIndex[idx])
                else ->
                    existing.copy(state = WordState.CORRECT, errorReason = null)
            }
        }
        if (analysis.errorsByIndex.isNotEmpty()) {
            _hapticErrorEvent.tryEmit(Unit)
        }
        val transcript = analysis.transcript.ifBlank {
            committedChunkTexts.joinToString(" ").trim()
        }
        _uiState.update {
            it.copy(
                words = mergedWords,
                correctWordsCount = mergedWords.count { w -> w.state == WordState.CORRECT },
                lastTranscript = transcript,
                geminiFeedback = analysis.feedbackAr,
                geminiFallbackUsed = false,
                isAnalyzing = false,
                noSpeechDetected = false
            )
        }
        finalizeAndPersistSummary(analysisStartMs, analysis.feedbackAr, openDialogAfter)
    }

    fun reanalyzeFullRecording() {
        if (_uiState.value.isAnalyzing || !_uiState.value.hasConfirmedRange) return
        val file = voicePipeline.getRecordingFile()
        if (!file.exists() || file.length() <= 44L) return

        viewModelScope.launch {
            val analysisStartMs = System.currentTimeMillis()
            _uiState.update {
                it.copy(isAnalyzing = true, showSummaryDialog = false, noSpeechDetected = false)
            }
            // [LLM API COMMENTED - LOCAL ONLY]
            /*
            val activeMode = _uiState.value.engineMode
            if (activeMode == RecognitionEngineMode.GEMINI_API && currentGeminiApiKey.isNotBlank()) {
                val res = geminiSpeechClient.analyzeFullRecitation(
                    wavFile = file,
                    expectedWords = _uiState.value.words,
                    precisionPct = _uiState.value.matchingPrecisionPct,
                    apiKey = currentGeminiApiKey
                )
                if (res is GeminiCallResult.Success) {
                    applyCloudAnalysis(res.data, analysisStartMs, openDialogAfter = true)
                    return@launch
                }
            } else if (activeMode == RecognitionEngineMode.OPENROUTER_API &&
                openRouterPaidAudioEnabled && currentOpenRouterApiKey.isNotBlank()
            ) {
                val res = openRouterSpeechClient.analyzeFullRecitation(
                    wavFile = file,
                    expectedWords = _uiState.value.words,
                    precisionPct = _uiState.value.matchingPrecisionPct,
                    apiKey = currentOpenRouterApiKey
                )
                if (res is OpenRouterAnalysisResult.Success) {
                    applyCloudAnalysis(res.data, analysisStartMs, openDialogAfter = true)
                    return@launch
                } else if (res is OpenRouterAnalysisResult.PaymentRequired) {
                    _uiState.update { it.copy(openRouterCreditRequired = true) }
                }
            }
            */

            if (voicePipeline.isModelAvailable() && voicePipeline.prepareModel()) {
                val fullTranscript = voicePipeline.transcribeRecordedFile()
                val effective = fullTranscript.ifBlank { committedChunkTexts.joinToString(" ").trim() }
                applyFinalAlignment(effective, analysisStartMs, openDialogAfter = true)
            } else {
                _uiState.update { it.copy(isAnalyzing = false) }
            }
        }
    }

    private suspend fun applyFinalAlignment(
        effectiveTranscript: String,
        analysisStartMs: Long,
        openDialogAfter: Boolean = false
    ) {
        val current = _uiState.value
        var feedback = current.geminiFeedback
        if (effectiveTranscript.isBlank()) {
            _uiState.update {
                it.copy(isAnalyzing = false, noSpeechDetected = true, lastTranscript = "")
            }
        } else {
            val aligned = wordMatcher.alignFullRecitation(current.words, effectiveTranscript)
            if (aligned.hadSkippedError) {
                _hapticErrorEvent.tryEmit(Unit)
            }
            val mergedWords = current.words.mapIndexed { idx, existing ->
                val newWord = aligned.updatedWords[idx]
                when {
                    dismissedWordIds.contains(existing.id) -> existing.copy(state = WordState.CORRECT)
                    existing.state == WordState.CORRECT -> existing
                    else -> newWord
                }
            }
            // [LLM API COMMENTED - LOCAL ONLY]
            /*
            if (current.engineMode == RecognitionEngineMode.OPENROUTER_API &&
                currentOpenRouterApiKey.isNotBlank()
            ) {
                val missedList = mergedWords.filter { it.state == WordState.ERROR }
                feedback = openRouterSpeechClient.evaluateTranscriptFeedback(
                    transcript = effectiveTranscript,
                    expectedWords = current.words,
                    lastEvaluatedIndex = (aligned.nextCursorIndex - 1).coerceAtLeast(0),
                    missedWords = missedList,
                    apiKey = currentOpenRouterApiKey
                )
            }
            */
            _uiState.update {
                it.copy(
                    words = mergedWords,
                    correctWordsCount = mergedWords.count { w -> w.state == WordState.CORRECT },
                    lastTranscript = effectiveTranscript,
                    geminiFeedback = feedback,
                    isAnalyzing = false,
                    noSpeechDetected = false
                )
            }
        }
        finalizeAndPersistSummary(analysisStartMs, feedback, openDialogAfter)
    }

    private suspend fun finalizeAndPersistSummary(
        analysisStartMs: Long,
        geminiFeedback: String,
        openDialogAfter: Boolean = false
    ) {
        val durationMs = System.currentTimeMillis() - analysisStartMs
        val finalState = _uiState.value
        val summary = computeSummary(finalState.words, durationMs, geminiFeedback)

        val (targetType, targetId) = when (val spec = finalState.activeRange) {
            is HifdhRangeSpec.PageRange -> "PAGE" to spec.startPage
            is HifdhRangeSpec.AyahRange -> "RANGE" to (finalState.words.firstOrNull()?.ayahId ?: spec.startSurahId)
        }
        runCatching {
            hifdhRepository.saveSession(
                targetType = targetType,
                targetId = targetId,
                accuracyPct = summary.accuracyPct,
                missedWordIds = summary.missedWords.map { it.id }
            )
        }
        _uiState.update {
            it.copy(
                correctWordsCount = summary.correctCount,
                lastAccuracyPct = summary.accuracyPct,
                lastSummary = summary,
                showSummaryDialog = openDialogAfter
            )
        }
    }

    private fun computeSummary(
        words: List<HifdhWordItem>,
        analysisDurationMs: Long,
        geminiFeedback: String
    ): SessionSummary {
        val evaluated = words.filter { it.state != WordState.HIDDEN }
        val totalEvaluated = evaluated.size.coerceAtLeast(1)
        val correctCount = evaluated.count { it.state == WordState.CORRECT }
        val accuracy = if (evaluated.isEmpty()) 0f else (correctCount.toFloat() / totalEvaluated.toFloat()) * 100f
        val missed = evaluated.filter { it.state != WordState.CORRECT }
        return SessionSummary(
            accuracyPct = accuracy,
            correctCount = correctCount,
            evaluatedCount = evaluated.size,
            totalWordsCount = words.size,
            analysisDurationMs = analysisDurationMs,
            geminiFeedback = geminiFeedback,
            missedWords = missed
        )
    }

    fun openSummary() {
        _uiState.update { it.copy(showSummaryDialog = true) }
    }

    fun dismissSummary() {
        _uiState.update { it.copy(showSummaryDialog = false) }
    }

    override fun onCleared() {
        recordingJob?.cancel()
        speechChannel?.close()
        liveAnalyzerJob?.cancel()
        tasmiiPlayer.stopAndRelease()
        audioPlayerManager.stopPlayback()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            voicePipeline.releaseEngine()
        }
        super.onCleared()
    }
}

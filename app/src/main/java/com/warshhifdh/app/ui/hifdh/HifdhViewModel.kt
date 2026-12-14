package com.warshhifdh.app.ui.hifdh

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.warshhifdh.app.audio.AudioPlayerManager
import com.warshhifdh.app.data.repository.HifdhRepository
import com.warshhifdh.app.data.repository.QuranRepository
import com.warshhifdh.app.domain.matching.WordMatcher
import com.warshhifdh.app.domain.model.HifdhMode
import com.warshhifdh.app.domain.model.HifdhWordItem
import com.warshhifdh.app.domain.model.WordState
import com.warshhifdh.app.speech.SpeechWindow
import com.warshhifdh.app.speech.TasmiiPlayer
import com.warshhifdh.app.speech.VoicePipeline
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

data class SessionSummary(
    val accuracyPct: Float,
    val missedWords: List<HifdhWordItem>
)

data class HifdhUiState(
    val pageNumber: Int = 1,
    val surahNames: List<String> = emptyList(),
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
    val selectedErrorWord: HifdhWordItem? = null
)

@HiltViewModel
class HifdhViewModel @Inject constructor(
    private val quranRepository: QuranRepository,
    private val hifdhRepository: HifdhRepository,
    private val voicePipeline: VoicePipeline,
    private val tasmiiPlayer: TasmiiPlayer,
    private val audioPlayerManager: AudioPlayerManager
) : ViewModel() {

    private val wordMatcher = WordMatcher()
    private val _uiState = MutableStateFlow(HifdhUiState())
    val uiState: StateFlow<HifdhUiState> = _uiState.asStateFlow()

    val isPlayingRecording: StateFlow<Boolean> = tasmiiPlayer.isPlaying

    private val _hapticErrorEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val hapticErrorEvent: SharedFlow<Unit> = _hapticErrorEvent.asSharedFlow()

    private var recordingJob: Job? = null
    private var liveAnalyzerJob: Job? = null
    private var speechChannel: Channel<SpeechWindow>? = null
    private var rawPageWords: List<HifdhWordItem> = emptyList()
    private val ayahTimeRanges = mutableMapOf<Int, Pair<Int, Int>>()
    private val dismissedWordIds = mutableSetOf<Int>()

    fun loadPage(pageNumber: Int) {
        stopAndResetRecording()
        viewModelScope.launch {
            val content = quranRepository.getPageContent(pageNumber)
            val allWords = content.lines.toSortedMap().values.flatten().map { w ->
                HifdhWordItem(
                    id = w.id,
                    ayahId = w.ayahId,
                    lineNumber = w.lineNumber,
                    wordIndex = w.wordIndex,
                    textWarsh = w.textWarsh,
                    textNormalized = w.textNormalized,
                    state = WordState.HIDDEN
                )
            }
            rawPageWords = allWords
            ayahTimeRanges.clear()
            dismissedWordIds.clear()
            _uiState.update {
                it.copy(
                    pageNumber = pageNumber,
                    surahNames = content.surahNames,
                    isModelMissing = !voicePipeline.isModelAvailable(),
                    lastTranscript = "",
                    noSpeechDetected = false,
                    lastAccuracyPct = null,
                    lastSummary = null,
                    showSummaryDialog = false,
                    selectedErrorWord = null
                )
            }
            applyMode(_uiState.value.mode)
            if (voicePipeline.isModelAvailable()) {
                launch(Dispatchers.IO) {
                    voicePipeline.prepareModel()
                }
            }
        }
    }

    fun setMode(mode: HifdhMode) {
        stopAndResetRecording()
        ayahTimeRanges.clear()
        dismissedWordIds.clear()
        _uiState.update {
            it.copy(
                mode = mode,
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
            HifdhMode.EMPTY_PAGE -> rawPageWords.map { it.copy(state = WordState.HIDDEN) }
            HifdhMode.FIRST_WORDS -> {
                val firstAyahId = rawPageWords.firstOrNull()?.ayahId
                rawPageWords.map { word ->
                    if (word.ayahId == firstAyahId && word.wordIndex == 1) {
                        word.copy(state = WordState.HINT)
                    } else {
                        word.copy(state = WordState.HIDDEN)
                    }
                }
            }
            HifdhMode.FILL_BLANKS -> rawPageWords.mapIndexed { idx, word ->
                val hide = (idx % 2 == 1) || (Random.nextInt(3) == 0)
                word.copy(state = if (hide) WordState.HIDDEN else WordState.CORRECT)
            }
        }
        val firstHidden = updated.indexOfFirst { it.state == WordState.HIDDEN }
            .let { if (it < 0) updated.size else it }

        _uiState.update {
            it.copy(words = updated, cursorIndex = firstHidden)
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
        if (_uiState.value.isRecording) {
            pauseRecording()
        } else {
            startOrResumeRecording()
        }
    }

    private fun startOrResumeRecording() {
        tasmiiPlayer.stopAndRelease()
        val shouldAppend = _uiState.value.isPaused
        if (!shouldAppend) {
            ayahTimeRanges.clear()
            dismissedWordIds.clear()
            applyMode(_uiState.value.mode)
        }

        speechChannel?.close()
        val channel = Channel<SpeechWindow>(Channel.CONFLATED)
        speechChannel = channel

        liveAnalyzerJob?.cancel()
        liveAnalyzerJob = viewModelScope.launch(Dispatchers.Default) {
            if (voicePipeline.isModelAvailable()) {
                voicePipeline.prepareModel()
            }
            for (window in channel) {
                val transcript = voicePipeline.transcribeWindow(window.samples)
                if (transcript.isBlank()) continue

                val current = _uiState.value
                val startCursor = current.cursorIndex
                val result = wordMatcher.matchTranscript(
                    words = current.words,
                    currentIndex = startCursor,
                    transcript = transcript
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
                            window.startMs to window.endMs
                        } else {
                            minOf(prev.first, window.startMs) to maxOf(prev.second, window.endMs)
                        }
                    }

                    var nextCursor = updatedList.indices
                        .drop(result.nextCursorIndex)
                        .firstOrNull { updatedList[it].state == WordState.HIDDEN }
                        ?: updatedList.size

                    nextCursor = revealNextAyahFirstWordIfNeeded(current.mode, updatedList, nextCursor)

                    _uiState.update {
                        val combinedTranscript = if (it.lastTranscript.isBlank()) transcript
                        else "${it.lastTranscript} $transcript"
                        it.copy(
                            words = updatedList,
                            cursorIndex = nextCursor,
                            lastTranscript = combinedTranscript
                        )
                    }
                } else {
                    _uiState.update {
                        val combinedTranscript = if (it.lastTranscript.isBlank()) transcript
                        else "${it.lastTranscript} $transcript"
                        it.copy(lastTranscript = combinedTranscript)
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
                    noSpeechDetected = false,
                    lastTranscript = if (shouldAppend) it.lastTranscript else ""
                )
            }
            voicePipeline.recordWithLiveWindows(
                append = shouldAppend,
                onDurationSeconds = { seconds ->
                    _uiState.update {
                        it.copy(recordingSeconds = seconds, hasRecording = true)
                    }
                },
                onSpeechWindow = { window ->
                    channel.trySend(window)
                }
            )
        }
    }

    fun pauseRecording() {
        recordingJob?.cancel()
        recordingJob = null
        speechChannel?.close()
        speechChannel = null
        liveAnalyzerJob?.cancel()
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

    fun togglePlayMyRecording() {
        tasmiiPlayer.togglePlay(voicePipeline.getRecordingFile())
    }

    fun playUserSegmentForAyah(ayahId: Int) {
        val file = voicePipeline.getRecordingFile()
        if (!file.exists() || file.length() <= 44L) return
        val range = ayahTimeRanges[ayahId]
        if (range != null) {
            tasmiiPlayer.playSegment(file, range.first, range.second)
        } else {
            // Estimation proportionnelle si alignement global sans fenêtre live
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
        _uiState.update { state ->
            val updatedWords = state.words.map { word ->
                if (word.id == wordId && word.state == WordState.ERROR) {
                    word.copy(state = WordState.CORRECT)
                } else {
                    word
                }
            }
            val summary = computeSummary(updatedWords)
            state.copy(
                words = updatedWords,
                lastAccuracyPct = summary.accuracyPct,
                lastSummary = summary,
                selectedErrorWord = null
            )
        }
    }

    fun finishAndAnalyzeSession() {
        if (_uiState.value.isAnalyzing) return
        viewModelScope.launch {
            recordingJob?.cancel()
            recordingJob?.join()
            recordingJob = null
            speechChannel?.close()
            speechChannel = null
            liveAnalyzerJob?.cancel()
            liveAnalyzerJob?.join()
            liveAnalyzerJob = null

            val file = voicePipeline.getRecordingFile()
            val hasFile = file.exists() && file.length() > 44L

            _uiState.update {
                it.copy(
                    isRecording = false,
                    isPaused = false,
                    hasRecording = hasFile,
                    isAnalyzing = hasFile,
                    noSpeechDetected = false
                )
            }

            if (hasFile && voicePipeline.isModelAvailable()) {
                val ready = voicePipeline.prepareModel()
                if (ready) {
                    val fullTranscript = voicePipeline.transcribeRecordedFile()
                    val current = _uiState.value
                    val effectiveTranscript = fullTranscript.ifBlank { current.lastTranscript }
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
                        _uiState.update {
                            it.copy(
                                words = mergedWords,
                                lastTranscript = effectiveTranscript,
                                isAnalyzing = false,
                                noSpeechDetected = false
                            )
                        }
                    }
                } else {
                    _uiState.update { it.copy(isAnalyzing = false, isModelMissing = true) }
                }
            } else {
                _uiState.update { it.copy(isAnalyzing = false) }
            }

            val finalState = _uiState.value
            val summary = computeSummary(finalState.words)

            runCatching {
                hifdhRepository.saveSession(
                    targetType = "PAGE",
                    targetId = finalState.pageNumber,
                    accuracyPct = summary.accuracyPct,
                    missedWordIds = summary.missedWords.map { it.id }
                )
            }
            _uiState.update {
                it.copy(
                    lastAccuracyPct = summary.accuracyPct,
                    lastSummary = summary,
                    showSummaryDialog = false
                )
            }
        }
    }

    private fun computeSummary(words: List<HifdhWordItem>): SessionSummary {
        val evaluated = words.filter { it.state != WordState.HIDDEN }
        val total = evaluated.size.coerceAtLeast(1)
        val correctCount = evaluated.count { it.state == WordState.CORRECT }
        val accuracy = if (evaluated.isEmpty()) 0f else (correctCount.toFloat() / total.toFloat()) * 100f
        val missed = evaluated.filter { it.state != WordState.CORRECT }
        return SessionSummary(accuracyPct = accuracy, missedWords = missed)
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
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            voicePipeline.releaseEngine()
        }
        super.onCleared()
    }
}

package com.warshhifdh.app.ui.hifdh

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.warshhifdh.app.data.repository.HifdhRepository
import com.warshhifdh.app.data.repository.QuranRepository
import com.warshhifdh.app.domain.matching.WordMatcher
import com.warshhifdh.app.domain.model.HifdhMode
import com.warshhifdh.app.domain.model.HifdhWordItem
import com.warshhifdh.app.domain.model.WordState
import com.warshhifdh.app.speech.TasmiiPlayer
import com.warshhifdh.app.speech.VoicePipeline
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
    val showSummaryDialog: Boolean = false
)

@HiltViewModel
class HifdhViewModel @Inject constructor(
    private val quranRepository: QuranRepository,
    private val hifdhRepository: HifdhRepository,
    private val voicePipeline: VoicePipeline,
    private val tasmiiPlayer: TasmiiPlayer
) : ViewModel() {

    private val wordMatcher = WordMatcher()
    private val _uiState = MutableStateFlow(HifdhUiState())
    val uiState: StateFlow<HifdhUiState> = _uiState.asStateFlow()

    val isPlayingRecording: StateFlow<Boolean> = tasmiiPlayer.isPlaying

    private val _hapticErrorEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val hapticErrorEvent: SharedFlow<Unit> = _hapticErrorEvent.asSharedFlow()

    private var recordingJob: Job? = null
    private var rawPageWords: List<HifdhWordItem> = emptyList()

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
            _uiState.update {
                it.copy(
                    pageNumber = pageNumber,
                    surahNames = content.surahNames,
                    isModelMissing = !voicePipeline.isModelAvailable(),
                    lastTranscript = "",
                    noSpeechDetected = false,
                    lastAccuracyPct = null,
                    lastSummary = null,
                    showSummaryDialog = false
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
        _uiState.update {
            it.copy(
                mode = mode,
                lastTranscript = "",
                noSpeechDetected = false,
                lastAccuracyPct = null,
                lastSummary = null,
                showSummaryDialog = false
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
            applyMode(_uiState.value.mode)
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
            voicePipeline.recordToFile(append = shouldAppend) { seconds ->
                _uiState.update {
                    it.copy(recordingSeconds = seconds, hasRecording = true)
                }
            }
        }
    }

    fun pauseRecording() {
        recordingJob?.cancel()
        recordingJob = null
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

    fun finishAndAnalyzeSession() {
        if (_uiState.value.isAnalyzing) return
        viewModelScope.launch {
            recordingJob?.cancel()
            recordingJob?.join()
            recordingJob = null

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
                    val transcript = voicePipeline.transcribeRecordedFile()
                    val current = _uiState.value
                    if (transcript.isBlank()) {
                        _uiState.update {
                            it.copy(isAnalyzing = false, noSpeechDetected = true, lastTranscript = "")
                        }
                    } else {
                        val aligned = wordMatcher.alignFullRecitation(current.words, transcript)
                        if (aligned.hadSkippedError) {
                            _hapticErrorEvent.tryEmit(Unit)
                        }
                        _uiState.update {
                            it.copy(
                                words = aligned.updatedWords,
                                lastTranscript = transcript,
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
            val evaluated = finalState.words.filter { it.state != WordState.HIDDEN }
            val total = evaluated.size.coerceAtLeast(1)
            val correctCount = evaluated.count { it.state == WordState.CORRECT }
            val accuracy = if (evaluated.isEmpty()) 0f else (correctCount.toFloat() / total.toFloat()) * 100f
            val missed = evaluated.filter { it.state != WordState.CORRECT }

            runCatching {
                hifdhRepository.saveSession(
                    targetType = "PAGE",
                    targetId = finalState.pageNumber,
                    accuracyPct = accuracy,
                    missedWordIds = missed.map { it.id }
                )
            }
            _uiState.update {
                it.copy(
                    lastAccuracyPct = accuracy,
                    lastSummary = SessionSummary(accuracyPct = accuracy, missedWords = missed),
                    showSummaryDialog = false
                )
            }
        }
    }

    fun openSummary() {
        _uiState.update { it.copy(showSummaryDialog = true) }
    }

    fun dismissSummary() {
        _uiState.update { it.copy(showSummaryDialog = false) }
    }

    override fun onCleared() {
        recordingJob?.cancel()
        recordingJob = null
        tasmiiPlayer.stopAndRelease()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            voicePipeline.releaseEngine()
        }
        super.onCleared()
    }
}

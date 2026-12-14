package com.warshhifdh.app.ui.hifdh

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warshhifdh.app.R
import com.warshhifdh.app.data.repository.RecognitionEngineMode
import com.warshhifdh.app.domain.model.HifdhMode
import com.warshhifdh.app.domain.model.HifdhWordItem
import com.warshhifdh.app.domain.model.WordState
import com.warshhifdh.app.ui.components.AudioPlayerBar
import com.warshhifdh.app.ui.components.SurahHeaderBanner
import com.warshhifdh.app.ui.components.toArabicIndicDigits
import com.warshhifdh.app.ui.theme.WarshTajwidHighlighter
import com.warshhifdh.app.ui.theme.rememberWarshFontFamily
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun HifdhScreen(
    pageNumber: Int,
    viewModel: HifdhViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val isPlayingRecording by viewModel.isPlayingRecording.collectAsStateWithLifecycle()
    val warshFont = rememberWarshFontFamily()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val micPermissionMessage = stringResource(R.string.hifdh_mic_permission)
    var showEngineMenu by remember { mutableStateOf(false) }

    LaunchedEffect(pageNumber) {
        viewModel.loadPage(pageNumber)
    }

    LaunchedEffect(Unit) {
        viewModel.hapticErrorEvent.collect {
            triggerErrorVibration(context)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleRecording()
        } else {
            scope.launch { snackbarHostState.showSnackbar(micPermissionMessage) }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.stopAndResetRecording()
                        viewModel.stopAudioPlayback()
                        onBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.hifdh_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = "${stringResource(R.string.hifdh_title)} • ${stringResource(R.string.page_label, uiState.pageNumber)}",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    Box {
                        FilterChip(
                            selected = uiState.engineMode != RecognitionEngineMode.OFFLINE_WHISPER,
                            enabled = !uiState.isRecording && !uiState.isAnalyzing,
                            onClick = { showEngineMenu = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (uiState.engineMode) {
                                        RecognitionEngineMode.GEMINI_API -> Icons.Default.CloudDone
                                        RecognitionEngineMode.OPENROUTER_API -> Icons.Default.Hub
                                        RecognitionEngineMode.OFFLINE_WHISPER -> Icons.Default.PhoneAndroid
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    stringResource(
                                        when (uiState.engineMode) {
                                            RecognitionEngineMode.GEMINI_API -> R.string.engine_badge_gemini
                                            RecognitionEngineMode.OPENROUTER_API -> R.string.engine_badge_openrouter
                                            RecognitionEngineMode.OFFLINE_WHISPER -> R.string.engine_badge_offline
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                        DropdownMenu(
                            expanded = showEngineMenu,
                            onDismissRequest = { showEngineMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.engine_badge_gemini)) },
                                enabled = uiState.hasGeminiKey,
                                leadingIcon = { Icon(Icons.Default.CloudDone, contentDescription = null) },
                                onClick = {
                                    viewModel.selectEngineMode(RecognitionEngineMode.GEMINI_API)
                                    showEngineMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.engine_badge_openrouter)) },
                                enabled = uiState.hasOpenRouterKey,
                                leadingIcon = { Icon(Icons.Default.Hub, contentDescription = null) },
                                onClick = {
                                    viewModel.selectEngineMode(RecognitionEngineMode.OPENROUTER_API)
                                    showEngineMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.engine_badge_offline)) },
                                leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                                onClick = {
                                    viewModel.selectEngineMode(RecognitionEngineMode.OFFLINE_WHISPER)
                                    showEngineMenu = false
                                }
                            )
                        }
                    }
                    IconButton(
                        enabled = !uiState.isRecording && !uiState.isAnalyzing,
                        onClick = viewModel::openRangeSheet
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = stringResource(R.string.hifdh_select_range)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (audioState.hasMedia && !uiState.isRecording) {
                    AudioPlayerBar(
                        audioState = audioState,
                        onTogglePlayPause = viewModel::toggleAudioPlayPause,
                        onStop = viewModel::stopAudioPlayback,
                        onNext = viewModel::nextAudioAyah,
                        onPrev = viewModel::previousAudioAyah,
                        onSelectReciter = viewModel::setReciter,
                        onSelectSpeed = viewModel::setSpeed,
                        onCycleRepeat = viewModel::cycleRepeatPerAyah,
                        onSetLoopStart = viewModel::setLoopStart,
                        onSetLoopEnd = viewModel::setLoopEnd,
                        onClearLoop = viewModel::clearLoop
                    )
                }

                Surface(tonalElevation = 6.dp, shadowElevation = 8.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.hasRecording && !uiState.isRecording && !uiState.isAnalyzing) {
                            FilledTonalButton(
                                onClick = viewModel::togglePlayMyRecording,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (isPlayingRecording) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.padding(4.dp))
                                Text(
                                    stringResource(
                                        if (isPlayingRecording) R.string.hifdh_stop_mine else R.string.hifdh_listen_mine
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                enabled = uiState.hasConfirmedRange && !uiState.isAnalyzing && uiState.words.isNotEmpty(),
                                onClick = {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        viewModel.toggleRecording()
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = when {
                                        uiState.isRecording -> Color(0xFFEF6C00)
                                        uiState.isPaused -> Color(0xFF2E7D32)
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when {
                                        uiState.isRecording -> Icons.Default.Pause
                                        uiState.isPaused -> Icons.Default.PlayArrow
                                        else -> Icons.Default.Mic
                                    },
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.padding(4.dp))
                                Text(
                                    text = when {
                                        uiState.isRecording -> stringResource(R.string.hifdh_mic_pause)
                                        uiState.isPaused -> stringResource(R.string.hifdh_mic_resume)
                                        else -> stringResource(R.string.hifdh_mic_start)
                                    }
                                )
                            }

                            FilledTonalButton(
                                enabled = !uiState.isAnalyzing && uiState.words.isNotEmpty(),
                                onClick = viewModel::revealHint
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null)
                                Spacer(modifier = Modifier.padding(3.dp))
                                Text(stringResource(R.string.hifdh_hint))
                            }

                            OutlinedButton(
                                enabled = uiState.hasConfirmedRange && !uiState.isAnalyzing && uiState.words.isNotEmpty(),
                                onClick = viewModel::finishAndAnalyzeSession
                            ) {
                                if (uiState.isAnalyzing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                }
                                Spacer(modifier = Modifier.padding(3.dp))
                                Text(stringResource(R.string.hifdh_finish))
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (!uiState.hasConfirmedRange) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.hifdh_filter_required_banner),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.padding(4.dp))
                        Button(onClick = viewModel::openRangeSheet) {
                            Text(stringResource(R.string.hifdh_select_range))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Carte récapitulative du مقطع (Plage) + bouton تحديد النطاق + écoute audio
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.rangeLabel.ifBlank {
                                    stringResource(R.string.page_label, uiState.pageNumber)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${stringResource(R.string.ayah_count_label, uiState.totalAyahCount)} • ${uiState.totalWordsCount} كلمة • ${stringResource(R.string.hifdh_precision_badge, uiState.matchingPrecisionPct)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            enabled = !uiState.isRecording && !uiState.isAnalyzing,
                            onClick = viewModel::openRangeSheet
                        ) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.padding(3.dp))
                            Text(stringResource(R.string.hifdh_select_range))
                        }
                    }

                    // Contrôles pour sélectionner du texte / des versets et écouter la récitation audio
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = uiState.audioSelectMode,
                            enabled = !uiState.isRecording && !uiState.isAnalyzing,
                            onClick = viewModel::toggleAudioSelectMode,
                            leadingIcon = {
                                Icon(
                                    Icons.Default.TouchApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    stringResource(
                                        if (uiState.audioSelectMode) R.string.hifdh_audio_select_done
                                        else R.string.hifdh_audio_select_mode
                                    )
                                )
                            }
                        )

                        FilledTonalButton(
                            enabled = !uiState.isRecording && !uiState.isAnalyzing && uiState.words.isNotEmpty(),
                            onClick = viewModel::playSelectedAudio
                        ) {
                            Icon(
                                Icons.Default.PlayCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.padding(3.dp))
                            val selCount = uiState.selectedAudioAyahIds.size
                            Text(
                                text = when {
                                    selCount == 1 -> stringResource(R.string.hifdh_audio_listen_one)
                                    selCount > 1 -> stringResource(R.string.hifdh_audio_listen_selected, selCount)
                                    else -> stringResource(R.string.hifdh_audio_listen_range)
                                }
                            )
                        }

                        if (uiState.selectedAudioAyahIds.isNotEmpty()) {
                            OutlinedButton(
                                enabled = !uiState.isRecording && !uiState.isAnalyzing,
                                onClick = viewModel::clearAudioSelection
                            ) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.padding(2.dp))
                                Text(stringResource(R.string.hifdh_audio_clear_selection))
                            }
                        }
                    }

                    if (uiState.audioSelectMode) {
                        Text(
                            text = stringResource(R.string.hifdh_audio_select_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.mode == HifdhMode.EMPTY_PAGE,
                    onClick = { viewModel.setMode(HifdhMode.EMPTY_PAGE) },
                    label = { Text(stringResource(R.string.hifdh_mode_empty)) }
                )
                FilterChip(
                    selected = uiState.mode == HifdhMode.FIRST_WORDS,
                    onClick = { viewModel.setMode(HifdhMode.FIRST_WORDS) },
                    label = { Text(stringResource(R.string.hifdh_mode_first)) }
                )
                FilterChip(
                    selected = uiState.mode == HifdhMode.FILL_BLANKS,
                    onClick = { viewModel.setMode(HifdhMode.FILL_BLANKS) },
                    label = { Text(stringResource(R.string.hifdh_mode_blanks)) }
                )
            }

            if (uiState.isRecording || uiState.isPaused || uiState.isAnalyzing || uiState.noSpeechDetected || uiState.lastTranscript.isNotBlank() || uiState.lastAccuracyPct != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        val mins = uiState.recordingSeconds / 60
                        val secs = uiState.recordingSeconds % 60
                        when {
                            uiState.isAnalyzing -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.hifdh_analyzing),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            uiState.isRecording -> Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.hifdh_recording_timer, mins, secs),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFC62828),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(
                                        R.string.hifdh_live_progress_count,
                                        uiState.correctWordsCount,
                                        uiState.totalWordsCount
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF1B5E20),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            uiState.isPaused -> Text(
                                text = stringResource(R.string.hifdh_paused_label, mins, secs),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (uiState.isRecording && uiState.processedChunksCount > 0) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.hifdh_chunks_processed, uiState.processedChunksCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (uiState.noSpeechDetected) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.hifdh_no_speech_detected),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD32F2F)
                            )
                        }
                        if (uiState.lastAccuracyPct != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val summary = uiState.lastSummary
                                Text(
                                    text = if (summary != null) {
                                        stringResource(
                                            R.string.hifdh_correct_words_count,
                                            summary.correctCount,
                                            summary.evaluatedCount.coerceAtLeast(summary.correctCount),
                                            uiState.lastAccuracyPct!!.roundToInt()
                                        )
                                    } else {
                                        stringResource(
                                            R.string.hifdh_accuracy_label,
                                            uiState.lastAccuracyPct!!.roundToInt()
                                        )
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF1B5E20),
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = viewModel::openSummary) {
                                    Text(stringResource(R.string.hifdh_details))
                                }
                            }
                            uiState.lastSummary?.takeIf { it.analysisDurationMs > 0L }?.let { summary ->
                                Text(
                                    text = stringResource(
                                        R.string.hifdh_analysis_time,
                                        summary.analysisDurationMs / 1000.0
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (uiState.lastTranscript.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.hifdh_heard_label, uiState.lastTranscript),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3
                            )
                        }
                        if (uiState.openRouterCreditRequired) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.hifdh_openrouter_credit_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFEF6C00)
                            )
                        }
                        if (uiState.geminiFallbackUsed) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.hifdh_gemini_fallback_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFEF6C00)
                            )
                        }
                        if (uiState.geminiFeedback.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.hifdh_gemini_feedback_label, uiState.geminiFeedback),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (uiState.isModelMissing) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.hifdh_model_missing),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))

            val underlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
            val activeCursorColor = MaterialTheme.colorScheme.primary
            val lastWordIdByAyah = remember(uiState.words) {
                uiState.words.groupBy { it.ayahId }
                    .mapValues { (_, list) -> list.maxByOrNull { it.wordIndex }?.id }
            }
            val wordIndexMap = remember(uiState.words) {
                uiState.words.mapIndexed { idx, item -> item.id to idx }.toMap()
            }
            val pagesMap = remember(uiState.words) {
                uiState.words.groupBy { it.pageNumber }.toSortedMap()
            }
            val isMultiPage = pagesMap.size > 1

            pagesMap.forEach { (pageNum, pageWords) ->
                if (isMultiPage) {
                    Text(
                        text = "── ${stringResource(R.string.page_label, pageNum)} ──",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 6.dp)
                    )
                }

                val lines = pageWords.groupBy { it.lineNumber }.toSortedMap()
                lines.forEach { (_, lineWords) ->
                    val firstWord = lineWords.firstOrNull()
                    if (firstWord != null && firstWord.ayahNumber == 1 && firstWord.wordIndex == 1) {
                        val surah = uiState.surahsById[firstWord.surahId]
                        SurahHeaderBanner(
                            surahNameAr = surah?.nameAr ?: "",
                            ayahCount = surah?.ayahCountWarsh,
                            showBasmala = firstWord.surahId != 9,
                            warshFont = warshFont
                        )
                    }

                    val segments = groupHifdhWordsByAyah(lineWords)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalArrangement = Arrangement.Center
                    ) {
                        segments.forEach { (ayahId, segmentWords) ->
                            val ayahNum = segmentWords.firstOrNull()?.ayahNumber ?: 1
                            val endsAyah = segmentWords.any { it.id == lastWordIdByAyah[ayahId] }
                            val isSelectedForAudio = ayahId in uiState.selectedAudioAyahIds
                            val isActivePlayingAyah = audioState.activeAyahId == ayahId

                            val ayahHighlightModifier = when {
                                isActivePlayingAyah -> Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF2E7D32).copy(alpha = 0.25f))
                                isSelectedForAudio -> Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                else -> Modifier
                            }

                            segmentWords.forEach { word ->
                                val globalIdx = wordIndexMap[word.id] ?: -1
                                val isActiveCursor = uiState.isRecording && globalIdx == uiState.cursorIndex
                                val baseTextColor = when (word.state) {
                                    WordState.HIDDEN -> Color.Transparent
                                    WordState.CORRECT -> Color(0xFF1B5E20)
                                    WordState.ERROR -> Color(0xFFD32F2F)
                                    WordState.HINT -> Color(0xFFEF6C00)
                                }
                                val wordBgModifier = when {
                                    isActivePlayingAyah || isSelectedForAudio -> ayahHighlightModifier
                                    word.state == WordState.CORRECT && uiState.tajwidColorsEnabled -> Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF2E7D32).copy(alpha = 0.14f))
                                    word.state == WordState.HINT && uiState.tajwidColorsEnabled -> Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFFEF6C00).copy(alpha = 0.14f))
                                    else -> Modifier
                                }
                                val defaultRevealedColor = MaterialTheme.colorScheme.onBackground
                                val displayAnnotated = remember(
                                    word.textWarsh,
                                    word.state,
                                    uiState.tajwidColorsEnabled,
                                    uiState.isDarkTheme,
                                    baseTextColor,
                                    defaultRevealedColor
                                ) {
                                    if (uiState.tajwidColorsEnabled &&
                                        (word.state == WordState.CORRECT || word.state == WordState.HINT)
                                    ) {
                                        WarshTajwidHighlighter.colorize(
                                            text = word.textWarsh,
                                            defaultColor = if (word.state == WordState.CORRECT) defaultRevealedColor else baseTextColor,
                                            isDark = uiState.isDarkTheme,
                                            enabled = true
                                        )
                                    } else {
                                        androidx.compose.ui.text.AnnotatedString(word.textWarsh)
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .then(wordBgModifier)
                                        .padding(horizontal = 3.dp)
                                        .combinedClickable(
                                            enabled = !uiState.isRecording && !uiState.isAnalyzing,
                                            onClick = {
                                                if (uiState.audioSelectMode) {
                                                    viewModel.onAyahSelectedForAudio(ayahId)
                                                } else if (word.state == WordState.ERROR) {
                                                    viewModel.selectErrorWord(word)
                                                }
                                            },
                                            onLongClick = {
                                                viewModel.onAyahSelectedForAudio(ayahId, enterSelectMode = true)
                                            }
                                        )
                                        .then(
                                            if (word.state == WordState.HIDDEN) {
                                                Modifier.drawBehind {
                                                    val y = size.height - 4.dp.toPx()
                                                    drawLine(
                                                        color = if (isActiveCursor) activeCursorColor else underlineColor,
                                                        start = Offset(0f, y),
                                                        end = Offset(size.width, y),
                                                        strokeWidth = if (isActiveCursor) 2.5.dp.toPx() else 1.5.dp.toPx()
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    Text(
                                        text = displayAnnotated,
                                        fontFamily = warshFont,
                                        fontSize = 23.sp,
                                        lineHeight = 40.sp,
                                        color = baseTextColor,
                                        textDecoration = if (word.state == WordState.ERROR) TextDecoration.Underline else TextDecoration.None
                                    )
                                }
                            }

                            // Marqueur d'ayah toujours visible et cliquable pour sélection audio rapide
                            if (endsAyah) {
                                Text(
                                    text = " ﴿${toArabicIndicDigits(ayahNum)}﴾ ",
                                    fontFamily = warshFont,
                                    fontSize = 21.sp,
                                    lineHeight = 40.sp,
                                    color = if (isSelectedForAudio || isActivePlayingAyah) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .then(ayahHighlightModifier)
                                        .combinedClickable(
                                            enabled = !uiState.isRecording && !uiState.isAnalyzing,
                                            onClick = {
                                                viewModel.onAyahSelectedForAudio(ayahId, enterSelectMode = true)
                                            },
                                            onLongClick = {
                                                viewModel.onAyahSelectedForAudio(ayahId, enterSelectMode = true)
                                            }
                                        )
                                        .padding(horizontal = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showRangeSheet) {
        val firstWord = uiState.words.firstOrNull()
        val lastWord = uiState.words.lastOrNull()
        HifdhRangeSheet(
            currentPage = uiState.pageNumber,
            activeRange = uiState.activeRange,
            initialPrecisionPct = uiState.matchingPrecisionPct,
            surahs = uiState.allSurahs,
            currentPageSurahIds = uiState.currentPageSurahIds,
            firstDisplayedSurahId = firstWord?.surahId ?: 1,
            firstDisplayedAyahNumber = firstWord?.ayahNumber ?: 1,
            lastDisplayedSurahId = lastWord?.surahId ?: (firstWord?.surahId ?: 1),
            lastDisplayedAyahNumber = lastWord?.ayahNumber ?: (firstWord?.ayahNumber ?: 1),
            onPreviewRange = viewModel::previewRange,
            onApplyRange = viewModel::applyConfiguredRange,
            onDismiss = viewModel::dismissRangeSheet
        )
    }

    if (uiState.showSummaryDialog) {
        uiState.lastSummary?.let { summary ->
            SessionSummaryDialog(
                summary = summary,
                hasRecording = uiState.hasRecording,
                isPlayingRecording = isPlayingRecording,
                onTogglePlayRecording = viewModel::togglePlayMyRecording,
                onReanalyzeFull = viewModel::reanalyzeFullRecording,
                onSelectErrorWord = { word ->
                    viewModel.dismissSummary()
                    viewModel.selectErrorWord(word)
                },
                onDismiss = viewModel::dismissSummary
            )
        }
    }

    uiState.selectedErrorWord?.let { errWord ->
        ModalBottomSheet(onDismissRequest = viewModel::clearSelectedErrorWord) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.hifdh_error_sheet_title, errWord.textWarsh),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                errWord.errorReason?.takeIf { it.isNotBlank() }?.let { reason ->
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD32F2F),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
                HorizontalDivider()

                if (uiState.hasRecording) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.hifdh_listen_my_error)) },
                        leadingContent = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null) },
                        modifier = Modifier.clickable {
                            viewModel.playUserSegmentForAyah(errWord.ayahId)
                            viewModel.clearSelectedErrorWord()
                        }
                    )
                }

                ListItem(
                    headlineContent = { Text(stringResource(R.string.hifdh_listen_hosary_fix)) },
                    leadingContent = { Icon(Icons.Default.Headset, contentDescription = null) },
                    modifier = Modifier.clickable {
                        viewModel.playHosaryCorrectionForAyah(errWord.ayahId)
                        viewModel.clearSelectedErrorWord()
                    }
                )

                ListItem(
                    headlineContent = { Text(stringResource(R.string.hifdh_dismiss_error)) },
                    leadingContent = {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF1B5E20)
                        )
                    },
                    modifier = Modifier.clickable {
                        viewModel.dismissWordError(errWord.id)
                    }
                )
            }
        }
    }
}

private fun groupHifdhWordsByAyah(words: List<HifdhWordItem>): List<Pair<Int, List<HifdhWordItem>>> {
    if (words.isEmpty()) return emptyList()
    val result = mutableListOf<Pair<Int, MutableList<HifdhWordItem>>>()
    for (word in words) {
        val last = result.lastOrNull()
        if (last != null && last.first == word.ayahId) {
            last.second.add(word)
        } else {
            result.add(word.ayahId to mutableListOf(word))
        }
    }
    return result
}

private fun triggerErrorVibration(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(70L)
    }
}

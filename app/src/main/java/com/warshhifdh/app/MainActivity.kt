package com.warshhifdh.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warshhifdh.app.data.repository.MushafThemeMode
// [LLM API COMMENTED - LOCAL ONLY]
// import com.warshhifdh.app.data.repository.RecognitionEngineMode
import com.warshhifdh.app.ui.components.PrivacyPolicyDialog
import com.warshhifdh.app.ui.components.TajwidLegendDialog
import com.warshhifdh.app.ui.hifdh.HifdhScreen
import com.warshhifdh.app.ui.hifdh.HifdhViewModel
import com.warshhifdh.app.ui.mushaf.MushafScreen
import com.warshhifdh.app.ui.mushaf.MushafViewModel
import com.warshhifdh.app.ui.navigation.IndexBottomSheet
// import com.warshhifdh.app.ui.startup.StartupModeScreen
import com.warshhifdh.app.ui.theme.WarshHifdhTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }
        super.onCreate(savedInstanceState)
        setContent {
            val mushafViewModel: MushafViewModel = hiltViewModel()
            val uiState by mushafViewModel.uiState.collectAsStateWithLifecycle()
            val audioState by mushafViewModel.audioState.collectAsStateWithLifecycle()
            // [LLM API COMMENTED - LOCAL ONLY] Démarrage direct en mode local sans écran API cloud
            // var hasSelectedLaunchMode by rememberSaveable { mutableStateOf(false) }
            var hifdhPage by rememberSaveable { mutableStateOf<Int?>(null) }
            var pendingJumpPage by rememberSaveable { mutableStateOf<Int?>(null) }
            var showIndexSheet by remember { mutableStateOf(false) }
            var showTajwidLegend by remember { mutableStateOf(false) }
            var showPrivacyPolicy by remember { mutableStateOf(false) }
            var hasRequestedNotificationPermission by rememberSaveable { mutableStateOf(false) }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ -> }

            val isDarkTheme = uiState.themeMode == MushafThemeMode.OLED_DARK
            LaunchedEffect(isDarkTheme) {
                val darkScrim = AndroidColor.argb(0x80, 0x1B, 0x1B, 0x1B)
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, darkScrim)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            LaunchedEffect(audioState.isPlaying) {
                if (
                    audioState.isPlaying &&
                    !hasRequestedNotificationPermission &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    hasRequestedNotificationPermission = true
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            WarshHifdhTheme(themeMode = uiState.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    when {
                        !uiState.isReady -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                        /* [LLM API COMMENTED - LOCAL ONLY]
                        !hasSelectedLaunchMode -> {
                            StartupModeScreen(
                                lastMode = uiState.recognitionEngineMode,
                                effectiveGeminiApiKey = uiState.effectiveGeminiApiKey,
                                effectiveOpenRouterApiKey = uiState.effectiveOpenRouterApiKey,
                                initialOpenRouterPaidAudio = uiState.openRouterPaidAudioEnabled,
                                onSelectGemini = { customKey ->
                                    mushafViewModel.selectStartupEngineMode(
                                        mode = RecognitionEngineMode.GEMINI_API,
                                        customGeminiKey = customKey.ifBlank { null }
                                    )
                                    hasSelectedLaunchMode = true
                                },
                                onSelectOpenRouter = { customKey, paidAudio ->
                                    mushafViewModel.selectStartupEngineMode(
                                        mode = RecognitionEngineMode.OPENROUTER_API,
                                        customOpenRouterKey = customKey.ifBlank { null },
                                        openRouterPaidAudio = paidAudio
                                    )
                                    hasSelectedLaunchMode = true
                                },
                                onSelectOffline = {
                                    mushafViewModel.selectStartupEngineMode(
                                        mode = RecognitionEngineMode.OFFLINE_WHISPER
                                    )
                                    hasSelectedLaunchMode = true
                                }
                            )
                        }
                        */
                        else -> {
                            val activeHifdhPage = hifdhPage
                            if (activeHifdhPage == null) {
                                MushafScreen(
                                    viewModel = mushafViewModel,
                                    pendingJumpPage = pendingJumpPage,
                                    onJumpPageConsumed = { pendingJumpPage = null },
                                    onOpenIndex = { showIndexSheet = true },
                                    onOpenTajwidLegend = { showTajwidLegend = true },
                                    onOpenPrivacyPolicy = { showPrivacyPolicy = true },
                                    onOpenHifdh = { page -> hifdhPage = page }
                                )
                            } else {
                                val hifdhViewModel: HifdhViewModel = hiltViewModel()
                                HifdhScreen(
                                    pageNumber = activeHifdhPage,
                                    viewModel = hifdhViewModel,
                                    onBack = { hifdhPage = null },
                                    onOpenIndex = { showIndexSheet = true },
                                    onSelectTheme = mushafViewModel::setThemeMode,
                                    onOpenTajwidLegend = { showTajwidLegend = true },
                                    onOpenPrivacyPolicy = { showPrivacyPolicy = true }
                                )
                            }
                        }
                    }

                    if (showIndexSheet && uiState.isReady) {
                        IndexBottomSheet(
                            surahs = uiState.surahs,
                            hizbThumnList = uiState.hizbThumnList,
                            bookmarks = uiState.bookmarks,
                            onSelectPage = { targetPage ->
                                pendingJumpPage = targetPage
                                hifdhPage = null
                            },
                            onDismiss = { showIndexSheet = false }
                        )
                    }

                    if (showTajwidLegend && uiState.isReady) {
                        TajwidLegendDialog(
                            enabled = uiState.tajwidColorsEnabled,
                            isDark = uiState.themeMode == MushafThemeMode.OLED_DARK,
                            onToggleEnabled = mushafViewModel::setTajwidColorsEnabled,
                            onDismiss = { showTajwidLegend = false }
                        )
                    }

                    if (showPrivacyPolicy) {
                        PrivacyPolicyDialog(
                            onDismiss = { showPrivacyPolicy = false }
                        )
                    }
                }
            }
        }
    }
}

package com.warshhifdh.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warshhifdh.app.data.repository.RecognitionEngineMode
import com.warshhifdh.app.ui.hifdh.HifdhScreen
import com.warshhifdh.app.ui.hifdh.HifdhViewModel
import com.warshhifdh.app.ui.mushaf.MushafScreen
import com.warshhifdh.app.ui.mushaf.MushafViewModel
import com.warshhifdh.app.ui.startup.StartupModeScreen
import com.warshhifdh.app.ui.theme.WarshHifdhTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val mushafViewModel: MushafViewModel = hiltViewModel()
            val uiState by mushafViewModel.uiState.collectAsStateWithLifecycle()
            var hasSelectedLaunchMode by rememberSaveable { mutableStateOf(false) }
            var hifdhPage by rememberSaveable { mutableStateOf<Int?>(null) }

            WarshHifdhTheme(themeMode = uiState.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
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
                        else -> {
                            val activeHifdhPage = hifdhPage
                            if (activeHifdhPage == null) {
                                MushafScreen(
                                    viewModel = mushafViewModel,
                                    onOpenHifdh = { page -> hifdhPage = page }
                                )
                            } else {
                                val hifdhViewModel: HifdhViewModel = hiltViewModel()
                                HifdhScreen(
                                    pageNumber = activeHifdhPage,
                                    viewModel = hifdhViewModel,
                                    onBack = { hifdhPage = null }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

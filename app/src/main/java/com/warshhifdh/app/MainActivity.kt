package com.warshhifdh.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warshhifdh.app.ui.hifdh.HifdhScreen
import com.warshhifdh.app.ui.hifdh.HifdhViewModel
import com.warshhifdh.app.ui.mushaf.MushafScreen
import com.warshhifdh.app.ui.mushaf.MushafViewModel
import com.warshhifdh.app.ui.theme.WarshHifdhTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val mushafViewModel: MushafViewModel = hiltViewModel()
            val uiState by mushafViewModel.uiState.collectAsStateWithLifecycle()
            var hifdhPage by rememberSaveable { mutableStateOf<Int?>(null) }

            WarshHifdhTheme(themeMode = uiState.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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

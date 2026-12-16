package com.warshhifdh.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.warshhifdh.app.R
import com.warshhifdh.app.audio.AudioPlaybackState
import com.warshhifdh.app.audio.WarshReciter
import com.warshhifdh.app.audio.WarshReciters

@Composable
fun AudioPlayerBar(
    audioState: AudioPlaybackState,
    onTogglePlayPause: () -> Unit,
    onStop: (() -> Unit)? = null,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSelectReciter: (WarshReciter) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onCycleRepeat: () -> Unit,
    onSetLoopStart: () -> Unit,
    onSetLoopEnd: () -> Unit,
    onClearLoop: () -> Unit,
    applyNavigationBarPadding: Boolean = false,
    modifier: Modifier = Modifier
) {
    var showReciterMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)

    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyNavigationBarPadding) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    TextButton(onClick = { showReciterMenu = true }) {
                        Text(
                            text = audioState.selectedReciter.nameAr,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(
                        expanded = showReciterMenu,
                        onDismissRequest = { showReciterMenu = false }
                    ) {
                        WarshReciters.all.forEach { reciter ->
                            DropdownMenuItem(
                                text = { Text(reciter.nameAr) },
                                onClick = {
                                    onSelectReciter(reciter)
                                    showReciterMenu = false
                                }
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrev) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = stringResource(R.string.audio_prev)
                        )
                    }
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (audioState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(
                                if (audioState.isPlaying) R.string.audio_pause else R.string.audio_play
                            )
                        )
                    }
                    if (onStop != null) {
                        IconButton(onClick = onStop) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = stringResource(R.string.audio_stop)
                            )
                        }
                    }
                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = stringResource(R.string.audio_next)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    FilterChip(
                        selected = audioState.speed != 1.0f,
                        onClick = { showSpeedMenu = true },
                        label = { Text("${audioState.speed}x") }
                    )
                    DropdownMenu(
                        expanded = showSpeedMenu,
                        onDismissRequest = { showSpeedMenu = false }
                    ) {
                        speeds.forEach { spd ->
                            DropdownMenuItem(
                                text = { Text("${spd}x") },
                                onClick = {
                                    onSelectSpeed(spd)
                                    showSpeedMenu = false
                                }
                            )
                        }
                    }
                }

                FilterChip(
                    selected = audioState.repeatPerAyah > 1,
                    onClick = onCycleRepeat,
                    leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null) },
                    label = { Text("${audioState.repeatPerAyah}x") }
                )

                val hasLoop = audioState.loopStartAyahId != null && audioState.loopEndAyahId != null
                FilterChip(
                    selected = hasLoop || audioState.loopStartAyahId != null,
                    onClick = {
                        when {
                            hasLoop -> onClearLoop()
                            audioState.loopStartAyahId == null -> onSetLoopStart()
                            else -> onSetLoopEnd()
                        }
                    },
                    label = {
                        Text(
                            text = when {
                                hasLoop -> stringResource(R.string.audio_loop_clear)
                                audioState.loopStartAyahId != null -> stringResource(R.string.audio_loop_set_b)
                                else -> stringResource(R.string.audio_loop_set_a)
                            }
                        )
                    }
                )
            }
        }
    }
}

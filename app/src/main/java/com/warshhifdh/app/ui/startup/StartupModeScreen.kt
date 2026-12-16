package com.warshhifdh.app.ui.startup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.warshhifdh.app.R
import com.warshhifdh.app.data.repository.RecognitionEngineMode
import com.warshhifdh.app.ui.components.IslamicHilalIcon

@Composable
fun StartupModeScreen(
    lastMode: RecognitionEngineMode,
    effectiveGeminiApiKey: String,
    effectiveOpenRouterApiKey: String,
    initialOpenRouterPaidAudio: Boolean,
    onSelectGemini: (customKeyOrBlank: String) -> Unit,
    onSelectOpenRouter: (customKeyOrBlank: String, paidAudio: Boolean) -> Unit,
    onSelectOffline: () -> Unit
) {
    var showGeminiKeyEditor by remember { mutableStateOf(false) }
    var editedGeminiKey by remember(effectiveGeminiApiKey) { mutableStateOf(effectiveGeminiApiKey) }
    val hasValidGeminiKey = editedGeminiKey.trim().isNotEmpty() || effectiveGeminiApiKey.trim().isNotEmpty()

    var showOrKeyEditor by remember { mutableStateOf(false) }
    var editedOrKey by remember(effectiveOpenRouterApiKey) { mutableStateOf(effectiveOpenRouterApiKey) }
    var paidOrAudio by remember(initialOpenRouterPaidAudio) { mutableStateOf(initialOpenRouterPaidAudio) }
    val hasValidOrKey = editedOrKey.trim().isNotEmpty() || effectiveOpenRouterApiKey.trim().isNotEmpty()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IslamicHilalIcon(
                color = MaterialTheme.colorScheme.primary,
                mirrored = false,
                modifier = Modifier.size(44.dp)
            )

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = stringResource(R.string.startup_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.startup_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // [LLM API COMMENTED - LOCAL ONLY] Cartes Gemini API & OpenRouter désactivées
            /*
            // Carte 1 : Mode Gemini API
            val geminiPrev = lastMode == RecognitionEngineMode.GEMINI_API
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ),
                border = BorderStroke(
                    width = if (geminiPrev) 2.dp else 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (geminiPrev) 0.9f else 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.startup_gemini_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (geminiPrev) {
                            AssistChip(onClick = {}, label = { Text(stringResource(R.string.startup_last_used)) })
                        }
                    }

                    Text(text = stringResource(R.string.startup_gemini_desc), style = MaterialTheme.typography.bodySmall)

                    Text(
                        text = if (hasValidGeminiKey) {
                            stringResource(R.string.startup_gemini_key_ready, "501031097823")
                        } else {
                            stringResource(R.string.startup_gemini_key_missing)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasValidGeminiKey) Color(0xFF1B5E20) else Color(0xFFC62828),
                        fontWeight = FontWeight.SemiBold
                    )

                    TextButton(onClick = { showGeminiKeyEditor = !showGeminiKeyEditor }) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.startup_gemini_edit_key))
                    }

                    if (showGeminiKeyEditor || !hasValidGeminiKey) {
                        OutlinedTextField(
                            value = editedGeminiKey,
                            onValueChange = { editedGeminiKey = it },
                            label = { Text(stringResource(R.string.startup_gemini_key_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        enabled = hasValidGeminiKey,
                        onClick = {
                            val keyToSave = if (editedGeminiKey.trim() != effectiveGeminiApiKey.trim()) {
                                editedGeminiKey.trim()
                            } else {
                                ""
                            }
                            onSelectGemini(keyToSave)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.startup_enter_gemini))
                    }
                }
            }

            // Carte 2 : Mode OpenRouter (3e moteur)
            val openRouterPrev = lastMode == RecognitionEngineMode.OPENROUTER_API
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                ),
                border = BorderStroke(
                    width = if (openRouterPrev) 2.dp else 1.dp,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = if (openRouterPrev) 0.9f else 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.startup_openrouter_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (openRouterPrev) {
                            AssistChip(onClick = {}, label = { Text(stringResource(R.string.startup_last_used)) })
                        }
                    }

                    Text(text = stringResource(R.string.startup_openrouter_desc), style = MaterialTheme.typography.bodySmall)

                    Text(
                        text = if (hasValidOrKey) {
                            stringResource(R.string.startup_openrouter_key_ready)
                        } else {
                            stringResource(R.string.startup_openrouter_key_missing)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasValidOrKey) Color(0xFF1B5E20) else Color(0xFFC62828),
                        fontWeight = FontWeight.SemiBold
                    )

                    TextButton(onClick = { showOrKeyEditor = !showOrKeyEditor }) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.startup_openrouter_edit_key))
                    }

                    if (showOrKeyEditor || !hasValidOrKey) {
                        OutlinedTextField(
                            value = editedOrKey,
                            onValueChange = { editedOrKey = it },
                            label = { Text(stringResource(R.string.startup_openrouter_key_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.startup_openrouter_paid_audio_toggle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = paidOrAudio,
                            onCheckedChange = { paidOrAudio = it }
                        )
                    }

                    FilledTonalButton(
                        enabled = hasValidOrKey,
                        onClick = {
                            val keyToSave = if (editedOrKey.trim() != effectiveOpenRouterApiKey.trim()) {
                                editedOrKey.trim()
                            } else {
                                ""
                            }
                            onSelectOpenRouter(keyToSave, paidOrAudio)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.startup_enter_openrouter))
                    }
                }
            }

            // Carte 3 : Mode Offline Whisper
            */
            val offlinePrev = lastMode == RecognitionEngineMode.OFFLINE_WHISPER
            OutlinedCard(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = if (offlinePrev) 2.dp else 1.dp,
                    color = if (offlinePrev) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.startup_offline_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (offlinePrev) {
                            AssistChip(onClick = {}, label = { Text(stringResource(R.string.startup_last_used)) })
                        }
                    }

                    Text(text = stringResource(R.string.startup_offline_desc), style = MaterialTheme.typography.bodySmall)

                    FilledTonalButton(
                        onClick = onSelectOffline,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.startup_enter_offline))
                    }
                }
            }
        }
    }
}

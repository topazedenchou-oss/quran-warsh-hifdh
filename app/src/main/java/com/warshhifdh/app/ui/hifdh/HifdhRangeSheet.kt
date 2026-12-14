package com.warshhifdh.app.ui.hifdh

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.warshhifdh.app.R
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.data.repository.HifdhRangeContent
import com.warshhifdh.app.domain.model.HifdhRangeSpec

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HifdhRangeSheet(
    currentPage: Int,
    activeRange: HifdhRangeSpec,
    surahs: List<SurahEntity>,
    firstDisplayedSurahId: Int,
    firstDisplayedAyahNumber: Int,
    onPreviewRange: suspend (HifdhRangeSpec) -> HifdhRangeContent,
    onApplyRange: (HifdhRangeSpec) -> Unit,
    onDismiss: () -> Unit
) {
    val surahsById = remember(surahs) { surahs.associateBy { it.id } }

    var usePageMode by remember {
        mutableStateOf(activeRange is HifdhRangeSpec.PageRange && activeRange.maxWords == null && activeRange.startPage == activeRange.endPage)
    }

    val initialAyahSpec = activeRange as? HifdhRangeSpec.AyahRange
    var startSurahId by remember {
        mutableIntStateOf(initialAyahSpec?.startSurahId ?: firstDisplayedSurahId.coerceIn(1, 114))
    }
    var startAyah by remember {
        mutableIntStateOf(initialAyahSpec?.startAyahNumber ?: firstDisplayedAyahNumber.coerceAtLeast(1))
    }
    var endSurahId by remember {
        mutableIntStateOf(initialAyahSpec?.endSurahId ?: firstDisplayedSurahId.coerceIn(1, 114))
    }
    var endAyah by remember {
        val maxAyah = surahsById[endSurahId]?.ayahCountWarsh ?: 7
        mutableIntStateOf(
            initialAyahSpec?.endAyahNumber
                ?: (firstDisplayedAyahNumber + 9).coerceAtMost(maxAyah)
        )
    }

    val initialPageSpec = activeRange as? HifdhRangeSpec.PageRange
    var startPage by remember { mutableIntStateOf(initialPageSpec?.startPage ?: currentPage) }
    var endPage by remember { mutableIntStateOf(initialPageSpec?.endPage ?: currentPage) }

    val initialMaxWords = when (activeRange) {
        is HifdhRangeSpec.AyahRange -> activeRange.maxWords
        is HifdhRangeSpec.PageRange -> activeRange.maxWords
    }
    var limitByWords by remember { mutableStateOf(initialMaxWords != null) }
    var maxWordsText by remember { mutableStateOf((initialMaxWords ?: 50).toString()) }

    var pickingSurahForStart by remember { mutableStateOf<Boolean?>(null) }

    val startSurahMaxAyah = surahsById[startSurahId]?.ayahCountWarsh ?: 286
    val endSurahMaxAyah = surahsById[endSurahId]?.ayahCountWarsh ?: 286

    val parsedMaxWords = if (limitByWords) maxWordsText.toIntOrNull()?.takeIf { it > 0 } else null
    val candidateSpec = remember(
        usePageMode, startPage, endPage,
        startSurahId, startAyah, endSurahId, endAyah, parsedMaxWords
    ) {
        if (usePageMode) {
            HifdhRangeSpec.PageRange(
                startPage = startPage.coerceIn(1, 604),
                endPage = endPage.coerceIn(1, 604),
                maxWords = parsedMaxWords
            )
        } else {
            HifdhRangeSpec.AyahRange(
                startSurahId = startSurahId.coerceIn(1, 114),
                startAyahNumber = startAyah.coerceIn(1, startSurahMaxAyah),
                endSurahId = endSurahId.coerceIn(1, 114),
                endAyahNumber = endAyah.coerceIn(1, endSurahMaxAyah),
                maxWords = parsedMaxWords
            )
        }
    }

    var previewContent by remember { mutableStateOf<HifdhRangeContent?>(null) }
    LaunchedEffect(candidateSpec) {
        previewContent = onPreviewRange(candidateSpec)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.hifdh_range_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !usePageMode,
                    onClick = { usePageMode = false },
                    label = { Text(stringResource(R.string.hifdh_range_by_ayah)) }
                )
                FilterChip(
                    selected = usePageMode,
                    onClick = { usePageMode = true },
                    label = { Text(stringResource(R.string.hifdh_range_by_page)) }
                )
            }

            if (!usePageMode) {
                Text(
                    text = stringResource(R.string.hifdh_range_presets),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 10, 20).forEach { count ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                endSurahId = startSurahId
                                val maxA = surahsById[startSurahId]?.ayahCountWarsh ?: 286
                                endAyah = (startAyah + count - 1).coerceAtMost(maxA)
                                limitByWords = false
                            },
                            label = { Text(stringResource(R.string.hifdh_range_preset_ayahs, count)) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = {
                            onApplyRange(HifdhRangeSpec.PageRange(currentPage, currentPage))
                        },
                        label = { Text(stringResource(R.string.hifdh_range_current_page)) }
                    )
                }

                // Départ
                SurahAyahSelectorRow(
                    title = stringResource(R.string.hifdh_range_start_surah),
                    ayahLabel = stringResource(R.string.hifdh_range_start_ayah),
                    surah = surahsById[startSurahId],
                    ayahNumber = startAyah,
                    maxAyah = startSurahMaxAyah,
                    onPickSurah = { pickingSurahForStart = true },
                    onAyahChange = { newVal ->
                        startAyah = newVal.coerceIn(1, startSurahMaxAyah)
                        if (endSurahId == startSurahId && endAyah < startAyah) {
                            endAyah = startAyah
                        }
                    }
                )

                // Arrivée
                SurahAyahSelectorRow(
                    title = stringResource(R.string.hifdh_range_end_surah),
                    ayahLabel = stringResource(R.string.hifdh_range_end_ayah),
                    surah = surahsById[endSurahId],
                    ayahNumber = endAyah,
                    maxAyah = endSurahMaxAyah,
                    onPickSurah = { pickingSurahForStart = false },
                    onAyahChange = { newVal ->
                        endAyah = newVal.coerceIn(1, endSurahMaxAyah)
                    }
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NumberStepperField(
                        label = stringResource(R.string.hifdh_range_start_page),
                        value = startPage,
                        min = 1,
                        max = 604,
                        onValueChange = { p ->
                            startPage = p
                            if (endPage < startPage) endPage = startPage
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberStepperField(
                        label = stringResource(R.string.hifdh_range_end_page),
                        value = endPage,
                        min = 1,
                        max = 604,
                        onValueChange = { p -> endPage = p },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.hifdh_range_limit_words),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Switch(
                    checked = limitByWords,
                    onCheckedChange = { limitByWords = it }
                )
            }

            if (limitByWords) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(25, 50, 100, 150).forEach { wordCount ->
                        FilterChip(
                            selected = parsedMaxWords == wordCount,
                            onClick = { maxWordsText = wordCount.toString() },
                            label = { Text(stringResource(R.string.hifdh_range_preset_words, wordCount)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = maxWordsText,
                    onValueChange = { txt -> maxWordsText = txt.filter { it.isDigit() }.take(4) },
                    label = { Text(stringResource(R.string.hifdh_range_word_limit_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            previewContent?.let { stats ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (stats.wordCount > 0) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val summaryText = if (stats.wordCount <= 0) {
                        stringResource(R.string.hifdh_range_empty_error)
                    } else if (stats.startPage == stats.endPage) {
                        stringResource(
                            R.string.hifdh_range_single_page_stats,
                            stats.ayahCount,
                            stats.wordCount,
                            stats.startPage
                        )
                    } else {
                        stringResource(
                            R.string.hifdh_range_summary_stats,
                            stats.ayahCount,
                            stats.wordCount,
                            stats.startPage,
                            stats.endPage
                        )
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                enabled = (previewContent?.wordCount ?: 0) > 0,
                onClick = { onApplyRange(candidateSpec) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.hifdh_range_apply))
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    pickingSurahForStart?.let { isStart ->
        SurahPickerDialog(
            surahs = surahs,
            onSelect = { selected ->
                if (isStart) {
                    startSurahId = selected.id
                    startAyah = 1
                    if (endSurahId < selected.id) {
                        endSurahId = selected.id
                        endAyah = minOf(10, selected.ayahCountWarsh)
                    } else if (endSurahId == selected.id && endAyah < startAyah) {
                        endAyah = minOf(10, selected.ayahCountWarsh)
                    }
                } else {
                    endSurahId = selected.id
                    endAyah = selected.ayahCountWarsh.coerceAtMost(
                        if (selected.id == startSurahId) maxOf(startAyah, endAyah) else selected.ayahCountWarsh
                    )
                }
                pickingSurahForStart = null
            },
            onDismiss = { pickingSurahForStart = null }
        )
    }
}

@Composable
private fun SurahAyahSelectorRow(
    title: String,
    ayahLabel: String,
    surah: SurahEntity?,
    ayahNumber: Int,
    maxAyah: Int,
    onPickSurah: () -> Unit,
    onAyahChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onPickSurah,
                modifier = Modifier.weight(1.3f)
            ) {
                Text(
                    text = if (surah != null) "${surah.id}. ${surah.nameAr}" else "...",
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            NumberStepperField(
                label = ayahLabel,
                value = ayahNumber,
                min = 1,
                max = maxAyah,
                onValueChange = onAyahChange,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NumberStepperField(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = { if (value > min) onValueChange(value - 1) }
        ) {
            Icon(Icons.Default.Remove, contentDescription = null)
        }
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(3)
                text = digits
                digits.toIntOrNull()?.let { parsed ->
                    if (parsed in min..max) onValueChange(parsed)
                }
            },
            label = { Text(label, maxLines = 1) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { if (value < max) onValueChange(value + 1) }
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
        }
    }
}

@Composable
private fun SurahPickerDialog(
    surahs: List<SurahEntity>,
    onSelect: (SurahEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(surahs, query) {
        if (query.isBlank()) surahs
        else surahs.filter {
            it.nameAr.contains(query, ignoreCase = true) ||
                it.nameFr.contains(query, ignoreCase = true) ||
                it.id.toString() == query.trim()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tab_surahs), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.tab_surahs)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    items(filtered, key = { it.id }) { surah ->
                        ListItem(
                            headlineContent = { Text("${surah.id}. سورة ${surah.nameAr}") },
                            supportingContent = {
                                Text("${stringResource(R.string.ayah_count_label, surah.ayahCountWarsh)} • ${stringResource(R.string.page_label, surah.startPage)}")
                            },
                            modifier = Modifier.clickable { onSelect(surah) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.hifdh_close))
            }
        }
    )
}

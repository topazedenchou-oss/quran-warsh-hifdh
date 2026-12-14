package com.warshhifdh.app.ui.hifdh

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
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
    initialPrecisionPct: Int,
    surahs: List<SurahEntity>,
    currentPageSurahIds: Set<Int>,
    firstDisplayedSurahId: Int,
    firstDisplayedAyahNumber: Int,
    lastDisplayedSurahId: Int,
    lastDisplayedAyahNumber: Int,
    onPreviewRange: suspend (HifdhRangeSpec) -> HifdhRangeContent,
    onApplyRange: (HifdhRangeSpec, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val surahsById = remember(surahs) { surahs.associateBy { it.id } }

    var usePageMode by remember {
        mutableStateOf(false)
    }

    val initialAyahSpec = activeRange as? HifdhRangeSpec.AyahRange
    var startSurahId by remember {
        mutableIntStateOf((initialAyahSpec?.startSurahId ?: firstDisplayedSurahId).coerceIn(1, 114))
    }
    var startAyah by remember {
        mutableIntStateOf((initialAyahSpec?.startAyahNumber ?: firstDisplayedAyahNumber).coerceAtLeast(1))
    }
    var endSurahId by remember {
        mutableIntStateOf((initialAyahSpec?.endSurahId ?: lastDisplayedSurahId).coerceIn(1, 114))
    }
    var endAyah by remember {
        val maxAyah = surahsById[endSurahId]?.ayahCountWarsh ?: 286
        mutableIntStateOf((initialAyahSpec?.endAyahNumber ?: lastDisplayedAyahNumber).coerceIn(1, maxAyah))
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
    var selectedPrecisionPct by remember { mutableIntStateOf(initialPrecisionPct) }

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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.hifdh_range_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Choix du mode de plage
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
                            onApplyRange(
                                HifdhRangeSpec.PageRange(currentPage, currentPage, parsedMaxWords),
                                selectedPrecisionPct
                            )
                        },
                        label = { Text(stringResource(R.string.hifdh_range_current_page)) }
                    )
                }

                // Départ — pleine largeur lisible
                SurahAyahSelectorBlock(
                    surahLabel = stringResource(R.string.hifdh_range_start_surah),
                    ayahLabel = stringResource(R.string.hifdh_range_start_ayah),
                    surah = surahsById[startSurahId],
                    isOnCurrentPage = startSurahId in currentPageSurahIds,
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

                // Arrivée — pleine largeur lisible
                SurahAyahSelectorBlock(
                    surahLabel = stringResource(R.string.hifdh_range_end_surah),
                    ayahLabel = stringResource(R.string.hifdh_range_end_ayah),
                    surah = surahsById[endSurahId],
                    isOnCurrentPage = endSurahId in currentPageSurahIds,
                    ayahNumber = endAyah,
                    maxAyah = endSurahMaxAyah,
                    onPickSurah = { pickingSurahForStart = false },
                    onAyahChange = { newVal ->
                        endAyah = newVal.coerceIn(1, endSurahMaxAyah)
                    }
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberStepperField(
                        label = stringResource(R.string.hifdh_range_start_page),
                        value = startPage,
                        min = 1,
                        max = 604,
                        onValueChange = { p ->
                            startPage = p
                            if (endPage < startPage) endPage = startPage
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    NumberStepperField(
                        label = stringResource(R.string.hifdh_range_end_page),
                        value = endPage,
                        min = 1,
                        max = 604,
                        onValueChange = { p -> endPage = p },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            HorizontalDivider()

            // Limite par nombre de mots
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

            HorizontalDivider()

            // Précision du modèle (60 % par défaut + 70 / 80 / 90 %)
            Text(
                text = stringResource(R.string.hifdh_precision_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(60, 70, 80, 90).forEach { pct ->
                    FilterChip(
                        selected = selectedPrecisionPct == pct,
                        onClick = { selectedPrecisionPct = pct },
                        label = {
                            Text(
                                if (pct == 60) stringResource(R.string.hifdh_precision_default, pct)
                                else stringResource(R.string.hifdh_precision_chip, pct)
                            )
                        }
                    )
                }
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
                onClick = { onApplyRange(candidateSpec, selectedPrecisionPct) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.hifdh_range_apply))
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    pickingSurahForStart?.let { isStart ->
        val currentSelectedId = if (isStart) startSurahId else endSurahId
        SurahSelect2Dialog(
            surahs = surahs,
            selectedSurahId = currentSelectedId,
            currentPageSurahIds = currentPageSurahIds,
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
private fun SurahAyahSelectorBlock(
    surahLabel: String,
    ayahLabel: String,
    surah: SurahEntity?,
    isOnCurrentPage: Boolean,
    ayahNumber: Int,
    maxAyah: Int,
    onPickSurah: () -> Unit,
    onAyahChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = surahLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedCard(
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPickSurah)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (surah != null) "${surah.id}. سورة ${surah.nameAr}" else "...",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (surah != null) {
                            val badge = if (isOnCurrentPage) {
                                " • ${stringResource(R.string.hifdh_current_page_badge)}"
                            } else {
                                ""
                            }
                            Text(
                                text = "${stringResource(R.string.ayah_count_label, surah.ayahCountWarsh)} • ${stringResource(R.string.page_label, surah.startPage)}$badge",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }

        NumberStepperField(
            label = "$ayahLabel (1–$maxAyah)",
            value = ayahNumber,
            min = 1,
            max = maxAyah,
            onValueChange = onAyahChange,
            modifier = Modifier.fillMaxWidth()
        )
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
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedCard(shape = RoundedCornerShape(8.dp)) {
            IconButton(
                onClick = { if (value > min) onValueChange(value - 1) }
            ) {
                Icon(Icons.Default.Remove, contentDescription = null)
            }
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
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedCard(shape = RoundedCornerShape(8.dp)) {
            IconButton(
                onClick = { if (value < max) onValueChange(value + 1) }
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
            }
        }
    }
}

@Composable
private fun SurahSelect2Dialog(
    surahs: List<SurahEntity>,
    selectedSurahId: Int,
    currentPageSurahIds: Set<Int>,
    onSelect: (SurahEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    // Trier pour mettre en avant ou pré-scroller vers la sourate existante de la page
    val orderedSurahs = remember(surahs, currentPageSurahIds) {
        val currentOnes = surahs.filter { it.id in currentPageSurahIds }
        val others = surahs.filter { it.id !in currentPageSurahIds }
        currentOnes + others
    }
    val filtered = remember(orderedSurahs, query) {
        if (query.isBlank()) orderedSurahs
        else surahs.filter {
            it.nameAr.contains(query, ignoreCase = true) ||
                it.nameFr.contains(query, ignoreCase = true) ||
                it.id.toString() == query.trim()
        }
    }
    val initialIndex = remember(filtered, selectedSurahId) {
        filtered.indexOfFirst { it.id == selectedSurahId }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tab_surahs), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.hifdh_surah_search_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(filtered, key = { it.id }) { surah ->
                        val isSelected = surah.id == selectedSurahId
                        val isOnPage = surah.id in currentPageSurahIds
                        ListItem(
                            colors = ListItemDefaults.colors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            headlineContent = {
                                Text(
                                    text = "${surah.id}. سورة ${surah.nameAr}",
                                    fontWeight = if (isSelected || isOnPage) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            supportingContent = {
                                val pageTag = if (isOnPage) " • ${stringResource(R.string.hifdh_current_page_badge)}" else ""
                                Text("${stringResource(R.string.ayah_count_label, surah.ayahCountWarsh)} • ${stringResource(R.string.page_label, surah.startPage)}$pageTag")
                            },
                            trailingContent = if (isSelected) {
                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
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

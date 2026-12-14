package com.warshhifdh.app.ui.mushaf

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warshhifdh.app.R
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.local.entity.WordEntity
import com.warshhifdh.app.data.repository.MushafThemeMode
import com.warshhifdh.app.data.repository.PageContent
import com.warshhifdh.app.ui.components.AudioPlayerBar
import com.warshhifdh.app.ui.components.AyahActionBottomSheet
import com.warshhifdh.app.ui.components.SurahHeaderBanner
import com.warshhifdh.app.ui.components.TajwidLegendDialog
import com.warshhifdh.app.ui.components.toArabicIndicDigits
import com.warshhifdh.app.ui.navigation.IndexBottomSheet
import com.warshhifdh.app.ui.theme.WarshTajwidHighlighter
import com.warshhifdh.app.ui.theme.rememberWarshFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafScreen(
    viewModel: MushafViewModel,
    onOpenHifdh: (Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pageCache by viewModel.pageCache.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val warshFont = rememberWarshFontFamily()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showIndexSheet by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showTajwidLegend by remember { mutableStateOf(false) }
    var selectedAyahForMenu by remember { mutableStateOf<AyahEntity?>(null) }

    if (!uiState.isReady) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = (uiState.initialPage - 1).coerceIn(0, 603),
        pageCount = { 604 }
    )

    LaunchedEffect(pagerState.settledPage) {
        val page = pagerState.settledPage + 1
        viewModel.onPageChanged(page)
        if (page > 1) viewModel.loadPage(page - 1)
        if (page < 604) viewModel.loadPage(page + 1)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    IconButton(onClick = { showIndexSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = stringResource(R.string.index_title)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.page_label, uiState.currentPage),
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = { onOpenHifdh(uiState.currentPage) }) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = stringResource(R.string.action_test_hifdh)
                        )
                    }
                    IconButton(onClick = { viewModel.playFromPage(uiState.currentPage) }) {
                        Icon(
                            imageVector = Icons.Default.PlayCircleOutline,
                            contentDescription = stringResource(R.string.action_listen)
                        )
                    }
                    Box {
                        IconButton(onClick = { showThemeMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = stringResource(R.string.theme_title)
                            )
                        }
                        DropdownMenu(
                            expanded = showThemeMenu,
                            onDismissRequest = { showThemeMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.theme_light)) },
                                onClick = {
                                    viewModel.setThemeMode(MushafThemeMode.LIGHT)
                                    showThemeMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.theme_sepia)) },
                                onClick = {
                                    viewModel.setThemeMode(MushafThemeMode.SEPIA)
                                    showThemeMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.theme_oled)) },
                                onClick = {
                                    viewModel.setThemeMode(MushafThemeMode.OLED_DARK)
                                    showThemeMenu = false
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tajwid_legend_title)) },
                                onClick = {
                                    showThemeMenu = false
                                    showTajwidLegend = true
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (audioState.hasMedia) {
                AudioPlayerBar(
                    audioState = audioState,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onStop = viewModel::stopPlayback,
                    onNext = viewModel::nextAyah,
                    onPrev = viewModel::previousAyah,
                    onSelectReciter = viewModel::setReciter,
                    onSelectSpeed = viewModel::setSpeed,
                    onCycleRepeat = viewModel::cycleRepeatPerAyah,
                    onSetLoopStart = viewModel::setLoopStart,
                    onSetLoopEnd = viewModel::setLoopEnd,
                    onClearLoop = viewModel::clearLoop
                )
            }
        }
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { pageIndex ->
            val pageNumber = pageIndex + 1
            LaunchedEffect(pageNumber) {
                viewModel.loadPage(pageNumber)
            }
            val content = pageCache[pageNumber]
            MushafPageView(
                pageNumber = pageNumber,
                content = content,
                warshFont = warshFont,
                tajwidColorsEnabled = uiState.tajwidColorsEnabled,
                isDarkTheme = uiState.themeMode == MushafThemeMode.OLED_DARK,
                bookmarkedAyahIds = uiState.bookmarkedAyahIds,
                activeAyahId = audioState.activeAyahId,
                onLongPressAyah = { ayah -> selectedAyahForMenu = ayah },
                onQuickJumpPage = { target ->
                    scope.launch { pagerState.animateScrollToPage((target - 1).coerceIn(0, 603)) }
                }
            )
        }
    }

    if (showIndexSheet) {
        IndexBottomSheet(
            surahs = uiState.surahs,
            hizbThumnList = uiState.hizbThumnList,
            bookmarks = uiState.bookmarks,
            onSelectPage = { targetPage ->
                scope.launch {
                    pagerState.scrollToPage((targetPage - 1).coerceIn(0, 603))
                }
            },
            onDismiss = { showIndexSheet = false }
        )
    }

    selectedAyahForMenu?.let { ayah ->
        val surahName = uiState.surahs.find { it.id == ayah.surahId }?.nameAr ?: ""
        AyahActionBottomSheet(
            ayah = ayah,
            surahNameAr = surahName,
            isBookmarked = uiState.bookmarkedAyahIds.contains(ayah.id),
            onListen = {
                viewModel.playFromPage(uiState.currentPage, ayah.id)
            },
            onToggleBookmark = { viewModel.toggleBookmark(ayah.id) },
            onTestHifdh = {
                onOpenHifdh(uiState.currentPage)
            },
            onDismiss = { selectedAyahForMenu = null }
        )
    }

    if (showTajwidLegend) {
        TajwidLegendDialog(
            enabled = uiState.tajwidColorsEnabled,
            isDark = uiState.themeMode == MushafThemeMode.OLED_DARK,
            onToggleEnabled = viewModel::setTajwidColorsEnabled,
            onDismiss = { showTajwidLegend = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MushafPageView(
    pageNumber: Int,
    content: PageContent?,
    warshFont: FontFamily,
    tajwidColorsEnabled: Boolean,
    isDarkTheme: Boolean,
    bookmarkedAyahIds: Set<Int>,
    activeAyahId: Int?,
    onLongPressAyah: (AyahEntity) -> Unit,
    onQuickJumpPage: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (content == null || content.lines.isEmpty()) {
            Spacer(modifier = Modifier.height(48.dp))
            Text(
                text = stringResource(R.string.page_label, pageNumber),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.empty_page_notice),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 604).forEach { sample ->
                    FilterChip(
                        selected = false,
                        onClick = { onQuickJumpPage(sample) },
                        label = { Text(stringResource(R.string.page_label, sample)) }
                    )
                }
            }
            return@Column
        }

        val firstAyah = content.ayahs.firstOrNull()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = content.surahNames.joinToString(" • ") { "سورة $it" },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            if (firstAyah != null) {
                Text(
                    text = stringResource(R.string.hizb_thumn_label, firstAyah.hizb, firstAyah.thumn),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))

        val ayahsById = content.ayahs.associateBy { it.id }
        val lastWordIdByAyah = content.lines.values
            .flatten()
            .groupBy { it.ayahId }
            .mapValues { (_, list) -> list.maxByOrNull { it.wordIndex }?.id }

        content.lines.toSortedMap().forEach { (_, lineWords) ->
            val firstWord = lineWords.firstOrNull()
            val firstLineAyah = firstWord?.let { ayahsById[it.ayahId] }
            if (firstWord != null && firstLineAyah != null &&
                firstLineAyah.ayahNumber == 1 && firstWord.wordIndex == 1
            ) {
                val surah = content.surahsById[firstLineAyah.surahId]
                SurahHeaderBanner(
                    surahNameAr = surah?.nameAr ?: "",
                    ayahCount = surah?.ayahCountWarsh,
                    showBasmala = firstLineAyah.surahId != 9,
                    warshFont = warshFont
                )
            }
            val segments = groupWordsByAyah(lineWords)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.Center
            ) {
                segments.forEach { (ayahId, segmentWords) ->
                    val ayah = ayahsById[ayahId]
                    val isBookmarked = bookmarkedAyahIds.contains(ayahId)
                    val isActiveAudio = activeAyahId == ayahId
                    val endsAyah = segmentWords.any { it.id == lastWordIdByAyah[ayahId] }
                    val wordsText = segmentWords.joinToString(" ") { it.textWarsh }
                    val ayahSuffix = if (endsAyah && ayah != null) {
                        " ﴿${toArabicIndicDigits(ayah.ayahNumber)}﴾ "
                    } else {
                        " "
                    }
                    val defaultTextColor = MaterialTheme.colorScheme.onBackground
                    val styledWords = remember(wordsText, tajwidColorsEnabled, isDarkTheme, defaultTextColor) {
                        WarshTajwidHighlighter.colorize(
                            text = wordsText,
                            defaultColor = defaultTextColor,
                            isDark = isDarkTheme,
                            enabled = tajwidColorsEnabled
                        )
                    }
                    val fullSegmentAnnotated = androidx.compose.ui.text.buildAnnotatedString {
                        append(styledWords)
                        append(ayahSuffix)
                    }

                    Text(
                        text = fullSegmentAnnotated,
                        fontFamily = warshFont,
                        fontSize = 23.sp,
                        lineHeight = 40.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .then(
                                when {
                                    isActiveAudio -> Modifier.background(
                                        Color(0xFF2E7D32).copy(alpha = 0.28f)
                                    )
                                    isBookmarked -> Modifier.background(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    )
                                    else -> Modifier
                                }
                            )
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    if (ayah != null) onLongPressAyah(ayah)
                                }
                            )
                            .padding(horizontal = 2.dp)
                    )
                }
            }
        }
    }
}

private fun groupWordsByAyah(words: List<WordEntity>): List<Pair<Int, List<WordEntity>>> {
    if (words.isEmpty()) return emptyList()
    val result = mutableListOf<Pair<Int, MutableList<WordEntity>>>()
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

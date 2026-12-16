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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.warshhifdh.app.ui.components.AppSectionTab
import com.warshhifdh.app.ui.components.UnifiedTopBar
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.SpanStyle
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
    pendingJumpPage: Int? = null,
    onJumpPageConsumed: () -> Unit = {},
    onOpenIndex: () -> Unit,
    onOpenTajwidLegend: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenHifdh: (Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pageCache by viewModel.pageCache.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val warshFont = rememberWarshFontFamily()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showWelcomeGuide by rememberSaveable { mutableStateOf(true) }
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

    LaunchedEffect(pendingJumpPage) {
        if (pendingJumpPage != null) {
            pagerState.scrollToPage((pendingJumpPage - 1).coerceIn(0, 603))
            onJumpPageConsumed()
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val page = pagerState.settledPage + 1
        viewModel.onPageChanged(page)
        if (page > 1) viewModel.loadPage(page - 1)
        if (page < 604) viewModel.loadPage(page + 1)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                UnifiedTopBar(
                    activeTab = AppSectionTab.MUSHAF,
                    onSelectTab = { tab ->
                        if (tab == AppSectionTab.HIFDH) {
                            onOpenHifdh(uiState.currentPage)
                        }
                    },
                    onOpenIndex = onOpenIndex,
                    onSelectTheme = viewModel::setThemeMode,
                    onOpenTajwidLegend = onOpenTajwidLegend,
                    onOpenPrivacyPolicy = onOpenPrivacyPolicy
                )
                // Barre claire "قراءة أو استماع" accessible à tous les âges
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.page_label, uiState.currentPage) + " / ٦٠٤",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FilledTonalButton(
                            onClick = { viewModel.playFromPage(uiState.currentPage) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.mushaf_listen_page),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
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
                    onClearLoop = viewModel::clearLoop,
                    applyNavigationBarPadding = true
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showWelcomeGuide) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.welcome_guide_step1),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(R.string.welcome_guide_step2),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        TextButton(onClick = { showWelcomeGuide = false }) {
                            Text(
                                text = stringResource(R.string.welcome_guide_ok),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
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
                    val fullSegmentAnnotated = remember(styledWords, ayahSuffix, defaultTextColor) {
                        androidx.compose.ui.text.buildAnnotatedString {
                            append(styledWords)
                            pushStyle(SpanStyle(color = defaultTextColor))
                            append(ayahSuffix)
                            pop()
                        }
                    }

                    Text(
                        text = fullSegmentAnnotated,
                        fontFamily = warshFont,
                        fontSize = 23.sp,
                        lineHeight = 40.sp,
                        color = defaultTextColor,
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

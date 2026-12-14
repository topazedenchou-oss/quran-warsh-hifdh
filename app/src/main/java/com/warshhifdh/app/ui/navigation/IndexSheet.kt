package com.warshhifdh.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.warshhifdh.app.R
import com.warshhifdh.app.data.local.dao.HizbThumnEntry
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.ui.mushaf.BookmarkItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndexBottomSheet(
    surahs: List<SurahEntity>,
    hizbThumnList: List<HizbThumnEntry>,
    bookmarks: List<BookmarkItem>,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.tab_surahs),
        stringResource(R.string.tab_pages),
        stringResource(R.string.tab_hizb),
        stringResource(R.string.tab_bookmarks)
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
        ) {
            Text(
                text = stringResource(R.string.index_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(text = title, maxLines = 1) }
                    )
                }
            }

            when (selectedTab) {
                0 -> SurahsTab(surahs = surahs, onSelectPage = {
                    onSelectPage(it)
                    onDismiss()
                })
                1 -> PagesTab(onSelectPage = {
                    onSelectPage(it)
                    onDismiss()
                })
                2 -> HizbThumnTab(entries = hizbThumnList, onSelectPage = {
                    onSelectPage(it)
                    onDismiss()
                })
                3 -> BookmarksTab(bookmarks = bookmarks, onSelectPage = {
                    onSelectPage(it)
                    onDismiss()
                })
            }
        }
    }
}

@Composable
private fun SurahsTab(
    surahs: List<SurahEntity>,
    onSelectPage: (Int) -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(surahs, key = { it.id }) { surah ->
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.surah_prefix, surah.nameAr),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                supportingContent = {
                    Text(text = stringResource(R.string.ayah_count_label, surah.ayahCountWarsh))
                },
                leadingContent = {
                    Text(
                        text = "${surah.id}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                trailingContent = {
                    Text(
                        text = stringResource(R.string.page_label, surah.startPage),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                modifier = Modifier.clickable { onSelectPage(surah.startPage) }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun PagesTab(onSelectPage: (Int) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 84.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(604) { index ->
            val page = index + 1
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.clickable { onSelectPage(page) }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Text(
                        text = "$page",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun HizbThumnTab(
    entries: List<HizbThumnEntry>,
    onSelectPage: (Int) -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(entries) { entry ->
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.hizb_thumn_label, entry.hizb, entry.thumn),
                        fontWeight = FontWeight.Medium
                    )
                },
                trailingContent = {
                    Text(text = stringResource(R.string.page_label, entry.startPage))
                },
                modifier = Modifier.clickable { onSelectPage(entry.startPage) }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun BookmarksTab(
    bookmarks: List<BookmarkItem>,
    onSelectPage: (Int) -> Unit
) {
    if (bookmarks.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Text(
                text = stringResource(R.string.no_bookmarks),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(bookmarks, key = { it.ayah.id }) { item ->
                ListItem(
                    headlineContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.surah_prefix, item.surahNameAr),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(text = stringResource(R.string.ayah_label, item.ayah.ayahNumber))
                        }
                    },
                    trailingContent = {
                        Text(text = stringResource(R.string.page_label, item.ayah.pageNumber))
                    },
                    modifier = Modifier.clickable { onSelectPage(item.ayah.pageNumber) }
                )
                HorizontalDivider()
            }
        }
    }
}

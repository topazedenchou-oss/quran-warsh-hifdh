package com.warshhifdh.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.warshhifdh.app.R
import com.warshhifdh.app.data.local.entity.AyahEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AyahActionBottomSheet(
    ayah: AyahEntity,
    surahNameAr: String,
    isBookmarked: Boolean,
    onListen: () -> Unit,
    onToggleBookmark: () -> Unit,
    onTestHifdh: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "${stringResource(R.string.surah_prefix, surahNameAr)} — ${stringResource(R.string.ayah_label, ayah.ayahNumber)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text(stringResource(R.string.action_listen)) },
                leadingContent = {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                },
                modifier = Modifier.clickable {
                    onListen()
                    onDismiss()
                }
            )

            ListItem(
                headlineContent = {
                    Text(
                        stringResource(
                            if (isBookmarked) R.string.action_remove_bookmark else R.string.action_bookmark
                        )
                    )
                },
                leadingContent = {
                    Icon(
                        if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = null
                    )
                },
                modifier = Modifier.clickable {
                    onToggleBookmark()
                    onDismiss()
                }
            )

            ListItem(
                headlineContent = { Text(stringResource(R.string.action_test_hifdh)) },
                leadingContent = {
                    Icon(Icons.Default.Mic, contentDescription = null)
                },
                modifier = Modifier.clickable {
                    onTestHifdh()
                    onDismiss()
                }
            )
        }
    }
}

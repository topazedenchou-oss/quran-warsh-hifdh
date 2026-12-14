package com.warshhifdh.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.warshhifdh.app.R
import com.warshhifdh.app.ui.theme.TajwidPalette

@Composable
fun TajwidLegendDialog(
    enabled: Boolean,
    isDark: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = TajwidPalette.forTheme(MaterialTheme.colorScheme.onSurface, isDark)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.tajwid_legend_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tajwid_toggle_label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled
                    )
                }

                TajwidLegendRow(palette.maddColor, stringResource(R.string.tajwid_rule_madd))
                TajwidLegendRow(palette.ghunnahColor, stringResource(R.string.tajwid_rule_ghunnah))
                TajwidLegendRow(palette.qalqalahColor, stringResource(R.string.tajwid_rule_qalqalah))
                TajwidLegendRow(palette.warshTaqlilColor, stringResource(R.string.tajwid_rule_warsh))
                TajwidLegendRow(palette.silentColor, stringResource(R.string.tajwid_rule_silent))
                TajwidLegendRow(palette.waqfColor, stringResource(R.string.tajwid_rule_waqf))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.hifdh_close))
            }
        }
    )
}

@Composable
private fun TajwidLegendRow(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

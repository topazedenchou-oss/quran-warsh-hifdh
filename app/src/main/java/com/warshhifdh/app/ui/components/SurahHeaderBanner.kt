package com.warshhifdh.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.warshhifdh.app.R

const val WARSH_BASMALA_TEXT = "بِسْمِ اِ۬للَّهِ اِ۬لرَّحْمَٰنِ اِ۬لرَّحِيمِ"

@Composable
fun SurahHeaderBanner(
    surahNameAr: String,
    ayahCount: Int?,
    showBasmala: Boolean,
    warshFont: FontFamily,
    modifier: Modifier = Modifier
) {
    val hilalColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IslamicHilalIcon(
                    color = hilalColor,
                    mirrored = false,
                    modifier = Modifier.size(22.dp)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.surah_prefix, surahNameAr),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (ayahCount != null && ayahCount > 0) {
                        Text(
                            text = stringResource(R.string.ayah_count_label, ayahCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IslamicHilalIcon(
                    color = hilalColor,
                    mirrored = true,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (showBasmala) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = WARSH_BASMALA_TEXT,
                fontFamily = warshFont,
                fontSize = 22.sp,
                lineHeight = 36.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun IslamicHilalIcon(
    color: Color,
    mirrored: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            addOval(Rect(0f, 0f, w, h))
        }
        val offsetX = if (mirrored) -w * 0.28f else w * 0.28f
        val offsetY = -h * 0.10f
        val innerRadiusScale = 0.80f
        val inset = (1f - innerRadiusScale) * 0.5f
        val inner = Path().apply {
            addOval(
                Rect(
                    left = w * inset + offsetX,
                    top = h * inset + offsetY,
                    right = w * (1f - inset) + offsetX,
                    bottom = h * (1f - inset) + offsetY
                )
            )
        }
        val crescent = Path().apply {
            op(outer, inner, PathOperation.Difference)
        }
        drawPath(path = crescent, color = color)
    }
}

fun toArabicIndicDigits(number: Int): String {
    val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return number.toString().map { ch ->
        if (ch in '0'..'9') arabicDigits[ch - '0'] else ch
    }.joinToString("")
}

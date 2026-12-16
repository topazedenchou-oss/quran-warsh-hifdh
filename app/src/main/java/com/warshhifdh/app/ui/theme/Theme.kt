package com.warshhifdh.app.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import com.warshhifdh.app.data.repository.MushafThemeMode

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1B5E20),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF0A2E0D),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFEEEEEE),
    onSurfaceVariant = Color(0xFF424242)
)

private val SepiaColorScheme = lightColorScheme(
    primary = Color(0xFF5D4037),
    onPrimary = Color(0xFFFFF8E1),
    primaryContainer = Color(0xFFEFE0C9),
    onPrimaryContainer = Color(0xFF3E2723),
    background = Color(0xFFF6EFE0),
    onBackground = Color(0xFF2B2118),
    surface = Color(0xFFFBF6EA),
    onSurface = Color(0xFF2B2118),
    surfaceVariant = Color(0xFFE9DEC9),
    onSurfaceVariant = Color(0xFF5A4B3C)
)

private val OledDarkColorScheme = darkColorScheme(
    primary = Color(0xFF81C784),
    onPrimary = Color(0xFF002107),
    primaryContainer = Color(0xFF1B3B1E),
    onPrimaryContainer = Color(0xFFC8E6C9),
    background = Color(0xFF000000),
    onBackground = Color(0xFFEAEAEA),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFEAEAEA),
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFFB0B0B0)
)

@Composable
fun rememberWarshFontFamily(): FontFamily {
    val context = LocalContext.current
    return remember(context) {
        loadWarshFontFamily(context)
    }
}

private fun loadWarshFontFamily(context: Context): FontFamily {
    val fromAssets = runCatching {
        Typeface.createFromAsset(context.assets, "fonts/uthmanic_warsh_v21.ttf")
    }.getOrNull()
    return if (fromAssets != null) {
        FontFamily(fromAssets)
    } else {
        FontFamily.Serif
    }
}

@Composable
fun WarshHifdhTheme(
    themeMode: MushafThemeMode = MushafThemeMode.SEPIA,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        MushafThemeMode.LIGHT -> LightColorScheme
        MushafThemeMode.SEPIA -> SepiaColorScheme
        MushafThemeMode.OLED_DARK -> OledDarkColorScheme
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

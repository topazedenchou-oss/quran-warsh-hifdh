package com.warshhifdh.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WarshTajwidHighlighterTest {

    @Test
    fun colorizePreservesExactTextAndDetectsWarshRules() {
        val sample = "اَ۬لضَّآلِّينَۖ بِالْكٰ۪فِرِينَ يَخْلُقْ بِهِۦ اَلِيمُۢ"
        val clusters = WarshTajwidHighlighter.classifyClusters(sample)

        // La concaténation des clusters doit restituer le texte Warsh exact au caractère près
        assertEquals(sample, clusters.joinToString("") { it.first })

        // Maddah (\u0653) et Small Ya (\u06E6) -> MADD
        assertTrue(clusters.any { it.second == WarshTajwidRule.MADD })
        // Taqlil Warsh (\u06EA) sur ك۪ -> WARSH_TAQLIL
        assertTrue(clusters.any { it.second == WarshTajwidRule.WARSH_TAQLIL })
        // Qalqalah قْ -> QALQALAH
        assertTrue(clusters.any { it.second == WarshTajwidRule.QALQALAH })
        // Iqlab (\u06E2) -> GHUNNAH
        assertTrue(clusters.any { it.second == WarshTajwidRule.GHUNNAH })
        // Waqf (\u06D6) -> WAQF_SIGN
        assertTrue(clusters.any { it.second == WarshTajwidRule.WAQF_SIGN })

        val annotated = WarshTajwidHighlighter.colorize(
            text = sample,
            defaultColor = Color.Black,
            isDark = false,
            enabled = true
        )
        assertEquals(sample, annotated.text)
        assertTrue(annotated.spanStyles.isNotEmpty())
    }

    @Test
    fun disabledHighlighterReturnsPlainAnnotatedString() {
        val sample = "بِسْمِ اللَّهِ"
        val annotated = WarshTajwidHighlighter.colorize(
            text = sample,
            defaultColor = Color.Black,
            isDark = false,
            enabled = false
        )
        assertEquals(sample, annotated.text)
        assertTrue(annotated.spanStyles.isEmpty())
    }
}

package com.warshhifdh.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

enum class WarshTajwidRule {
    NONE,
    MADD,           // المدود (ٓ ، ۥ ، ۦ ، ۧ)
    GHUNNAH,        // الغنة / الإخفاء / الإدغام / الإقلاب (نّ، مّ، ۢ، نْ/تنوين، مْ)
    QALQALAH,       // القلقلة (ق ط ب ج د ساكنة)
    WARSH_TAQLIL,   // التقليل والإمالة والتسهيل الورشي (۪ ، ۬ على غير همزة الوصل)
    SILENT_LETTER,  // الحروف الزائدة / الساكنة غير المنطوقة (۟)
    WAQF_SIGN       // علامات الوقف والسجدة (ۖ ۗ ۘ ۙ ۚ ۛ ۜ ۩ ے)
}

data class TajwidPalette(
    val defaultColor: Color,
    val maddColor: Color,
    val ghunnahColor: Color,
    val qalqalahColor: Color,
    val warshTaqlilColor: Color,
    val silentColor: Color,
    val waqfColor: Color
) {
    companion object {
        fun forTheme(defaultTextColor: Color, isDark: Boolean): TajwidPalette {
            return if (isDark) {
                TajwidPalette(
                    defaultColor = defaultTextColor,
                    maddColor = Color(0xFFEF5350),
                    ghunnahColor = Color(0xFF66BB6A),
                    qalqalahColor = Color(0xFF42A5F5),
                    warshTaqlilColor = Color(0xFFCE93D8),
                    silentColor = defaultTextColor.copy(alpha = 0.45f),
                    waqfColor = Color(0xFFFFB74D)
                )
            } else {
                TajwidPalette(
                    defaultColor = defaultTextColor,
                    maddColor = Color(0xFFC62828),
                    ghunnahColor = Color(0xFF1B7A3E),
                    qalqalahColor = Color(0xFF1565C0),
                    warshTaqlilColor = Color(0xFF7B1FA2),
                    silentColor = defaultTextColor.copy(alpha = 0.45f),
                    waqfColor = Color(0xFFB26A00)
                )
            }
        }
    }
}

object WarshTajwidHighlighter {

    private data class Cluster(
        val raw: String,
        val baseChar: Char,
        val marks: String,
        val isStandaloneSymbol: Boolean
    )

    private val QALQALAH_LETTERS = setOf('ق', 'ط', 'ب', 'ج', 'د')
    private val IDGHAM_GHUNNAH_LETTERS = setOf('ي', 'ن', 'م', 'و')
    private val IKHFA_LETTERS = setOf(
        'ت', 'ث', 'ج', 'د', 'ذ', 'ز', 'س', 'ش', 'ص', 'ض', 'ط', 'ظ', 'ف', 'ق', 'ك'
    )
    private val TANWIN_MARKS = setOf('\u064B', '\u064C', '\u064D', '\u065E')
    private val WAQF_SYMBOLS = setOf(
        '\u06D2', '\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC', '\u06E9'
    )

    private fun isCombiningMark(ch: Char): Boolean {
        val code = ch.code
        if (ch in WAQF_SYMBOLS) return false
        return (code in 0x0610..0x061A) ||
            (code in 0x064B..0x065F) ||
            code == 0x0670 ||
            code == 0x06DF ||
            code == 0x06E2 ||
            code == 0x06E5 ||
            code == 0x06E6 ||
            code == 0x06E7 ||
            code == 0x06E8 ||
            code == 0x06EA ||
            code == 0x06EC
    }

    private fun isArabicLetter(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x0621..0x064A) || code == 0x0671
    }

    private fun tokenizeClusters(text: String): List<Cluster> {
        val clusters = mutableListOf<Cluster>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch in WAQF_SYMBOLS) {
                clusters.add(Cluster(ch.toString(), ch, "", isStandaloneSymbol = true))
                i++
                continue
            }
            if (!isArabicLetter(ch)) {
                clusters.add(Cluster(ch.toString(), ch, "", isStandaloneSymbol = true))
                i++
                continue
            }
            val start = i
            i++
            val marksBuilder = StringBuilder()
            while (i < text.length && isCombiningMark(text[i])) {
                marksBuilder.append(text[i])
                i++
            }
            clusters.add(
                Cluster(
                    raw = text.substring(start, i),
                    baseChar = ch,
                    marks = marksBuilder.toString(),
                    isStandaloneSymbol = false
                )
            )
        }
        return clusters
    }

    private fun nextArabicLetterCluster(clusters: List<Cluster>, fromIndex: Int): Cluster? {
        for (idx in (fromIndex + 1) until clusters.size) {
            val c = clusters[idx]
            if (!c.isStandaloneSymbol) return c
        }
        return null
    }

    fun classifyClusters(text: String): List<Pair<String, WarshTajwidRule>> {
        val clusters = tokenizeClusters(text)
        return clusters.mapIndexed { idx, c ->
            if (c.isStandaloneSymbol) {
                val rule = if (c.baseChar in WAQF_SYMBOLS) WarshTajwidRule.WAQF_SIGN else WarshTajwidRule.NONE
                return@mapIndexed c.raw to rule
            }

            val marks = c.marks
            val hasMaddah = '\u0653' in marks || '\u06E5' in marks || '\u06E6' in marks || '\u06E7' in marks
            val hasSilent = '\u06DF' in marks
            val hasIqlab = '\u06E2' in marks
            val hasShadda = '\u0651' in marks
            val hasSukun = '\u0652' in marks
            val hasTaqlil = '\u06EA' in marks && c.baseChar != 'ا'
            val hasWarshTashilDot = '\u06EC' in marks && c.baseChar != 'ا'
            val hasTanwin = marks.any { it in TANWIN_MARKS }
            val hasAnyVowel = marks.any {
                it in setOf('\u064E', '\u064F', '\u0650', '\u064B', '\u064C', '\u064D', '\u065E', '\u0670')
            }

            val nextLetter = nextArabicLetterCluster(clusters, idx)
            val nextBase = nextLetter?.baseChar

            val rule = when {
                hasSilent -> WarshTajwidRule.SILENT_LETTER
                hasMaddah -> WarshTajwidRule.MADD
                hasIqlab -> WarshTajwidRule.GHUNNAH
                hasTaqlil || hasWarshTashilDot -> WarshTajwidRule.WARSH_TAQLIL
                (c.baseChar == 'ن' || c.baseChar == 'م') && hasShadda -> WarshTajwidRule.GHUNNAH
                c.baseChar in QALQALAH_LETTERS && hasSukun -> WarshTajwidRule.QALQALAH
                (hasTanwin || (c.baseChar == 'ن' && (hasSukun || !hasAnyVowel))) &&
                    nextBase != null &&
                    (nextBase in IDGHAM_GHUNNAH_LETTERS || nextBase in IKHFA_LETTERS) -> WarshTajwidRule.GHUNNAH
                c.baseChar == 'م' && (hasSukun || !hasAnyVowel) &&
                    (nextBase == 'م' || nextBase == 'ب') -> WarshTajwidRule.GHUNNAH
                else -> WarshTajwidRule.NONE
            }
            c.raw to rule
        }
    }

    fun colorize(
        text: String,
        defaultColor: Color,
        isDark: Boolean,
        enabled: Boolean = true
    ): AnnotatedString {
        if (!enabled || text.isEmpty()) {
            return AnnotatedString(text)
        }
        val palette = TajwidPalette.forTheme(defaultColor, isDark)
        val classified = classifyClusters(text)
        return buildAnnotatedString {
            for ((chunk, rule) in classified) {
                val color = when (rule) {
                    WarshTajwidRule.MADD -> palette.maddColor
                    WarshTajwidRule.GHUNNAH -> palette.ghunnahColor
                    WarshTajwidRule.QALQALAH -> palette.qalqalahColor
                    WarshTajwidRule.WARSH_TAQLIL -> palette.warshTaqlilColor
                    WarshTajwidRule.SILENT_LETTER -> palette.silentColor
                    WarshTajwidRule.WAQF_SIGN -> palette.waqfColor
                    WarshTajwidRule.NONE -> palette.defaultColor
                }
                if (color == palette.defaultColor) {
                    append(chunk)
                } else {
                    pushStyle(SpanStyle(color = color))
                    append(chunk)
                    pop()
                }
            }
        }
    }
}

package com.warshhifdh.app.domain.matching

object ArabicWarshNormalizer {

    private val DIACRITICS_REGEX = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val NON_ARABIC_LETTERS_REGEX = Regex("[^\\u0621-\\u064A]")

    fun normalize(text: String): String {
        val noDiacritics = DIACRITICS_REGEX.replace(text, "")
        val unified = buildString(noDiacritics.length) {
            for (ch in noDiacritics) {
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                    'ة' -> append('ه')
                    'ى' -> append('ي')
                    'ؤ' -> append('و')
                    'ئ' -> append('ي')
                    else -> append(ch)
                }
            }
        }
        return NON_ARABIC_LETTERS_REGEX.replace(unified, "").trim()
    }

    /**
     * Génère la forme contractée par Naql pour deux mots consécutifs
     * (ex. "قد" + "افلح" -> "قدفلح").
     */
    fun combineWithNaql(firstNormalized: String, secondNormalized: String): String {
        val secondWithoutLeadingAlif = if (secondNormalized.startsWith('ا') && secondNormalized.length > 1) {
            secondNormalized.substring(1)
        } else {
            secondNormalized
        }
        return firstNormalized + secondWithoutLeadingAlif
    }
}

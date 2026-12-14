package com.warshhifdh.app.domain.matching

import com.warshhifdh.app.domain.model.HifdhWordItem
import com.warshhifdh.app.domain.model.WordState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordMatcherTest {

    private val matcher = WordMatcher()

    private fun sampleWords(vararg texts: String): List<HifdhWordItem> {
        return texts.mapIndexed { idx, txt ->
            HifdhWordItem(
                id = idx + 1,
                ayahId = 1,
                lineNumber = 2,
                wordIndex = idx + 1,
                textWarsh = txt,
                textNormalized = ArabicWarshNormalizer.normalize(txt),
                state = WordState.HIDDEN
            )
        }
    }

    @Test
    fun normalizerHandlesDiacriticsAlifTaMarbutaAndWarshMarks() {
        assertEquals("بسم", ArabicWarshNormalizer.normalize("بِسْمِ"))
        assertEquals("الرحمن", ArabicWarshNormalizer.normalize("الرَّحْمَٰنِ"))
        assertEquals("الصلوه", ArabicWarshNormalizer.normalize("الصَّلَوٰةَ"))
        assertEquals("الصلاه", ArabicWarshNormalizer.normalize("الصَّلَاةَ"))
        assertEquals("يومنون", ArabicWarshNormalizer.normalize("يُؤْمِنُونَ"))
        assertEquals("يومنون", ArabicWarshNormalizer.normalize("يُومِنُونَ"))
        assertEquals("انعمت", ArabicWarshNormalizer.normalize("أَنْعَمْتَ"))
        // Signe d'Imalah Warsh (\u06EC)
        assertEquals("الدنيا", ArabicWarshNormalizer.normalize("الدُّنْيَا\u06EC"))
    }

    @Test
    fun normalSequentialRecitationMarksWordsCorrect() {
        val words = sampleWords("بِسْمِ", "اللَّهِ", "الرَّحْمَٰنِ", "الرَّحِيمِ")
        val result = matcher.matchTranscript(words, 0, "بسم الله الرحمن")

        assertTrue(result.matchedAny)
        assertFalse(result.hadSkippedError)
        assertEquals(3, result.nextCursorIndex)
        assertEquals(WordState.CORRECT, result.updatedWords[0].state)
        assertEquals(WordState.CORRECT, result.updatedWords[1].state)
        assertEquals(WordState.CORRECT, result.updatedWords[2].state)
        assertEquals(WordState.HIDDEN, result.updatedWords[3].state)
    }

    @Test
    fun skippedWordIsMarkedErrorAndCursorAdvances() {
        val words = sampleWords("الْحَمْدُ", "لِلَّهِ", "رَبِّ", "الْعَالَمِينَ")
        // L'utilisateur saute "لِلَّهِ" et récite "الحمد رب"
        val result = matcher.matchTranscript(words, 0, "الحمد رب")

        assertTrue(result.matchedAny)
        assertTrue(result.hadSkippedError)
        assertEquals(3, result.nextCursorIndex)
        assertEquals(WordState.CORRECT, result.updatedWords[0].state)
        assertEquals(WordState.ERROR, result.updatedWords[1].state)
        assertEquals(WordState.CORRECT, result.updatedWords[2].state)
        assertEquals(WordState.HIDDEN, result.updatedWords[3].state)
    }

    @Test
    fun warshIbdalMatchesYuminunWithHafsSpelling() {
        val words = sampleWords("الَّذِينَ", "يُومِنُونَ", "بِالْغَيْبِ")
        val result = matcher.matchTranscript(words, 0, "الذين يؤمنون بالغيب")

        assertTrue(result.matchedAny)
        assertFalse(result.hadSkippedError)
        assertEquals(3, result.nextCursorIndex)
        assertTrue(result.updatedWords.all { it.state == WordState.CORRECT })
    }

    @Test
    fun warshNaqlMatchesCombinedSpokenToken() {
        val words = sampleWords("قَدْ", "أَفْلَحَ", "الْمُؤْمِنُونَ")
        val result = matcher.matchTranscript(words, 0, "قدفلح المومنون")

        assertTrue(result.matchedAny)
        assertFalse(result.hadSkippedError)
        assertEquals(3, result.nextCursorIndex)
        assertTrue(result.updatedWords.all { it.state == WordState.CORRECT })
    }

    @Test
    fun fullRecitationAlignmentDetectsMultipleSkippedWordsInMiddle() {
        val words = sampleWords(
            "الْحَمْدُ", "لِلَّهِ", "رَبِّ", "الْعَالَمِينَ",
            "الرَّحْمَٰنِ", "الرَّحِيمِ", "مَلِكِ", "يَوْمِ", "الدِّينِ"
        )
        // L'utilisateur saute 3 mots au milieu ("رب العالمين الرحمن")
        val result = matcher.alignFullRecitation(words, "الحمد لله الرحيم ملك يوم الدين")

        assertTrue(result.matchedAny)
        assertTrue(result.hadSkippedError)
        assertEquals(WordState.CORRECT, result.updatedWords[0].state)
        assertEquals(WordState.CORRECT, result.updatedWords[1].state)
        assertEquals(WordState.ERROR, result.updatedWords[2].state)
        assertEquals(WordState.ERROR, result.updatedWords[3].state)
        assertEquals(WordState.ERROR, result.updatedWords[4].state)
        assertEquals(WordState.CORRECT, result.updatedWords[5].state)
        assertEquals(WordState.CORRECT, result.updatedWords[6].state)
        assertEquals(WordState.CORRECT, result.updatedWords[7].state)
        assertEquals(WordState.CORRECT, result.updatedWords[8].state)
    }

    @Test
    fun uthmanicSpellingAndPartialRecitationLeaveTrailingWordsHidden() {
        val words = sampleWords("مَٰلِكِ", "يَوْمِ", "الدِّينِ", "إِيَّاكَ", "نَعْبُدُ")
        // L'utilisateur récite seulement les 2 premiers mots ("مالك يوم")
        val result = matcher.alignFullRecitation(words, "مالك يوم")

        assertTrue(result.matchedAny)
        assertEquals(WordState.CORRECT, result.updatedWords[0].state)
        assertEquals(WordState.CORRECT, result.updatedWords[1].state)
        assertEquals(WordState.HIDDEN, result.updatedWords[2].state)
        assertEquals(WordState.HIDDEN, result.updatedWords[3].state)
        assertEquals(WordState.HIDDEN, result.updatedWords[4].state)
    }

    @Test
    fun largeRangeBandedAlignmentMatchesPartialRecitationAccurately() {
        val base = listOf("الحمد", "لله", "رب", "العالمين", "الرحمن", "الرحيم", "ملك", "يوم", "الدين")
        val largeWords = (0 until 220).map { idx ->
            val txt = base[idx % base.size]
            HifdhWordItem(
                id = idx + 1,
                ayahId = (idx / 9) + 1,
                lineNumber = (idx / 10) + 1,
                wordIndex = (idx % 9) + 1,
                textWarsh = txt,
                textNormalized = ArabicWarshNormalizer.normalize(txt),
                state = WordState.HIDDEN
            )
        }
        // Réciter les 165 premiers mots en sautant le mot d'indice 10
        val spoken = (0 until 165).filter { it != 10 }.joinToString(" ") { largeWords[it].textNormalized }
        val result = matcher.alignFullRecitation(largeWords, spoken)

        assertTrue(result.matchedAny)
        assertTrue(result.hadSkippedError)
        assertEquals(WordState.ERROR, result.updatedWords[10].state)
        assertEquals(WordState.CORRECT, result.updatedWords[164].state)
        assertEquals(WordState.HIDDEN, result.updatedWords[165].state)
        assertEquals(WordState.HIDDEN, result.updatedWords.last().state)
    }

    @Test
    fun configurablePrecisionThresholdChangesMatchStrictness() {
        val words = sampleWords("الْعَالَمِينَ")
        // "العالمون" vs "العالمين" -> 1 substitution (ي/و cost 0.4) sur 8 chars => sim ~0.95 ;
        // avec "العالمان" (ا/ي 0.4 + م/ن? non: العالمين vs العالمان = 0.4/8 = 0.95, testons un écart ~0.75)
        // "الرحمن" (6) vs "الرحما" (6) -> 1 substitution ن/ا = 1.0 => sim = 5/6 = 0.833f
        val rahman = sampleWords("الرَّحْمَٰنِ")
        val defaultResult = WordMatcher(similarityThreshold = 0.60f).matchTranscript(rahman, 0, "الرحما")
        val strict90Result = WordMatcher(similarityThreshold = 0.90f).matchTranscript(rahman, 0, "الرحما")

        assertTrue(defaultResult.matchedAny)
        assertFalse(strict90Result.matchedAny)
    }
}

package com.warshhifdh.app.domain.matching

import com.warshhifdh.app.domain.model.HifdhWordItem
import com.warshhifdh.app.domain.model.WordState
import kotlin.math.max
import kotlin.math.min

data class MatchResult(
    val updatedWords: List<HifdhWordItem>,
    val nextCursorIndex: Int,
    val matchedAny: Boolean,
    val hadSkippedError: Boolean
)

class WordMatcher(
    private val similarityThreshold: Float = 0.60f,
    private val lookaheadWindow: Int = 2
) {

    /**
     * Alignement global (Needleman-Wunsch) entre les mots attendus d'un passage/page
     * et la transcription complète d'un enregistrement Tasmii.
     * Les mots situés après le dernier mot reconnu restent HIDDEN (récitation partielle tolérée).
     */
    fun alignFullRecitation(
        words: List<HifdhWordItem>,
        transcript: String
    ): MatchResult {
        val tokens = transcript
            .split(Regex("\\s+"))
            .map { ArabicWarshNormalizer.normalize(it) }
            .filter { it.isNotEmpty() }

        if (words.isEmpty() || tokens.isEmpty()) {
            return MatchResult(words, 0, matchedAny = false, hadSkippedError = false)
        }

        val expected = words.map {
            ArabicWarshNormalizer.normalize(it.textNormalized.ifEmpty { it.textWarsh })
        }

        val n = expected.size
        val m = tokens.size
        val dp = Array(n + 1) { IntArray(m + 1) }

        for (i in 1..n) dp[i][0] = dp[i - 1][0] - 1
        for (j in 1..m) dp[0][j] = dp[0][j - 1] - 1

        for (i in 1..n) {
            for (j in 1..m) {
                val sim = normalizedSimilarity(expected[i - 1], tokens[j - 1])
                val diagScore = dp[i - 1][j - 1] + if (sim >= similarityThreshold) (sim * 10).toInt() else -4
                val upScore = dp[i - 1][j] - 2
                val leftScore = dp[i][j - 1] - 2
                var best = max(diagScore, max(upScore, leftScore))

                if (i >= 2) {
                    val naql = ArabicWarshNormalizer.combineWithNaql(expected[i - 2], expected[i - 1])
                    val naqlSim = normalizedSimilarity(naql, tokens[j - 1])
                    if (naqlSim >= max(0.80f, similarityThreshold)) {
                        best = max(best, dp[i - 2][j - 1] + (naqlSim * 14).toInt())
                    }
                }
                dp[i][j] = best
            }
        }

        val matchedIndices = BooleanArray(n)
        var i = n
        var j = m
        while (i > 0 && j > 0) {
            val cur = dp[i][j]
            if (i >= 2) {
                val naql = ArabicWarshNormalizer.combineWithNaql(expected[i - 2], expected[i - 1])
                val naqlSim = normalizedSimilarity(naql, tokens[j - 1])
                if (naqlSim >= max(0.80f, similarityThreshold) &&
                    cur == dp[i - 2][j - 1] + (naqlSim * 14).toInt()
                ) {
                    matchedIndices[i - 1] = true
                    matchedIndices[i - 2] = true
                    i -= 2
                    j -= 1
                    continue
                }
            }
            val sim = normalizedSimilarity(expected[i - 1], tokens[j - 1])
            val diagStep = if (sim >= similarityThreshold) (sim * 10).toInt() else -4
            if (cur == dp[i - 1][j - 1] + diagStep) {
                if (sim >= similarityThreshold) {
                    matchedIndices[i - 1] = true
                }
                i -= 1
                j -= 1
            } else if (cur == dp[i - 1][j] - 2) {
                i -= 1
            } else {
                j -= 1
            }
        }

        val lastMatchedIdx = matchedIndices.indexOfLast { it }
        if (lastMatchedIdx < 0) {
            return MatchResult(words, 0, matchedAny = false, hadSkippedError = false)
        }

        var hadError = false
        val updated = words.mapIndexed { idx, item ->
            when {
                matchedIndices[idx] -> item.copy(state = WordState.CORRECT)
                idx < lastMatchedIdx -> {
                    hadError = true
                    if (item.state == WordState.HINT) item else item.copy(state = WordState.ERROR)
                }
                else -> item // Mots non encore récités restent tels quels (HIDDEN)
            }
        }

        return MatchResult(
            updatedWords = updated,
            nextCursorIndex = (lastMatchedIdx + 1).coerceAtMost(words.size),
            matchedAny = true,
            hadSkippedError = hadError
        )
    }

    fun matchTranscript(
        words: List<HifdhWordItem>,
        currentIndex: Int,
        transcript: String
    ): MatchResult {
        val tokens = transcript
            .split(Regex("\\s+"))
            .map { ArabicWarshNormalizer.normalize(it) }
            .filter { it.isNotEmpty() }

        if (tokens.isEmpty() || currentIndex !in words.indices) {
            return MatchResult(words, currentIndex, matchedAny = false, hadSkippedError = false)
        }

        val mutableWords = words.toMutableList()
        var cursor = currentIndex
        var matchedAny = false
        var hadSkippedError = false

        for (token in tokens) {
            if (cursor !in mutableWords.indices) break

            if (cursor + 1 < mutableWords.size) {
                val w1 = ArabicWarshNormalizer.normalize(mutableWords[cursor].textNormalized.ifEmpty { mutableWords[cursor].textWarsh })
                val w2 = ArabicWarshNormalizer.normalize(mutableWords[cursor + 1].textNormalized.ifEmpty { mutableWords[cursor + 1].textWarsh })
                val naqlCombined = ArabicWarshNormalizer.combineWithNaql(w1, w2)
                if (normalizedSimilarity(token, naqlCombined) >= max(0.80f, similarityThreshold)) {
                    mutableWords[cursor] = mutableWords[cursor].copy(state = WordState.CORRECT)
                    mutableWords[cursor + 1] = mutableWords[cursor + 1].copy(state = WordState.CORRECT)
                    cursor += 2
                    matchedAny = true
                    continue
                }
            }

            val maxLook = min(cursor + lookaheadWindow, mutableWords.lastIndex)
            var matchedOffset: Int? = null
            for (idx in cursor..maxLook) {
                val target = ArabicWarshNormalizer.normalize(
                    mutableWords[idx].textNormalized.ifEmpty { mutableWords[idx].textWarsh }
                )
                if (normalizedSimilarity(token, target) >= similarityThreshold) {
                    matchedOffset = idx
                    break
                }
            }

            if (matchedOffset != null) {
                if (matchedOffset > cursor) {
                    for (skipped in cursor until matchedOffset) {
                        if (mutableWords[skipped].state == WordState.HIDDEN) {
                            mutableWords[skipped] = mutableWords[skipped].copy(state = WordState.ERROR)
                            hadSkippedError = true
                        }
                    }
                }
                mutableWords[matchedOffset] = mutableWords[matchedOffset].copy(state = WordState.CORRECT)
                cursor = matchedOffset + 1
                matchedAny = true
            }
        }

        return MatchResult(
            updatedWords = mutableWords,
            nextCursorIndex = cursor,
            matchedAny = matchedAny,
            hadSkippedError = hadSkippedError
        )
    }

    fun normalizedSimilarity(a: String, b: String): Float {
        if (a.isEmpty() && b.isEmpty()) return 1.0f
        if (a.isEmpty() || b.isEmpty()) return 0.0f
        if (a == b) return 1.0f
        val dist = weightedLevenshtein(a, b)
        val maxLen = max(a.length, b.length).toFloat()
        return (1.0f - (dist / maxLen)).coerceIn(0.0f, 1.0f)
    }

    private fun weightedLevenshtein(a: String, b: String): Float {
        val m = a.length
        val n = b.length
        var prev = FloatArray(n + 1)
        for (j in 1..n) {
            prev[j] = prev[j - 1] + indelCost(b[j - 1])
        }
        var curr = FloatArray(n + 1)

        for (i in 1..m) {
            curr[0] = prev[0] + indelCost(a[i - 1])
            for (j in 1..n) {
                val sub = prev[j - 1] + substitutionCost(a[i - 1], b[j - 1])
                val del = prev[j] + indelCost(a[i - 1])
                val ins = curr[j - 1] + indelCost(b[j - 1])
                curr[j] = min(sub, min(del, ins))
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    private fun indelCost(ch: Char): Float {
        return when (ch) {
            'ا', 'و', 'ي' -> 0.5f
            else -> 1.0f
        }
    }

    private fun substitutionCost(c1: Char, c2: Char): Float {
        if (c1 == c2) return 0.0f
        val pair = if (c1 < c2) c1 to c2 else c2 to c1
        return when (pair) {
            'ت' to 'ط',
            'س' to 'ص',
            'د' to 'ض',
            'ذ' to 'ز',
            'ذ' to 'ظ',
            'ز' to 'ظ',
            'ح' to 'ه',
            'ق' to 'ك',
            'ا' to 'و',
            'ا' to 'ي',
            'و' to 'ي' -> 0.4f
            else -> 1.0f
        }
    }
}

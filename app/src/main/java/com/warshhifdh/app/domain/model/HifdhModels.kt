package com.warshhifdh.app.domain.model

enum class WordState {
    HIDDEN,
    CORRECT,
    ERROR,
    HINT
}

enum class HifdhMode {
    EMPTY_PAGE,
    FIRST_WORDS,
    FILL_BLANKS
}

sealed class HifdhRangeSpec {
    data class PageRange(
        val startPage: Int,
        val endPage: Int = startPage,
        val maxWords: Int? = null
    ) : HifdhRangeSpec()

    data class AyahRange(
        val startSurahId: Int,
        val startAyahNumber: Int,
        val endSurahId: Int,
        val endAyahNumber: Int,
        val maxWords: Int? = null
    ) : HifdhRangeSpec()
}

data class HifdhWordItem(
    val id: Int,
    val ayahId: Int,
    val lineNumber: Int,
    val wordIndex: Int,
    val textWarsh: String,
    val textNormalized: String,
    val state: WordState,
    val surahId: Int = 1,
    val ayahNumber: Int = 1,
    val pageNumber: Int = 1,
    val errorReason: String? = null
)

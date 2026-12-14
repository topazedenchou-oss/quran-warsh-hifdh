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

data class HifdhWordItem(
    val id: Int,
    val ayahId: Int,
    val lineNumber: Int,
    val wordIndex: Int,
    val textWarsh: String,
    val textNormalized: String,
    val state: WordState
)

package com.warshhifdh.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "surahs")
data class SurahEntity(
    @PrimaryKey val id: Int,
    val nameAr: String,
    val nameFr: String,
    val ayahCountWarsh: Int,
    val startPage: Int
)

@Entity(tableName = "ayahs")
data class AyahEntity(
    @PrimaryKey val id: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val pageNumber: Int,
    val hizb: Int,
    val thumn: Int
)

@Entity(
    tableName = "words",
    indices = [
        androidx.room.Index(
            value = ["pageNumber", "lineNumber"],
            name = "index_words_pageNumber_lineNumber"
        ),
        androidx.room.Index(
            value = ["ayahId"],
            name = "index_words_ayahId"
        )
    ]
)
data class WordEntity(
    @PrimaryKey val id: Int,
    val ayahId: Int,
    val pageNumber: Int,
    val lineNumber: Int,
    val wordIndex: Int,
    val textWarsh: String,
    val textNormalized: String
)

@Entity(tableName = "ayah_audio_map")
data class AyahAudioMapEntity(
    @PrimaryKey val warshAyahId: Int,
    val mp3FileCode: String,
    val sequenceOrder: Int,
    val hosaryStartMs: Long,
    val hosaryEndMs: Long
)

@Entity(tableName = "hifdh_sessions")
data class HifdhSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetType: String,
    val targetId: Int,
    val accuracyPct: Float,
    val missedWordIds: String,
    val timestamp: Long
)

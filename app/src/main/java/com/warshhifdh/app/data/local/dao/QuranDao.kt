package com.warshhifdh.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.warshhifdh.app.data.local.entity.AyahAudioMapEntity
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.local.entity.HifdhSessionEntity
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.data.local.entity.WordEntity
import kotlinx.coroutines.flow.Flow

data class HizbThumnEntry(
    val hizb: Int,
    val thumn: Int,
    val startPage: Int
)

@Dao
interface QuranDao {
    @Query("SELECT * FROM surahs ORDER BY id ASC")
    fun observeAllSurahs(): Flow<List<SurahEntity>>

    @Query("SELECT * FROM surahs ORDER BY id ASC")
    suspend fun getAllSurahs(): List<SurahEntity>

    @Query("SELECT * FROM ayahs WHERE id = :ayahId LIMIT 1")
    suspend fun getAyahById(ayahId: Int): AyahEntity?

    @Query("SELECT * FROM ayahs WHERE surahId = :surahId AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getAyahBySurahAndNumber(surahId: Int, ayahNumber: Int): AyahEntity?

    @Query("SELECT * FROM ayahs WHERE surahId = :surahId ORDER BY ayahNumber ASC")
    suspend fun getAyahsBySurah(surahId: Int): List<AyahEntity>

    @Query("SELECT * FROM ayahs WHERE pageNumber = :pageNumber ORDER BY id ASC")
    suspend fun getAyahsByPage(pageNumber: Int): List<AyahEntity>

    @Query("SELECT * FROM ayahs WHERE id BETWEEN :startAyahId AND :endAyahId ORDER BY id ASC")
    suspend fun getAyahsInIdRange(startAyahId: Int, endAyahId: Int): List<AyahEntity>

    @Query("SELECT * FROM ayahs WHERE id IN (:ayahIds) ORDER BY id ASC")
    suspend fun getAyahsByIds(ayahIds: List<Int>): List<AyahEntity>

    @Query("SELECT * FROM words WHERE pageNumber = :pageNumber ORDER BY lineNumber ASC, id ASC")
    suspend fun getWordsByPage(pageNumber: Int): List<WordEntity>

    @Query("SELECT * FROM words WHERE pageNumber BETWEEN :startPage AND :endPage ORDER BY pageNumber ASC, lineNumber ASC, id ASC")
    suspend fun getWordsInPageRange(startPage: Int, endPage: Int): List<WordEntity>

    @Query("SELECT * FROM words WHERE ayahId BETWEEN :startAyahId AND :endAyahId ORDER BY ayahId ASC, wordIndex ASC")
    suspend fun getWordsInAyahIdRange(startAyahId: Int, endAyahId: Int): List<WordEntity>

    @Query("SELECT * FROM words WHERE ayahId = :ayahId ORDER BY wordIndex ASC")
    suspend fun getWordsByAyah(ayahId: Int): List<WordEntity>

    @Query("SELECT hizb, thumn, MIN(pageNumber) AS startPage FROM ayahs GROUP BY hizb, thumn ORDER BY hizb ASC, thumn ASC")
    suspend fun getHizbThumnIndex(): List<HizbThumnEntry>

    @Query("SELECT * FROM ayah_audio_map WHERE warshAyahId IN (:ayahIds) ORDER BY sequenceOrder ASC")
    suspend fun getAudioMappings(ayahIds: List<Int>): List<AyahAudioMapEntity>
}

@Dao
interface HifdhDao {
    @Insert
    suspend fun insertSession(session: HifdhSessionEntity): Long

    @Query("SELECT * FROM hifdh_sessions ORDER BY timestamp DESC")
    fun observeSessions(): Flow<List<HifdhSessionEntity>>
}

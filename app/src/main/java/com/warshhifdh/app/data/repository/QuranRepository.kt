package com.warshhifdh.app.data.repository

import com.warshhifdh.app.data.local.dao.HizbThumnEntry
import com.warshhifdh.app.data.local.dao.QuranDao
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.data.local.entity.WordEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

data class PageContent(
    val pageNumber: Int,
    val ayahs: List<AyahEntity>,
    val surahNames: List<String>,
    val lines: Map<Int, List<WordEntity>>
)

@Singleton
class QuranRepository @Inject constructor(
    private val quranDao: QuranDao
) {
    fun observeAllSurahs(): Flow<List<SurahEntity>> = quranDao.observeAllSurahs()

    suspend fun getAllSurahs(): List<SurahEntity> = quranDao.getAllSurahs()

    suspend fun getHizbThumnIndex(): List<HizbThumnEntry> = quranDao.getHizbThumnIndex()

    suspend fun getAyahById(ayahId: Int): AyahEntity? = quranDao.getAyahById(ayahId)

    suspend fun getAyahsByIds(ayahIds: Set<Int>): List<AyahEntity> {
        if (ayahIds.isEmpty()) return emptyList()
        return quranDao.getAyahsByIds(ayahIds.toList())
    }

    suspend fun getAudioMappings(ayahIds: List<Int>): List<com.warshhifdh.app.data.local.entity.AyahAudioMapEntity> {
        if (ayahIds.isEmpty()) return emptyList()
        return quranDao.getAudioMappings(ayahIds)
    }

    suspend fun getPageContent(pageNumber: Int): PageContent {
        val ayahs = quranDao.getAyahsByPage(pageNumber)
        val words = quranDao.getWordsByPage(pageNumber)
        val surahsById = quranDao.getAllSurahs().associateBy { it.id }
        val surahNames = ayahs.mapNotNull { surahsById[it.surahId]?.nameAr }.distinct()
        return PageContent(
            pageNumber = pageNumber,
            ayahs = ayahs,
            surahNames = surahNames,
            lines = words.groupBy { it.lineNumber }
        )
    }
}

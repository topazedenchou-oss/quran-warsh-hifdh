package com.warshhifdh.app.data.repository

import com.warshhifdh.app.data.local.dao.HizbThumnEntry
import com.warshhifdh.app.data.local.dao.QuranDao
import com.warshhifdh.app.data.local.entity.AyahAudioMapEntity
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.data.local.entity.WordEntity
import com.warshhifdh.app.domain.model.HifdhRangeSpec
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

data class PageContent(
    val pageNumber: Int,
    val ayahs: List<AyahEntity>,
    val surahNames: List<String>,
    val surahsById: Map<Int, SurahEntity>,
    val lines: Map<Int, List<WordEntity>>
)

data class HifdhRangeContent(
    val spec: HifdhRangeSpec,
    val words: List<WordEntity>,
    val ayahsById: Map<Int, AyahEntity>,
    val surahsById: Map<Int, SurahEntity>,
    val surahNames: List<String>,
    val startPage: Int,
    val endPage: Int,
    val ayahCount: Int,
    val wordCount: Int
)

@Singleton
class QuranRepository @Inject constructor(
    private val quranDao: QuranDao
) {
    fun observeAllSurahs(): Flow<List<SurahEntity>> = quranDao.observeAllSurahs()

    suspend fun getAllSurahs(): List<SurahEntity> = quranDao.getAllSurahs()

    suspend fun getHizbThumnIndex(): List<HizbThumnEntry> = quranDao.getHizbThumnIndex()

    suspend fun getAyahById(ayahId: Int): AyahEntity? = quranDao.getAyahById(ayahId)

    suspend fun getAyahsByPage(pageNumber: Int): List<AyahEntity> = quranDao.getAyahsByPage(pageNumber)

    suspend fun getAyahsBySurah(surahId: Int): List<AyahEntity> = quranDao.getAyahsBySurah(surahId)

    suspend fun getAyahsByIds(ayahIds: Set<Int>): List<AyahEntity> {
        if (ayahIds.isEmpty()) return emptyList()
        return ayahIds.chunked(900).flatMap { chunk -> quranDao.getAyahsByIds(chunk) }
    }

    suspend fun getAudioMappings(ayahIds: List<Int>): List<AyahAudioMapEntity> {
        if (ayahIds.isEmpty()) return emptyList()
        return ayahIds.chunked(900).flatMap { chunk -> quranDao.getAudioMappings(chunk) }
    }

    suspend fun getPageContent(pageNumber: Int): PageContent {
        val words = quranDao.getWordsByPage(pageNumber)
        val ayahIdsFromWords = words.map { it.ayahId }.distinct()
        val ayahs = if (ayahIdsFromWords.isNotEmpty()) {
            getAyahsByIds(ayahIdsFromWords.toSet())
        } else {
            quranDao.getAyahsByPage(pageNumber)
        }
        val surahsById = quranDao.getAllSurahs().associateBy { it.id }
        val surahNames = ayahs.mapNotNull { surahsById[it.surahId]?.nameAr }.distinct()
        return PageContent(
            pageNumber = pageNumber,
            ayahs = ayahs,
            surahNames = surahNames,
            surahsById = surahsById,
            lines = words.groupBy { it.lineNumber }
        )
    }

    suspend fun getHifdhRangeContent(spec: HifdhRangeSpec): HifdhRangeContent {
        val allSurahsById = quranDao.getAllSurahs().associateBy { it.id }
        val rawWords: List<WordEntity> = when (spec) {
            is HifdhRangeSpec.PageRange -> {
                val start = minOf(spec.startPage, spec.endPage).coerceIn(1, 604)
                val end = maxOf(spec.startPage, spec.endPage).coerceIn(1, 604)
                quranDao.getWordsInPageRange(start, end)
            }
            is HifdhRangeSpec.AyahRange -> {
                val startAyah = quranDao.getAyahBySurahAndNumber(spec.startSurahId, spec.startAyahNumber)
                val endAyah = quranDao.getAyahBySurahAndNumber(spec.endSurahId, spec.endAyahNumber)
                if (startAyah != null && endAyah != null) {
                    val minId = minOf(startAyah.id, endAyah.id)
                    val maxId = maxOf(startAyah.id, endAyah.id)
                    quranDao.getWordsInAyahIdRange(minId, maxId)
                } else {
                    emptyList()
                }
            }
        }

        val maxWords = when (spec) {
            is HifdhRangeSpec.PageRange -> spec.maxWords
            is HifdhRangeSpec.AyahRange -> spec.maxWords
        }?.takeIf { it > 0 }

        val words = if (maxWords != null && rawWords.size > maxWords) {
            rawWords.take(maxWords)
        } else {
            rawWords
        }

        val ayahIds = words.map { it.ayahId }.distinct()
        val ayahs = getAyahsByIds(ayahIds.toSet())
        val ayahsById = ayahs.associateBy { it.id }
        val surahNames = ayahs.mapNotNull { allSurahsById[it.surahId]?.nameAr }.distinct()
        val startPage = words.minOfOrNull { it.pageNumber } ?: when (spec) {
            is HifdhRangeSpec.PageRange -> spec.startPage.coerceIn(1, 604)
            is HifdhRangeSpec.AyahRange -> allSurahsById[spec.startSurahId]?.startPage ?: 1
        }
        val endPage = words.maxOfOrNull { it.pageNumber } ?: startPage

        return HifdhRangeContent(
            spec = spec,
            words = words,
            ayahsById = ayahsById,
            surahsById = allSurahsById,
            surahNames = surahNames,
            startPage = startPage,
            endPage = endPage,
            ayahCount = ayahIds.size,
            wordCount = words.size
        )
    }
}

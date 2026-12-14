package com.warshhifdh.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuranDatabaseTest {

    private lateinit var database: QuranDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.databaseBuilder(
            context,
            QuranDatabase::class.java,
            "test_quran_warsh.db"
        )
            .createFromAsset("databases/quran_warsh.db")
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun readFullWarshDatabase114SurahsAndPages() = runBlocking {
        val dao = database.quranDao()
        val surahs = dao.getAllSurahs()
        assertEquals(114, surahs.size)
        assertEquals("الفَاتِحة", surahs.first().nameAr)
        assertEquals("النَّاس", surahs.last().nameAr)

        val pageOneAyahs = dao.getAyahsByPage(1)
        assertEquals(7, pageOneAyahs.size)

        val pageOneWords = dao.getWordsByPage(1)
        assertTrue("La page 1 doit contenir des mots", pageOneWords.isNotEmpty())
        assertEquals(1, pageOneWords.first().wordIndex)

        val page604Ayahs = dao.getAyahsByPage(604)
        assertTrue("La page 604 doit contenir les dernières sourates", page604Ayahs.isNotEmpty())

        val mappings = dao.getAudioMappings(listOf(pageOneAyahs.first().id))
        assertEquals(1, mappings.size)
        assertTrue("hosaryEndMs doit être > hosaryStartMs", mappings.first().hosaryEndMs > mappings.first().hosaryStartMs)
    }

    @Test
    fun rangeQueriesAndPage604MultiSurahBoundariesWork() = runBlocking {
        val dao = database.quranDao()
        // Al-Imran (surah 3), ayahs 1..5
        val startAyah = dao.getAyahBySurahAndNumber(3, 1)!!
        val endAyah = dao.getAyahBySurahAndNumber(3, 5)!!
        val rangeWords = dao.getWordsInAyahIdRange(startAyah.id, endAyah.id)
        assertTrue("Al-Imran 1..5 doit contenir plusieurs dizaines de mots", rangeWords.size > 20)
        assertEquals(5, rangeWords.map { it.ayahId }.distinct().size)

        // Page 604 : Al-Ikhlas (112), Al-Falaq (113), An-Nas (114)
        val page604Ayahs = dao.getAyahsByPage(604)
        val surahIds = page604Ayahs.map { it.surahId }.distinct()
        assertEquals(listOf(112, 113, 114), surahIds)
        val page604Words = dao.getWordsInPageRange(604, 604)
        val linesWithSurahStarts = page604Words
            .groupBy { it.lineNumber }
            .count { (_, lineWords) ->
                val first = lineWords.first()
                val ayah = page604Ayahs.first { it.id == first.ayahId }
                ayah.ayahNumber == 1 && first.wordIndex == 1
            }
        assertEquals(3, linesWithSurahStarts)
    }
}

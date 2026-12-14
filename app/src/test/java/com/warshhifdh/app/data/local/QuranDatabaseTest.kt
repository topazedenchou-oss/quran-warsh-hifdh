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
}

package com.warshhifdh.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.warshhifdh.app.data.local.dao.HifdhDao
import com.warshhifdh.app.data.local.dao.QuranDao
import com.warshhifdh.app.data.local.entity.AyahAudioMapEntity
import com.warshhifdh.app.data.local.entity.AyahEntity
import com.warshhifdh.app.data.local.entity.HifdhSessionEntity
import com.warshhifdh.app.data.local.entity.SurahEntity
import com.warshhifdh.app.data.local.entity.WordEntity

@Database(
    entities = [
        SurahEntity::class,
        AyahEntity::class,
        WordEntity::class,
        AyahAudioMapEntity::class,
        HifdhSessionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class QuranDatabase : RoomDatabase() {
    abstract fun quranDao(): QuranDao
    abstract fun hifdhDao(): HifdhDao
}

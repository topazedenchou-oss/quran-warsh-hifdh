package com.warshhifdh.app.di

import android.content.Context
import androidx.room.Room
import com.warshhifdh.app.data.local.QuranDatabase
import com.warshhifdh.app.data.local.dao.HifdhDao
import com.warshhifdh.app.data.local.dao.QuranDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideQuranDatabase(@ApplicationContext context: Context): QuranDatabase {
        return Room.databaseBuilder(
            context,
            QuranDatabase::class.java,
            "quran_warsh.db"
        )
            .createFromAsset("databases/quran_warsh.db")
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideQuranDao(database: QuranDatabase): QuranDao = database.quranDao()

    @Provides
    fun provideHifdhDao(database: QuranDatabase): HifdhDao = database.hifdhDao()
}

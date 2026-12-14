package com.warshhifdh.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "warsh_prefs")

enum class MushafThemeMode {
    LIGHT,
    SEPIA,
    OLED_DARK
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val LAST_PAGE = intPreferencesKey("last_page")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BOOKMARKED_AYAHS = stringSetPreferencesKey("bookmarked_ayahs")
    }

    val lastPage: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.LAST_PAGE] ?: 1).coerceIn(1, 604)
    }

    val themeMode: Flow<MushafThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: MushafThemeMode.SEPIA.name
        runCatching { MushafThemeMode.valueOf(raw) }.getOrDefault(MushafThemeMode.SEPIA)
    }

    val bookmarkedAyahIds: Flow<Set<Int>> = context.dataStore.data.map { prefs ->
        prefs[Keys.BOOKMARKED_AYAHS]?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
    }

    suspend fun setLastPage(pageNumber: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_PAGE] = pageNumber.coerceIn(1, 604)
        }
    }

    suspend fun setThemeMode(mode: MushafThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun toggleBookmark(ayahId: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.BOOKMARKED_AYAHS]?.toMutableSet() ?: mutableSetOf()
            val key = ayahId.toString()
            if (current.contains(key)) {
                current.remove(key)
            } else {
                current.add(key)
            }
            prefs[Keys.BOOKMARKED_AYAHS] = current
        }
    }
}

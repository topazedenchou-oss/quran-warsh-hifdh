package com.warshhifdh.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.warshhifdh.app.BuildConfig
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

enum class RecognitionEngineMode {
    OFFLINE_WHISPER,
    GEMINI_API,
    OPENROUTER_API
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val LAST_PAGE = intPreferencesKey("last_page")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BOOKMARKED_AYAHS = stringSetPreferencesKey("bookmarked_ayahs")
        val RECOGNITION_ENGINE_MODE = stringPreferencesKey("recognition_engine_mode")
        val CUSTOM_GEMINI_API_KEY = stringPreferencesKey("custom_gemini_api_key")
        val CUSTOM_OPENROUTER_API_KEY = stringPreferencesKey("custom_openrouter_api_key")
        val OPENROUTER_PAID_AUDIO_ENABLED = booleanPreferencesKey("openrouter_paid_audio_enabled")
        val TAJWID_COLORS_ENABLED = booleanPreferencesKey("tajwid_colors_enabled")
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

    // [LLM API COMMENTED - LOCAL ONLY] Toujours forcer le mode local Whisper
    val recognitionEngineMode: Flow<RecognitionEngineMode> = context.dataStore.data.map { _ ->
        RecognitionEngineMode.OFFLINE_WHISPER
        // val raw = prefs[Keys.RECOGNITION_ENGINE_MODE] ?: RecognitionEngineMode.OFFLINE_WHISPER.name
        // runCatching { RecognitionEngineMode.valueOf(raw) }
        //     .getOrDefault(RecognitionEngineMode.OFFLINE_WHISPER)
    }

    val effectiveGeminiApiKey: Flow<String> = context.dataStore.data.map { _ ->
        ""
        // val custom = prefs[Keys.CUSTOM_GEMINI_API_KEY]?.trim().orEmpty()
        // custom.ifBlank { BuildConfig.DEFAULT_GEMINI_API_KEY.trim() }
    }

    val effectiveOpenRouterApiKey: Flow<String> = context.dataStore.data.map { _ ->
        ""
        // val custom = prefs[Keys.CUSTOM_OPENROUTER_API_KEY]?.trim().orEmpty()
        // custom.ifBlank { BuildConfig.DEFAULT_OPENROUTER_API_KEY.trim() }
    }

    val openRouterPaidAudioEnabled: Flow<Boolean> = context.dataStore.data.map { _ ->
        false
        // prefs[Keys.OPENROUTER_PAID_AUDIO_ENABLED] ?: false
    }

    val tajwidColorsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.TAJWID_COLORS_ENABLED] ?: true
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

    suspend fun setRecognitionEngineMode(mode: RecognitionEngineMode) {
        // [LLM API COMMENTED - LOCAL ONLY]
        context.dataStore.edit { prefs ->
            prefs[Keys.RECOGNITION_ENGINE_MODE] = RecognitionEngineMode.OFFLINE_WHISPER.name
            // prefs[Keys.RECOGNITION_ENGINE_MODE] = mode.name
        }
    }

    suspend fun setCustomGeminiApiKey(apiKey: String) {
        context.dataStore.edit { prefs ->
            val trimmed = apiKey.trim()
            if (trimmed.isBlank()) {
                prefs.remove(Keys.CUSTOM_GEMINI_API_KEY)
            } else {
                prefs[Keys.CUSTOM_GEMINI_API_KEY] = trimmed
            }
        }
    }

    suspend fun setCustomOpenRouterApiKey(apiKey: String) {
        context.dataStore.edit { prefs ->
            val trimmed = apiKey.trim()
            if (trimmed.isBlank()) {
                prefs.remove(Keys.CUSTOM_OPENROUTER_API_KEY)
            } else {
                prefs[Keys.CUSTOM_OPENROUTER_API_KEY] = trimmed
            }
        }
    }

    suspend fun setOpenRouterPaidAudioEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.OPENROUTER_PAID_AUDIO_ENABLED] = enabled
        }
    }

    suspend fun setTajwidColorsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TAJWID_COLORS_ENABLED] = enabled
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

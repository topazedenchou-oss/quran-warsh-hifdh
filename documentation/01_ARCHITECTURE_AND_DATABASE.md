# Architecture & Base de Données Room (`quran_warsh.db`)

## 1. Stack Technique & Dépendances
- **Langage / UI** : Kotlin `2.0.20`, Jetpack Compose (BOM `2024.09.03`, Material 3), `activity-compose` `1.9.2`.
- **DI / Annotation Processing** : Hilt `2.52` via **KSP** (`2.0.20-1.0.25`) — ne pas rebasculer sur `kapt`.
- **BuildConfig & Clés locales** : `buildFeatures.buildConfig = true` dans `app/build.gradle.kts` lit `GEMINI_API_KEY` et `OPENROUTER_API_KEY` depuis `local.properties` (avec repli `""` si absent en CI).
- **Base locale** : Room `2.6.1` pré-remplie par `.createFromAsset("databases/quran_warsh.db")` (`version = 2`, avec `.fallbackToDestructiveMigration()`).
- **Préférences (`UserPreferencesRepository`)** : DataStore Preferences `1.1.1` stockant :
  - `last_page` (`1..604`), `theme_mode` (`LIGHT`, `SEPIA`, `OLED_DARK`), `bookmarked_ayahs`
  - `recognition_engine_mode` (`OFFLINE_WHISPER`, `GEMINI_API`, `OPENROUTER_API`)
  - `custom_gemini_api_key`, `custom_openrouter_api_key` (prioritaires sur `BuildConfig`)
  - `tajwid_colors_enabled` (`true` par défaut)
- **Audio** : AndroidX Media3 `1.4.1` (`media3-exoplayer`, `media3-session`).
- **Appels Cloud** : `java.net.HttpURLConnection` + `org.json` + encodeur Base64 Kotlin pur (aucune dépendance réseau externe lourde).
- **Tests JVM** : JUnit 4 + Robolectric `4.13` (`testOptions.unitTests.isIncludeAndroidResources = true` activé dans `app/build.gradle.kts`).

---

## 2. Schéma SQLite / Room Exact (`QuranEntities.kt`)

> **Règle critique :** Tout changement de colonne ou d'index dans `QuranEntities.kt` doit être reproduit à l'identique dans `scripts/build_warsh_db.py`, et la `version` de `QuranDatabase` doit être incrémentée.

### Table `surahs` (`SurahEntity`)
| Colonne | Type SQLite / Kotlin | Contraintes |
| :--- | :--- | :--- |
| `id` | `INTEGER` / `Int` | `PRIMARY KEY NOT NULL` (1..114) |
| `nameAr` | `TEXT` / `String` | `NOT NULL` |
| `nameFr` | `TEXT` / `String` | `NOT NULL` |
| `ayahCountWarsh` | `INTEGER` / `Int` | `NOT NULL` |
| `startPage` | `INTEGER` / `Int` | `NOT NULL` (1..604) |

### Table `ayahs` (`AyahEntity`)
| Colonne | Type SQLite / Kotlin | Contraintes |
| :--- | :--- | :--- |
| `id` | `INTEGER` / `Int` | `PRIMARY KEY NOT NULL` (1..6214) |
| `surahId` | `INTEGER` / `Int` | `NOT NULL` |
| `ayahNumber` | `INTEGER` / `Int` | `NOT NULL` |
| `pageNumber` | `INTEGER` / `Int` | `NOT NULL` (page de début du verset) |
| `hizb` | `INTEGER` / `Int` | `NOT NULL` (1..60) |
| `thumn` | `INTEGER` / `Int` | `NOT NULL` (1..8) |

### Table `words` (`WordEntity`)
- **Index obligatoires** (noms exacts attendus par Room) :
  - `index_words_pageNumber_lineNumber` sur `(pageNumber, lineNumber)`
  - `index_words_ayahId` sur `(ayahId)`

| Colonne | Type SQLite / Kotlin | Contraintes |
| :--- | :--- | :--- |
| `id` | `INTEGER` / `Int` | `PRIMARY KEY NOT NULL` |
| `ayahId` | `INTEGER` / `Int` | `NOT NULL` |
| `pageNumber` | `INTEGER` / `Int` | `NOT NULL` |
| `lineNumber` | `INTEGER` / `Int` | `NOT NULL` (1..15) |
| `wordIndex` | `INTEGER` / `Int` | `NOT NULL` (**strictement `1..N` par verset**, jamais remis à 1 par ligne) |
| `textWarsh` | `TEXT` / `String` | `NOT NULL` (texte Warsh original sans le numéro final `\u0660-\u0669`) |
| `textNormalized` | `TEXT` / `String` | `NOT NULL` (normalisé via `normalize_warsh`) |

### Table `ayah_audio_map` (`AyahAudioMapEntity`)
| Colonne | Type SQLite / Kotlin | Contraintes |
| :--- | :--- | :--- |
| `warshAyahId` | `INTEGER` / `Int` | `PRIMARY KEY NOT NULL` |
| `mp3FileCode` | `TEXT` / `String` | `NOT NULL` (code `SSSAAA` pour EveryAyah ; sourate 1 décalée de +1 pour la Basmala) |
| `sequenceOrder` | `INTEGER` / `Int` | `NOT NULL` |
| `hosaryStartMs` | `INTEGER` / `Long` | `NOT NULL` (milliseconde de début dans `mp3quran.net` `read=120`) |
| `hosaryEndMs` | `INTEGER` / `Long` | `NOT NULL` (milliseconde de fin) |

### Table `hifdh_sessions` (`HifdhSessionEntity`)
| Colonne | Type SQLite / Kotlin | Contraintes |
| :--- | :--- | :--- |
| `id` | `INTEGER` / `Long` | `PRIMARY KEY AUTOINCREMENT NOT NULL` |
| `targetType` | `TEXT` / `String` | `NOT NULL` (`"PAGE"`, `"RANGE"`, `"SURAH"`, `"THUMN"`) |
| `targetId` | `INTEGER` / `Int` | `NOT NULL` |
| `accuracyPct` | `REAL` / `Float` | `NOT NULL` |
| `missedWordIds` | `TEXT` / `String` | `NOT NULL` (IDs séparés par `,`) |
| `timestamp` | `INTEGER` / `Long` | `NOT NULL` |

---

## 3. Requêtes de Plages & Couverture de Tests
- **`QuranDao` & `QuranRepository`** :
  - `getAyahBySurahAndNumber`, `getAyahsBySurah`, `getAyahsInIdRange`, `getWordsInAyahIdRange`, `getWordsInPageRange` (avec découpage `chunked(900)` sur `IN (:ayahIds)` pour ne jamais dépasser la limite SQLite de 999 paramètres sur les grandes sourates).
  - `getHifdhRangeContent(spec: HifdhRangeSpec)` résout `PageRange` ou `AyahRange` avec plafond optionnel `maxWords`.
  - `getPageContent(pageNumber)` inclut `surahsById` et résout les `ayahs` à partir des mots de la page pour couvrir les versets à cheval entre deux pages.
- **Suite de tests unitaire actuelle (19 tests)** :
  - `QuranDatabaseTest` (2 tests) : 114 sourates, pages 1 et 604, timings Al-Hosary, plages Al-Imran et 3 départs de sourate sur la page 604.
  - `WordMatcherTest` (9 tests) : normalisation Warsh, Ibdal, Naql, alignement en bande (> 200 mots), seuils de précision `60%` vs `90%`.
  - `GeminiSpeechClientTest` (4 tests) : encodage WAV/Base64, parsing JSON (blocs markdown + récitation partielle).
  - `OpenRouterSpeechClientTest` (2 tests) : schéma `input_audio` WAV et extraction de réponse.
  - `WarshTajwidHighlighterTest` (2 tests) : conservation exacte du texte Warsh, détection des règles et mode désactivé.

# Architecture & Base de Données Room (`quran_warsh.db`)

## 1. Stack Technique & Dépendances
- **Langage / UI** : Kotlin `2.0.20`, Jetpack Compose (BOM `2024.09.03`, Material 3), `activity-compose` `1.9.2`.
- **DI / Annotation Processing** : Hilt `2.52` via **KSP** (`2.0.20-1.0.25`) — ne pas rebasculer sur `kapt`.
- **Base locale** : Room `2.6.1` pré-remplie par `.createFromAsset("databases/quran_warsh.db")` (`version = 2`, avec `.fallbackToDestructiveMigration()`).
- **Préférences** : DataStore Preferences `1.1.1` (`UserPreferencesRepository`).
- **Audio** : AndroidX Media3 `1.4.1` (`media3-exoplayer`, `media3-session`).
- **Tests JVM** : JUnit 4 + Robolectric `4.13` (`testOptions.unitTests.isIncludeAndroidResources = true` activé dans `app/build.gradle.kts` pour tester Room `createFromAsset` sans émulateur).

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
| `targetType` | `TEXT` / `String` | `NOT NULL` (`"PAGE"`, `"SURAH"`, `"THUMN"`) |
| `targetId` | `INTEGER` / `Int` | `NOT NULL` |
| `accuracyPct` | `REAL` / `Float` | `NOT NULL` |
| `missedWordIds` | `TEXT` / `String` | `NOT NULL` (IDs séparés par `,`) |
| `timestamp` | `INTEGER` / `Long` | `NOT NULL` |

---

## 3. Pipeline de Génération (`scripts/build_warsh_db.py`)
1. **Source texte Warsh** : `scripts/cache/warshData_v10.json` (KFGQPC, 6 214 versets).
   - Certains versets longs ont un champ `page` sous forme de plage (ex. `'85-86'`). `parse_page_range()` répartit leurs mots entre `(page_start, line_start..15)` et `(page_end, 1..line_end)`.
   - Le numéro de verset en fin de `aya_text` (`\xa0١`) est supprimé par `clean_ayah_text()`, car l'UI affiche `﴿١﴾` dynamiquement.
2. **Source timings Al-Hosary Warsh** : `scripts/cache/hosary_timings.json` (téléchargé automatiquement depuis `https://www.mp3quran.net/api/v3/ayat_timing?surah=<S>&read=120` pour les 114 sourates).
   - Tous les **6 214 versets** possèdent des bornes exactes `[hosaryStartMs, hosaryEndMs]`.
3. **Vérification automatique** : `QuranDatabaseTest.kt` contrôle les 114 sourates, les versets de la page 1 et de la page 604, ainsi que `hosaryEndMs > hosaryStartMs`.

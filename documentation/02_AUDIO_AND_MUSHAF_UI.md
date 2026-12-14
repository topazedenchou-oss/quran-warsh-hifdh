# Interface Mushaf RTL & Module Audio Media3

## 1. Interface Mushaf (`ui/mushaf/`, `ui/navigation/`, `ui/theme/`)

### Thèmes & Police Warsh (`Theme.kt`)
- **3 thèmes** persistés dans DataStore (`UserPreferencesRepository`) :
  - `LIGHT` (**نهاري**)
  - `SEPIA` (**ورقي**, thème par défaut)
  - `OLED_DARK` (**ليلي OLED**, fond `#000000`)
- **Police Warsh** : chargée depuis `app/src/main/assets/fonts/uthmanic_warsh_v21.ttf` (`KFGQPC warsh.10.ttf`) avec repli sécurisé sur `FontFamily.Serif` si absente.
- **RTL global** : `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)` enveloppe toute l'application.

### Pagination & Rendu (`MushafScreen.kt`, `MushafViewModel.kt`)
- `HorizontalPager` sur **604 pages** (index `0..603` ↔ page `1..604`), avec préchargement des pages adjacentes (`page - 1`, `page + 1`) et sauvegarde automatique de la dernière page consultée.
- Rendu ligne par ligne (`lineNumber` 1..15) regroupé par segment de verset (`ayahId`) avec numéro arabe-indien `﴿١﴾` en fin de verset.
- **Surlignage en temps réel** :
  - Verset en cours de lecture audio : fond **vert** (`Color(0xFF2E7D32).copy(alpha = 0.28f)`).
  - Verset en favori (`bookmarkedAyahIds`) : fond `primaryContainer`.
- **Index (`IndexSheet.kt`)** : `ModalBottomSheet` à 4 onglets en arabe : **السور**, **الصفحات**, **الأحزاب والأثمان**, **المفضلة**.
- **Menu contextuel (`AyahActionSheet.kt`)** : appui long sur n'importe quel verset → **استماع**, **حفظ العلامة / إزالة العلامة**, **اختبار الحفظ**.

---

## 2. Module Audio Media3 (`audio/`)

### Service & Cache (`QuranAudioService.kt`, `AudioCacheProvider.kt`)
- `QuranAudioService` hérite de `MediaSessionService` (`android:foregroundServiceType="mediaPlayback"` dans `AndroidManifest.xml`), permettant la lecture écran éteint et les contrôles sur l'écran de verrouillage.
- `AudioCacheProvider` configure un `SimpleCache` ExoPlayer plafonné à **150 Mo** dans `cacheDir/quran_audio_cache`.

### Récitateurs & Découpage par Verset (`WarshReciter.kt`, `AudioPlayerManager.kt`)
1. **محمود خليل الحصري (ورش)** *(défaut, `hasAyahTimings = true`)* :
   - Serveur : `https://cdn.mp3quran.net/audio/mahmoud-husary/r3/` (`001.mp3`..`114.mp3`).
   - Chaque verset est découpé à la volée via `MediaItem.ClippingConfiguration` (`hosaryStartMs..hosaryEndMs` lus depuis `ayah_audio_map`).
   - **Avantage majeur** : même sur Al-Baqarah (sourate 2), ExoPlayer ne télécharge par HTTP Range que la plage des versets de la page affichée — jamais un fichier de 2 heures — tout en gardant un surlignage vert précis verset par verset.
2. **إبراهيم الدوسري (ورش)** (`hasAyahTimings = false`) :
   - Serveur : `https://everyayah.com/data/warsh/warsh_ibrahim_aldosary_128kbps/` (`SSSAAA.mp3`).
3. **عبد الباسط عبد الصمد (ورش)** (`hasAyahTimings = false`) :
   - Serveur : `https://everyayah.com/data/warsh/warsh_Abdul_Basit_128kbps/` (`SSSAAA.mp3`).

### Fonctions avancées (`AudioPlayerManager.kt`, `AudioPlayerBar.kt`)
- Répétition par verset (`1x`, `3x`, `5x`), boucle de plage `أ ← ب` (`setLoopStart` / `setLoopEnd`), vitesse (`0.75x`, `1.0x`, `1.25x`, `1.5x`).
- Méthode dédiée **`playHosaryAyahCorrection(ayahId)`** : appelée depuis l'écran Hifdh pour faire écouter uniquement le verset erroné récité par Cheikh Al-Hosary.

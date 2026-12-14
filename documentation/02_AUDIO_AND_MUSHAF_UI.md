# Interface Mushaf RTL, Tajwid Warsh & Module Audio Media3

## 1. Interface Mushaf (`ui/mushaf/`, `ui/navigation/`, `ui/theme/`, `ui/components/`)

### Thèmes & Police Warsh (`Theme.kt`)
- **3 thèmes** persistés dans DataStore (`UserPreferencesRepository`) :
  - `LIGHT` (**نهاري**)
  - `SEPIA` (**ورقي**, thème par défaut)
  - `OLED_DARK` (**ليلي OLED**, fond `#000000`)
- **Police Warsh** : chargée depuis `app/src/main/assets/fonts/uthmanic_warsh_v21.ttf` (`KFGQPC warsh.10.ttf`) avec repli sécurisé sur `FontFamily.Serif` si absente.
- **RTL global** : `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)` enveloppe toute l'application.

### Pagination, Séparation des Sourates & Rendu (`MushafScreen.kt`, `SurahHeaderBanner.kt`)
- `HorizontalPager` sur **604 pages** (index `0..603` ↔ page `1..604`), avec préchargement des pages adjacentes (`page - 1`, `page + 1`) et sauvegarde automatique de la dernière page consultée.
- **Séparation visuelle entre sourates (`SurahHeaderBanner.kt`)** :
  - Avant toute ligne commençant une sourate (`ayah.ayahNumber == 1 && firstWord.wordIndex == 1`), affiche un bandeau décoratif RTL encadré de deux croissants islamiques vectoriels (**`IslamicHilalIcon`** tracés au `Canvas` aux couleurs du thème) indiquant `سورة ...` + nombre d'ayat.
  - Affiche en dessous la Basmala Warsh exacte (`بِسْمِ اِ۬للَّهِ اِ۬لرَّحْمَٰنِ اِ۬لرَّحِيمِ`), sauf pour la sourate 9 (`التوبَة`).
  - Essentiel notamment sur les pages multi-sourates comme la **page 604** (`الإخلاص`, `الفلق`, `الناس`).
- Rendu ligne par ligne (`lineNumber` 1..15) regroupé par segment de verset (`ayahId`) avec numéro arabe-indien `﴿١﴾` en fin de verset.
- **Surlignage en temps réel** :
  - Verset en cours de lecture audio : fond **vert** (`Color(0xFF2E7D32).copy(alpha = 0.28f)`).
  - Verset en favori (`bookmarkedAyahIds`) : fond `primaryContainer`.
- **Index (`IndexSheet.kt`)** : `ModalBottomSheet` à 4 onglets en arabe : **السور**, **الصفحات**, **الأحزاب والأثمان**, **المفضلة**.
- **Menu contextuel (`AyahActionSheet.kt`)** : appui long sur n'importe quel verset → **استماع**, **حفظ العلامة / إزالة العلامة**, **اختبار الحفظ**.

---

## 2. Coloration Tajwid selon Warsh 'an Nafi' (`WarshTajwidHighlighter.kt`, `TajwidLegendDialog.kt`)
- Activée par défaut (`tajwidColorsEnabled = true`), activable/désactivable avec légende complète (**ألوان التجويد (رواية ورش)**) dans le menu **المظهر** du Mushaf.
- **Règle technique critique :** chaque lettre arabe de base est regroupée avec **tous ses diacritiques suivants** dans un même `SpanStyle` afin de ne jamais casser la ligature cursive HarfBuzz de `uthmanic_warsh_v21.ttf`.
- **Règles colorées (adaptées thèmes clair & OLED sombre)** :
  1. **المدود (Madd)** (`\u0653` `ٓ`, `\u06E5` `ۥ`, `\u06E6` `ۦ`, `\u06E7` `ۧ`) → **Rouge**
  2. **الغنة والإدغام والإخفاء والإقلاب** (`نّ`/`مّ`, `\u06E2` `ۢ`, `نْ`/Tanwin `ً ٌ ٍ ٞ` avant `ي ن م و` ou lettres d'Ikhfa, `مْ` avant `م`/`ب`) → **Vert**
  3. **القلقلة** (`ق ط ب ج د` avec Sukun `\u0652`) → **Bleu**
  4. **التقليل والإمالة والتسهيل (ورش)** (`\u06EA` `۪` et `\u06EC` `۬` sur lettres autres que همزة الوصل) → **Violet**
  5. **الحروف الساكنة غير المنطوقة** (`\u06DF` `۟`) → **Gris atténué**
  6. **علامات الوقف والسجدة** (`\u06D6`–`\u06DC`, `\u06E9` `۩`, `ے`) → **Or / Ambre**

---

## 3. Module Audio Media3 (`audio/`, `AudioPlayerBar.kt`)

### Service & Cache (`QuranAudioService.kt`, `AudioCacheProvider.kt`)
- `QuranAudioService` hérite de `MediaSessionService` (`android:foregroundServiceType="mediaPlayback"` dans `AndroidManifest.xml`), permettant la lecture écran éteint et les contrôles sur l'écran de verrouillage.
- `AudioCacheProvider` configure un `SimpleCache` ExoPlayer plafonné à **150 Mo** dans `cacheDir/quran_audio_cache`.

### Récitateurs & Découpage par Verset (`WarshReciter.kt`, `AudioPlayerManager.kt`)
1. **محمود خليل الحصري (ورش)** *(défaut, `hasAyahTimings = true`)* :
   - Serveur : `https://cdn.mp3quran.net/audio/mahmoud-husary/r3/` (`001.mp3`..`114.mp3`).
   - Chaque verset est découpé à la volée via `MediaItem.ClippingConfiguration` (`hosaryStartMs..hosaryEndMs` lus depuis `ayah_audio_map`).
2. **إبراهيم الدوسري (ورش)** (`hasAyahTimings = false`) : `everyayah.com` (`SSSAAA.mp3`).
3. **عبد الباسط عبد الصمد (ورش)** (`hasAyahTimings = false`) : `everyayah.com` (`SSSAAA.mp3`).

### Fonctions avancées & Contrôles (`AudioPlayerManager.kt`, `AudioPlayerBar.kt`)
- **Contrôles Pause / Continuer / Stop** : `togglePlayPause()` et `stopPlayback()` (bouton **إيقاف** dans `AudioPlayerBar`), utilisés en mode Lecture **et** en mode Hifdh (écoute de versets sélectionnés).
- Répétition par verset (`1x`, `3x`, `5x`), boucle de plage `أ ← ب`, vitesse (`0.75x`, `1.0x`, `1.25x`, `1.5x`).
- Méthode dédiée **`playHosaryAyahCorrection(ayahId)`** pour écouter uniquement le verset erroné depuis l'écran Hifdh.

# Plan d'Implémentation — Application Android Quran Warsh Hifdh (Offline-First)

> **Instructions pour l'Agent IA (Vibe Coding / Antigravity) :**
> Tu es un développeur Android Senior (Kotlin, Jetpack Compose, NDK/C++, Media3).
> Utilise ce document comme source de vérité unique. Exécute le projet **phase par phase**, sans sauter d'étapes. À la fin de chaque phase, vérifie que le projet compile (`./gradlew assembleDebug`) avant de passer à la suivante.

---

## 1. Vision & Contraintes Strictes

* **Cible :** Application Android native (APK) de lecture et de mémorisation (Hifdh) du Coran, inspirée de l'expérience utilisateur épurée d'**EsSiraj**.
* **Riwayah exclusive :** **Warsh 'an Nafi'** uniquement (604 pages, numérotation Madani de 6 214 versets, découpage par Sourate, Page, Hizb et Thumn).
* **Architecture Offline-First :**
  * **100% Hors-ligne :** Texte du Coran, police Warsh, affichage Mushaf, logique Hifdh, reconnaissance vocale IA (`whisper.cpp`), historique et progression.
  * **En ligne uniquement :** Streaming audio MP3 des récitateurs Warsh (avec cache disque local via ExoPlayer).
* **Poids cible de l'APK (`arm64-v8a`) :** ~75–85 Mo.

---

## 2. Stack Technique

| Composant | Technologie imposée |
| :--- | :--- |
| **Langage & UI** | Kotlin, Jetpack Compose (Material 3), support RTL natif |
| **Architecture** | MVVM + Clean Architecture légère + Kotlin Coroutines / StateFlow |
| **Injection de dépendances** | Hilt (Dagger) |
| **Base de données locale** | Android Room (`createFromAsset("databases/quran_warsh.db")`) |
| **Typographie** | Police locale `res/font/uthmanic_warsh_v21.ttf` |
| **IA Vocale Offline** | `whisper.cpp` (Android NDK / CMake) + modèle quantifié `ggml-base-quran-q5_0.bin` |
| **Capture Audio** | `AudioRecord` (PCM 16 kHz, Mono, 16-bit) + détection de voix (VAD / RMS) |
| **Lecteur Audio Online** | AndroidX Media3 (ExoPlayer) + `MediaSessionService` + `SimpleCache` |

---

## 3. Structure du Projet Android

```text
app/
├── src/main/
│   ├── assets/
│   │   ├── databases/quran_warsh.db          # BDD SQLite pré-remplie (Warsh word-by-word)
│   │   └── models/ggml-base-quran-q5_0.bin   # Modèle Whisper quantifié
│   ├── cpp/
│   │   ├── CMakeLists.txt                    # Build NDK pour whisper.cpp
│   │   ├── whisper_jni.cpp                   # Bridge JNI Kotlin <-> whisper.cpp
│   │   └── whisper.cpp/                      # Submodule ou sources whisper.cpp
│   ├── res/font/
│   │   └── uthmanic_warsh_v21.ttf            # Police Mushaf Warsh
│   └── java/com/warshhifdh/app/
│       ├── data/
│       │   ├── local/                        # Room DB, DAOs, Entities
│       │   └── repository/                   # QuranRepository, HifdhRepository
│       ├── domain/
│       │   ├── matching/                     # ArabicWarshNormalizer, WordMatcher (Levenshtein)
│       │   └── model/                        # Modèles métier (WordState, HifdhMode, etc.)
│       ├── audio/                            # MediaSessionService, ExoPlayerManager, Cache
│       ├── speech/                           # AudioRecorder, WhisperEngine, VoicePipeline
│       └── ui/
│           ├── theme/                        # Thèmes Clair, Crème/Sépia, Nuit OLED
│           ├── mushaf/                       # Écran Lecture 604 pages RTL
│           ├── hifdh/                        # Écran Page Vide + Contrôles Micro
│           ├── navigation/                   # Index Sourates, Pages, Hizb, Thumn
│           └── components/                   # Barre Audio, Dialogs, BottomSheets
```

---

## 4. Schéma de Base de Données (Room)

Implémenter les 5 entités suivantes correspondant exactement à `quran_warsh.db` :

1. **`SurahEntity`** (`surahs`) :
   `id: Int`, `nameAr: String`, `nameFr: String`, `ayahCountWarsh: Int`, `startPage: Int`
2. **`AyahEntity`** (`ayahs`) :
   `id: Int`, `surahId: Int`, `ayahNumber: Int`, `pageNumber: Int`, `hizb: Int`, `thumn: Int`
3. **`WordEntity`** (`words`) :
   `id: Int`, `ayahId: Int`, `pageNumber: Int`, `lineNumber: Int`, `wordIndex: Int`, `textWarsh: String`, `textNormalized: String`
   *Index obligatoires : `(pageNumber, lineNumber)` et `(ayahId)`.*
4. **`AyahAudioMapEntity`** (`ayah_audio_map`) :
   `warshAyahId: Int`, `mp3FileCode: String`, `sequenceOrder: Int`
   *(Permet de gérer la différence entre les 6 214 versets Warsh et les MP3 découpés en 6 236 versets).*
5. **`HifdhSessionEntity`** (`hifdh_sessions`) :
   `id: Long`, `targetType: String` (PAGE / SURAH / THUMN), `targetId: Int`, `accuracyPct: Float`, `missedWordIds: String`, `timestamp: Long`

---

## 5. Spécifications Techniques Clés

### A. Module Lecture (Mushaf Warsh)
* `HorizontalPager` configuré en **RTL** (`LayoutDirection.Rtl`) sur 604 pages.
* Rendu ligne par ligne (`lineNumber` 1 à 15) avec `uthmanic_warsh_v21.ttf`.
* Sauvegarde automatique de la dernière page consultée (`DataStore`).
* Appui long sur un verset : BottomSheet avec *Écouter*, *Marque-page*, *Tester en Hifdh*.

### B. Module Hifdh (Page Vide & Révélation Vocale)
* **États d'un mot (`WordState`) :** `HIDDEN`, `CORRECT`, `ERROR`, `HINT`.
* **Préservation de la mémoire visuelle :** Un mot `HIDDEN` doit conserver sa largeur/hauteur exacte sur la ligne (`Color.Transparent` + léger soulignement gris optionnel) afin que la mise en page ne bouge jamais lors de la révélation.
* **3 Modes d'affichage :**
  1. `EMPTY_PAGE` : Tous les mots sont `HIDDEN`.
  2. `FIRST_WORDS` : Seul le 1er mot de chaque verset est visible.
  3. `FILL_BLANKS` : 1 mot sur 2 ou 3 masqué aléatoirement.
* **Normalisation & Tolérance Warsh (`ArabicWarshNormalizer`) :**
  * Supprimer les Harakat, Shadda et signes propres à Warsh (points d'Imalah/Tashil `\u06EC`, `\u06E9`, etc.).
  * Unifier les Alif (`أ إ آ ٱ` -> `ا`), `ة` -> `ه`, `ى` -> `ي`.
  * Gérer les équivalences phonétiques Warsh (Ibdal `يومنون` ≈ `يؤمنون`, Naql `قد افلح` ≈ `قدفلح`).
* **Algorithme de Matching (`WordMatcher`) :**
  * Distance de Levenshtein normalisée (seuil de validation : **>= 75%**).
  * Fenêtre glissante (`currentIndex` à `currentIndex + 2`) : si l'utilisateur saute un mot, le mot sauté passe en `ERROR` (rouge + `VibrationEffect` court) et le curseur avance sans bloquer.
  * **Bouton Indice (Œil) :** Révèle le mot à `currentIndex` en orange (`HINT`).

### C. Module Audio (En ligne + Cache)
* `MediaSessionService` avec Media3 ExoPlayer pour la lecture en arrière-plan et les contrôles sur l'écran de verrouillage.
* Construction dynamique de la playlist via `ayah_audio_map` + URL de base du récitateur Warsh sélectionné (ex. Yassin Al-Jazaery, Ibrahim Al-Dosary).
* Fonctions : Surlignage du verset actif sur la page Mushaf, répétition par verset (`1x`, `3x`, `5x`), boucle de plage `A → B`, vitesse (`0.75x` à `1.5x`), et `SimpleCache` (max 150 Mo).

---

## 6. Plan d'Exécution par Phases (Checklist Agent)

### Phase 1 : Script Data (PC) & Initialisation du Projet
- [ ] Créer un script Python `scripts/build_warsh_db.py` pour générer `quran_warsh.db` (avec schéma Room exact, index et normalisation Warsh) + un fichier mock léger pour les tests immédiats si le dataset complet n'est pas encore téléchargé.
- [ ] Initialiser le projet Android (Gradle Kotlin DSL, Jetpack Compose, Hilt, Room, Media3, DataStore).
- [ ] Implémenter les Entités, DAOs et `QuranDatabase` avec `.createFromAsset()`.
- [ ] **Validation :** Build réussi + test unitaire vérifiant la lecture d'une page depuis Room.

### Phase 2 : Interface Mushaf Warsh & Navigation
- [ ] Configurer les 3 thèmes (Clair, Crème, Nuit OLED) et charger `uthmanic_warsh_v21.ttf`.
- [ ] Créer `MushafScreen` (`HorizontalPager` RTL, rendu ligne par ligne).
- [ ] Créer `NavigationDrawer` / écran d'index avec onglets : **Sourates**, **Pages**, **Hizb / Thumn**, **Signets**.
- [ ] Implémenter le menu contextuel (appui long sur verset).
- [ ] **Validation :** Navigation fluide entre les 604 pages en mode avion.

### Phase 3 : Module Audio En Ligne (Media3)
- [ ] Configurer `QuranAudioService` (`MediaSessionService`) et `SimpleCache`.
- [ ] Implémenter `AudioPlayerBar` (Play/Pause, sélecteur de récitateur Warsh, vitesse, répétition par verset, boucle A→B).
- [ ] Connecter l'état de lecture ExoPlayer au `MushafViewModel` pour surligner le verset actif en temps réel.
- [ ] **Validation :** Lecture continue écran éteint + boucle A→B fonctionnelle.

### Phase 4 : Moteur IA Vocal Offline (`whisper.cpp` + Matching)
- [ ] Intégrer `whisper.cpp` dans `app/src/main/cpp/` avec `CMakeLists.txt` (ABI `arm64-v8a`).
- [ ] Créer `whisper_jni.cpp` exposant `initContext(modelPath)` et `transcribe(pcmFloatArray)`.
- [ ] Implémenter `AudioRecorder` (PCM 16 kHz) avec filtrage de silence (VAD/RMS) et fenêtres glissantes de 2–3s.
- [ ] Implémenter `ArabicWarshNormalizer` et `WordMatcher` (Levenshtein + fenêtre glissante).
- [ ] **Validation :** Tests unitaires complets sur `ArabicWarshNormalizer` et `WordMatcher` (cas normaux, mots sautés, Ibdal, Naql).

### Phase 5 : Écran Hifdh (Page Vide) & Finition
- [ ] Créer `HifdhScreen` réutilisant le moteur de rendu de page Mushaf avec gestion des `WordState` (`HIDDEN`, `CORRECT`, `ERROR`, `HINT`).
- [ ] Ajouter le sélecteur de mode (`EMPTY_PAGE`, `FIRST_WORDS`, `FILL_BLANKS`), le bouton Micro, le bouton Indice (Œil) et le retour haptique sur erreur.
- [ ] Créer `SessionSummaryDialog` (taux de réussite, liste des mots ratés) et sauvegarder dans `HifdhSessionEntity`.
- [ ] Configurer ProGuard / R8 et générer l'APK release signé.
- [ ] **Validation :** Test complet en mode avion (Lecture + Hifdh vocal sur *Al-Fatihah* et *Al-Mulk*).
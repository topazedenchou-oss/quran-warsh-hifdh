# Moteur Vocal `whisper.cpp` & Module Hifdh

## 1. Couche Native NDK / CMake (`app/src/main/cpp/`)
- **Sources** : `whisper.cpp` v1.7.3 compilé statiquement dans `libwhisper_jni.so` (`arm64-v8a`, `c++_shared`, `WHISPER_BUILD_TESTS=OFF`, `WHISPER_BUILD_EXAMPLES=OFF`, `GGML_OPENMP=OFF`).
- **Modèle embarqué** : `app/src/main/assets/models/ggml-whisper-base-ar-quran-q8_0.bin` (77,98 Mo), copié vers `filesDir` lors de la première initialisation (`WhisperEngine.resolveModelFile()`).
- **Bridge JNI (`whisper_jni.cpp`)** :
  - `initContextNative(modelPath)` → initialise `whisper_context` (CPU).
  - `transcribeNative(contextPtr, pcmFloatArray)` :
    - `n_threads = min(6, max(2, hardware_concurrency - 1))`
    - `language = "ar"`, `translate = false`, `no_context = false`, `single_segment = false`, `no_timestamps = true`, `suppress_blank = true`, `greedy.best_of = 1`
    - `initial_prompt = "بسم الله الرحمن الرحيم"`
    - **Accélération temps réel (`audio_ctx` dynamique)** : pour tout extrait `< 25 s`, `wparams.audio_ctx = min(1500, max(128, (durationSec * 50) + 64))`, évitant d'encoder 30 s vides pour un extrait de 3,5 s.
  - `freeContextNative(contextPtr)` → libère le contexte.

### Sécurité Multi-Thread (`WhisperEngine.kt`)
- Un `Mutex` protège `ensureInitialized()`, `transcribe()` et `releaseSafely()`.
- Le modèle est pré-chargé en arrière-plan dès `HifdhViewModel.loadPage()`, reste en RAM pendant les pauses, et n'est libéré que dans `onCleared()`.

---

## 2. Enregistrement Hybride & Réécoute (`AudioRecorder.kt`, `VoicePipeline.kt`, `TasmiiPlayer.kt`)
- **`AudioRecorder.recordToWavWithLiveWindows()`** :
  1. Enregistre en continu en PCM 16 kHz Mono 16-bit dans `filesDir/tasmii_last.wav`.
  2. Supporte le mode `append = true` pour **إيقاف / استئناف** : reprend l'écriture à la fin exacte du WAV existant et continue le chronomètre (ex. `01:15` → `01:16`).
  3. Émet simultanément des fenêtres glissantes de **3,5 s** (recouvrement `0,5 s`, filtre RMS `>= 0.009f`) avec leurs bornes temporelles `(startMs, endMs)`.
- **`TasmiiPlayer.kt`** :
  - `togglePlay(file)` : lecture/pause de l'enregistrement complet de l'utilisateur (**استماع لتسجيلي**).
  - `playSegment(file, startMs, endMs)` : lecture ciblée de la portion d'audio correspondant au verset erroné (arrêt automatique à `endMs`).

---

## 3. Normalisation & Matching Warsh (`domain/matching/`)

### `ArabicWarshNormalizer.kt`
- Supprime les Harakat, Shadda, Tatweel et marques Uthmanic/Warsh (`\u0610-\u061A`, `\u064B-\u065F`, `\u0670`, `\u06D6-\u06ED`, `\u0640`).
- Unifie `أ إ آ ٱ` → `ا`, `ة` → `ه`, `ى` → `ي`, `ؤ` → `و`, `ئ` → `ي` (couvre l'Ibdal Warsh ex. `يؤمنون` ≈ `يومنون`).
- `combineWithNaql(w1, w2)` : gère la contraction Naql (ex. `قد` + `أفلح` → `قدفلح`).

### `WordMatcher.kt`
- **Seuil de similarité** : **`0.60f`** (60 %) pour les mots individuels, **`0.80f`** pour les fusions Naql 2-en-1.
- **Levenshtein pondéré** :
  - Coût `0.4f` pour les paires phonétiquement proches (`ت/ط`, `س/ص`, `د/ض`, `ذ/ز/ظ`, `ح/ه`, `ق/ك`, `ا/و/ي`).
  - Coût `0.5f` d'insertion/suppression pour les voyelles longues omises en graphie Uthmanic (`ا`, `و`, `ي` : ex. `سموٰت` ↔ `سماوات`, `مَٰلِكِ` ↔ `مالك`).
- **Deux modes d'analyse** :
  1. `matchTranscript(words, cursor, transcript)` *(temps réel pendant l'enregistrement)* : fenêtre glissante `[cursor .. cursor + 2]`, révèle les mots justes en vert (`CORRECT`) et marque les mots sautés en rouge (`ERROR` + vibration haptique courte).
  2. `alignFullRecitation(words, transcript)` *(passe finale sur le WAV complet)* : programmation dynamique **Needleman-Wunsch** pondérée par la similarité (`(sim * 10)` pour un match). **Règle importante** : les mots situés *après* le dernier mot aligné restent `HIDDEN` (récitation partielle tolérée).

---

## 4. Flux UX Hifdh (`HifdhViewModel.kt`, `HifdhScreen.kt`, `SessionSummaryDialog.kt`)
- **3 modes** :
  1. `EMPTY_PAGE` (**صفحة فارغة**) : tous les mots masqués (`Color.Transparent` + soulignement gris conservant largeur/hauteur exactes).
  2. `FIRST_WORDS` (**أول كلمة**) : n'affiche que le **1er mot du verset en cours/suivant** ; dès que ce verset est complété, révèle automatiquement le 1er mot du verset suivant.
  3. `FILL_BLANKS` (**ملء الفراغات**) : masque aléatoirement ~50 % des mots.
- **Temps réel + Reprise** : pendant **ابدأ التسجيل**, un `Channel(CONFLATED)` transmet les fenêtres au moteur Whisper ; **إيقاف** met en pause sans rien perdre ; **استئناف** reprend au point exact d'arrêt.
- **Correction interactive des erreurs** : cliquer sur n'importe quel mot rouge (`ERROR`) sur la page ou dans `SessionSummaryDialog` ouvre une `ModalBottomSheet` avec :
  1. **استماع لتسجيلي (هذا الموضع)** (`playUserSegmentForAyah`)
  2. **تصحيح الحصري (ورش)** (`playHosaryCorrectionForAyah`)
  3. **إلغاء الخطأ (صحيح)** (`dismissWordError` — repasse le mot en vert et recalcule le score immédiatement).

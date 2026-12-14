# Moteurs Vocaux (Whisper / Gemini / OpenRouter) & Module Hifdh

## 1. Choix du Moteur au Lancement (`StartupModeScreen.kt`, `MainActivity.kt`)
À chaque démarrage, l'utilisateur choisit parmi **3 moteurs** (également commutables depuis la barre du haut de `HifdhScreen`) :
1. **`GEMINI_API` (`GeminiSpeechClient.kt`)** :
   - Endpoint : `https://generativelanguage.googleapis.com/v1beta/models/<model>:generateContent` avec en-tête **`x-goog-api-key`**.
   - Modèle prioritaire : **`gemini-3.5-flash-lite`** (~1,9 s), avec repli vers `gemini-3.8-flash` / `gemini-3.5-flash` (timeout 20 s).
   - Transcrit les chunks audio en direct et réalise une passe finale JSON structurée (`transcript`, `lastEvaluatedIndex`, `errors` avec `reason` par mot, `feedbackAr` pédagogique).
2. **`OPENROUTER_API` (`OpenRouterSpeechClient.kt`)** :
   - **Mode gratuit `:free` par défaut** (`openRouterPaidAudioEnabled = false`) : zéro erreur `HTTP 402` / `0,50 $` — le micro est transcrit localement en temps réel via `whisper.cpp`, puis évalué avec retour pédagogique arabe via les modèles `:free` (`nvidia/nemotron-3.5-lightning:free` avec `reasoning.enabled = false`, `google/gemma-4-26b-a4b-it:free`, `google/gemma-4-31b-it:free`, `openrouter/free`, `meta/muse-ember-1.1:free`).
   - Option payante (`openRouterPaidAudioEnabled = true`, activable si solde >= `0,50 $`) : envoi direct `input_audio` WAV sur `https://openrouter.ai/api/v1/chat/completions` (`google/gemini-2.5-flash-lite`, `google/gemini-3.5-flash-lite`, `google/gemini-3-flash-preview`), avec repli automatique en cas de `HTTP 402`.
3. **`OFFLINE_WHISPER` (`WhisperEngine.kt`, `whisper_jni.cpp`)** :
   - 100 % hors-ligne, compilé avec `-O3`, `n_threads` plafonné à 4 sur ARM64 big.LITTLE, `suppress_non_speech_tokens = true`, `prompt_text` dynamique chaîné et `audio_ctx` adapté à la durée du chunk.
   - Modèle `ggml-whisper-base-ar-quran-q8_0.bin` (77,98 Mo) protégé par `Mutex`, libéré uniquement dans `onCleared()`.

---

## 2. Enregistrement Hybride & Pipeline VAD Incrémental (`AudioRecorder.kt`, `VoicePipeline.kt`, `TasmiiPlayer.kt`)
- **`AudioRecorder.recordToWavWithIncrementalChunks()`** :
  1. Enregistre en continu en PCM 16 kHz Mono 16-bit dans `filesDir/tasmii_last.wav` (supporte `append = true` pour Pause/Reprise).
  2. Ignore les silences prolongés via détection RMS par trame de 100 ms (`rmsSilenceThreshold = 0.009f`).
  3. Découpe des `SpeechChunk` sur les pauses naturelles (`>= 400 ms` de silence après `>= 2,4 s` de parole) ou à `8,0 s` max (`0,35 s` de recouvrement), et émet le reliquat final (`isFinalTail`) dans le `finally` à l'arrêt du micro.
  4. **File `Channel.UNLIMITED` (zéro travail perdu)** : les segments déjà dits sont transcrits **pendant** que l'utilisateur récite (avec déduplication de chevauchement 1–2 mots aux frontières).
     - En mode **Offline**, la fin de session ne traite que le petit reliquat final (`~1–3 s`).
     - En mode **Cloud (Gemini / OpenRouter)**, `finishAndAnalyzeSession()` annule immédiatement les requêtes chunk résiduelles et lance directement l'analyse finale du WAV complet.
- **`TasmiiPlayer.kt`** : réécoute complète ou ciblée par verset (`playSegment`).

---

## 3. Normalisation & Matching Warsh (`domain/matching/`)
- **`ArabicWarshNormalizer.kt`** : supprime Harakat, Shadda, Tatweel et marques Warsh (`\u0610-\u061A`, `\u064B-\u065F`, `\u0670`, `\u06D6-\u06ED`, `\u0640`), unifie `أ إ آ ٱ → ا`, `ة → ه`, `ى → ي`, `ؤ → و`, `ئ → ي`, et gère la contraction Naql (`combineWithNaql`).
- **`WordMatcher.kt`** :
  - **Précision configurable** (`similarityThreshold`) via le filtre : **`0.60f` (`60%` défaut)**, `70%`, `80%`, `90%` ; seuil Naql `>= max(0.80f, similarityThreshold)`.
  - Rejet rapide par borne de longueur avant Levenshtein pondéré (`0.5f` pour `ا/و/ي`, `0.4f` pour paires phonétiques).
  - **Needleman-Wunsch en bande** (*banded DP*) lorsque `n > 150 && m > 150` pour aligner rapidement les grandes sourates (`Al-Baqarah`, `Al-Imran`), tout en laissant `HIDDEN` les mots après `lastMatchedIdx` (récitation partielle tolérée).

---

## 4. Formulaire de Plage Obligatoire, Affichage Ayat & Audio en Hifdh (`HifdhRangeSheet.kt`, `HifdhScreen.kt`)
- **Filtre obligatoire avant analyse (`hasConfirmedRange`)** :
  - À l'ouverture de `HifdhScreen`, `HifdhRangeSheet` s'ouvre automatiquement pré-rempli depuis la page courante ; l'enregistrement et l'analyse restent verrouillés tant que **« تطبيق النطاق »** n'a pas été validé.
  - Permet de choisir : **حسب السورة والآيات** (sélecteur **Select2** avec recherche et pré-positionnement sur la sourate/page courante), **حسب الصفحات**, **الحد الأقصى للكلمات** optionnel, et la **دقة المطابقة** (`60%`–`90%`).
- **Affichage dans la sourate & résultats** :
  - Bannières `SurahHeaderBanner` (avec croissants Hilal) entre sourates, coloration Tajwid Warsh sur les mots révélés (`CORRECT` / `HINT`), et **numéros d'ayat `﴿١﴾`، `﴿٢﴾`... toujours visibles même en mode `صفحة فارغة`**.
  - Affiche en direct et dans `SessionSummaryDialog` le décompte exact **« الكلمات الصحيحة: X من أصل Y (Z%) »**, la durée d'analyse, les remarques par mot et le bouton **إعادة تحليل كامل للتسجيل**.
- **Sélection de texte pour écoute audio en Hifdh** :
  - Bouton **« تحديد نص للاستماع »** (ou appui long / clic sur `﴿١﴾`) pour sélectionner un ou plusieurs versets et écouter le récitateur Warsh avec `AudioPlayerBar` (**Pause / Continuer / Stop**).

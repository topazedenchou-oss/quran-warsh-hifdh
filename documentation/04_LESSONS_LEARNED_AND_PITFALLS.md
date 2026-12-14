# Lessons Learned & Past Pitfalls (À Ne Pas Reproduire)

Ce document recense **toutes les erreurs rencontrées et corrigées** durant le développement afin que tout agent IA les évite systématiquement.

---

## 1. Crash Natif (`SIGSEGV`) en Fermant/Terminant le Mode Vocal
- **Symptôme passé :** Cliquer sur « تحليل وإنهاء » ou arrêter le micro fermait brutalement l'application.
- **Cause :** `stopListening()` appelait `whisperEngine.release()` (`whisper_free(ctx)`) pendant que `whisper_full()` tournait encore sur `Dispatchers.Default` (use-after-free C++).
- **Règle à respecter :**
  - Toujours protéger `initContextNative`, `transcribeNative` et `freeContextNative` avec un `Mutex` dans `WhisperEngine.kt`.
  - Ne **jamais** libérer le contexte Whisper lors d'une pause (`إيقاف`) ou de la fin de session. Libérer uniquement via `releaseSafely()` dans `onCleared()`.

---

## 2. Lenteur d'Analyse sur Longs Enregistrements (Whisper Local & Gemini Cloud)
- **Symptôme passé 1 (Local) :** `Channel.CONFLATED` jetait des fenêtres et `finishAndAnalyzeSession()` ré-analysait tout le WAV depuis `00:00`.
  - **Règle :** Utiliser `recordToWavWithIncrementalChunks()` + `Channel.UNLIMITED` (VAD pause-based) pour transcrire pendant la récitation ; en fin de session offline, attendre uniquement le petit reliquat final.
- **Symptôme passé 2 (Gemini Cloud — 97 s sur Sourate An-Nas) :** `gemini-3.5-flash` mettait **85,7 s** sur l'API Google et `finishAndAnalyzeSession()` attendait en plus les requêtes chunk live en cours.
  - **Règle :** Toujours placer **`gemini-3.5-flash-lite`** en priorité (~1,9 s mesurés), garder un timeout de 20 s, et en mode cloud annuler `liveAnalyzerJob` immédiatement au clic sur « تحليل وإنهاء » avant d'appeler `analyzeFullRecitation()`.
- **Whisper C++ (`whisper_jni.cpp` & `CMakeLists.txt`) :**
  - Conserver `-O3`, `single_segment = false`, `no_context = false`, `no_timestamps = true`, `greedy.best_of = 1`, `suppress_non_speech_tokens = true`, `n_threads <= 4` (évite la contention sur les cœurs LITTLE ARM64) et le calcul dynamique de `audio_ctx` pour `< 25 s`.

---

## 3. Clés API Cloud (`Gemini AQ.*` & `OpenRouter`)
- **Clés Gemini au format `AQ.*` :**
  - Ne pas valider de regex `AIza...` ni forcer Vertex AI (`aiplatform.googleapis.com` renvoie `403`). Utiliser `https://generativelanguage.googleapis.com/v1beta/models/<model>:generateContent` avec l'en-tête **`x-goog-api-key`**.
  - Note : `gemini-2.5-flash` peut renvoyer `404` sur les nouveaux projets ; utiliser `gemini-3.5-flash-lite` / `gemini-3.8-flash` / `gemini-3.5-flash`.
- **OpenRouter Audio (`HTTP 402`) :**
  - L'envoi `input_audio` sur OpenRouter renvoie **`HTTP 402`** (`requires at least $0.50 in balance for audio`) tant que le solde est à `0 $`, même sur les modèles `:free`. Toujours intercepter `402` pour informer l'utilisateur et basculer proprement sur Whisper local + modèle texte `:free`.

---

## 4. Graphie Warsh KFGQPC & Coloration Tajwid (`uthmanic_warsh_v21.ttf`)
- **Pièges Unicode dans `warshData_v10.json` :**
  - `\u065E` (`ٞ`) est un **Tanwin Damm** (`ٌ`, ex. `غِشَٰوَةٞۖ`), pas du Taqlil.
  - `\u06EA` (`۪`) sur une lettre autre que `ا` marque le **Taqlil/Imalah Warsh** (ex. `بِالْكٰ۪فِرِينَ`).
  - `\u06EC` (`۬`) sur `ا` initiale marque **Hamzat al-Wasl** (`اِ۬لْحَمْدُ`), et sur `و`/`ي` le point Warsh.
  - `\u06D6` (`ۖ`) est collé directement en fin de mot avant le numéro de verset (`نَسْتَعِينُۖ`).
- **Ligature HarfBuzz :** Dans `WarshTajwidHighlighter`, toujours placer la lettre arabe de base et tous ses diacritiques combinatoires dans un seul `SpanStyle` pour éviter de casser les liaisons cursives.

---

## 5. Faux Positifs / Négatifs dans `WordMatcher` & Mode `FIRST_WORDS`
- **Naql 2-en-1 :** Toujours exiger `>= max(0.80f, similarityThreshold)`.
- **DP pondéré :** Pondérer le score par `(sim * 10).toInt()` ; activer l'alignement en bande uniquement quand `n > 150 && m > 150`.
- **Récitation partielle :** Ne jamais marquer rouges (`ERROR`) les mots après `lastMatchedIdx` (`HIDDEN` conservé).
- **Mode `FIRST_WORDS` :** Ne révéler au départ que le 1er mot du 1er verset, puis avancer avec `revealNextAyahFirstWordIfNeeded()`.

---

## 6. Audio Warsh, SQLite/Room & Outillage
- **Al-Fatihah :** Sur EveryAyah, `001001.mp3` est la Basmala ; en Warsh, le verset 1 est `الحمد لله رب العالمين` (`+1` sur sourate 1 dans `build_warsh_db.py`).
- **Pages cheval & Room :** Toujours utiliser `parse_page_range()` dans `build_warsh_db.py` ; garder `wordIndex` `1..N` par verset et les index exacts `index_words_pageNumber_lineNumber` / `index_words_ayahId`.
- **GitHub Actions `setup-android@v3` :** Préférer l'appel direct à `$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager` (packages séparés en arguments) et conserver `chmod +x gradlew`.
- **PowerShell 5.1 :** Utiliser `;` et `$LASTEXITCODE` (pas `&&` / `||`).
- **Sécurité Git :** Ne jamais enregistrer de PAT GitHub dans `.git/config`, ni de clés API dans les fichiers suivis par Git (`local.properties` est ignoré par `.gitignore`).

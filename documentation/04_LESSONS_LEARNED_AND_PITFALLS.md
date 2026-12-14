# Lessons Learned & Past Pitfalls (À Ne Pas Reproduire)

Ce document recense **toutes les erreurs rencontrées et corrigées** durant le développement afin que tout agent IA les évite systématiquement.

---

## 1. Crash Natif (`SIGSEGV`) en Fermant/Terminant le Mode Vocal
- **Symptôme passé :** Cliquer sur « إنهاء الجلسة » ou arrêter le micro fermait brutalement l'application et renvoyait à l'accueil Android.
- **Cause :** `stopListening()` appelait `whisperEngine.release()` (`whisper_free(ctx)`) pendant que `whisper_full()` était encore en cours d'exécution sur `Dispatchers.Default` (use-after-free C++).
- **Règle à respecter :**
  - Toujours protéger `initContextNative`, `transcribeNative` et `freeContextNative` avec un `Mutex` dans `WhisperEngine.kt`.
  - Ne **jamais** libérer le contexte Whisper lors d'une pause (`إيقاف`) ou de la fin de session (`finishAndAnalyzeSession()`). Libérer uniquement via `releaseSafely()` dans `onCleared()`.

---

## 2. Whisper Tronqué (1 Seul Mot Faux pour Tout un Paragraphe) & Lenteur CPU
- **Symptôme passé :** Pendant le Tasmii, Whisper n'affichait qu'un seul mot erroné sur un paragraphe entier, ou mettait > 20 s à analyser.
- **Causes :**
  1. `wparams.single_segment = true` et `no_context = true` tronquaient les phrases longues.
  2. `.conflate()` sans enregistrement WAV complet faisait perdre les fenêtres intermédiaires quand le CPU était occupé.
  3. `wparams.audio_ctx = 0` forçait l'encodeur Transformer à calculer 1 500 frames (30 s) même pour un extrait de 3 s.
- **Règle à respecter :**
  - Conserver `single_segment = false`, `no_context = false`, `no_timestamps = true`, `greedy.best_of = 1` et le calcul dynamique de `audio_ctx` pour les clips `< 25 s` dans `whisper_jni.cpp`.
  - Toujours enregistrer l'audio complet dans `tasmii_last.wav` en parallèle du flux temps réel pour la réécoute et la passe finale.
  - Pré-charger le modèle dès `loadPage()` en tâche de fond.

---

## 3. Faux Positifs / Faux Négatifs dans `WordMatcher` (Arabe & Graphie Uthmanic)
- **Bug 1 (Fusion Naql trop permissive) :** À 60 % de seuil, un mot court comme `الحمد` matchait `combineWithNaql("الحمد", "لله")` = `الحمدلله` (`5/8 = 62.5 %`), faisant sauter 2 mots d'un coup.
  - **Règle :** Toujours exiger `>= max(0.80f, similarityThreshold)` pour les fusions Naql 2-en-1.
- **Bug 2 (Égalité de score dans Needleman-Wunsch) :** Un bonus fixe `+3` pour tout match `>= 0.60f` faisait parfois préférer un match flou (`الرحيم` ≈ `الرحمن`) à un match exact (`الرحيم` == `الرحيم`).
  - **Règle :** Pondérer le score DP par la similarité réelle (`(sim * 10).toInt()`).
- **Bug 3 (Orthographe Uthmanic trop stricte) :** `مَٰلِكِ` / `سموٰت` (sans `ا` après suppression de `\u0670`) échouaient face à `مالك` / `سماوات` retournés par Whisper.
  - **Règle :** Conserver le Levenshtein pondéré (coût `0.5f` pour `ا/و/ي`, `0.4f` pour les paires phonétiques) et le seuil `0.60f`.
- **Bug 4 (Mots non récités marqués rouges) :** En récitation partielle (2–3 versets sur une page), tous les versets restants étaient marqués `ERROR`.
  - **Règle :** Dans `alignFullRecitation`, ne marquer `ERROR` que jusqu'à `lastMatchedIdx` ; laisser les mots suivants `HIDDEN`.

---

## 4. Mode `FIRST_WORDS` (« أول كلمة »)
- **Symptôme passé :** Révéler `wordIndex == 1` de *tous* les versets d'une page courte comme Al-Fatihah affichait le 1er mot de presque chaque ligne.
- **Règle :** En mode `FIRST_WORDS`, ne révéler au départ que le 1er mot du **1er verset**, puis révéler automatiquement le 1er mot du verset suivant uniquement lorsque le curseur atteint ce verset (`revealNextAyahFirstWordIfNeeded`).

---

## 5. Audio Warsh : Décalage Al-Fatihah & Fichiers Sourates 2h
- **Bug 1 :** Sur EveryAyah, `001001.mp3` est la Basmala, alors qu'en Warsh le verset 1 d'Al-Fatihah est `الحمد لله رب العالمين`.
  - **Règle :** Dans `build_warsh_db.py`, mapper la sourate 1 avec `+1` (`001002`..`001007`), et dédupliquer les `mp3FileCode` consécutifs identiques dans `AudioPlayerManager`.
- **Bug 2 :** Écouter Al-Hosary par sourate entière obligeait à charger un gros fichier sur Al-Baqarah sans surlignage par verset.
  - **Règle :** Toujours utiliser les bornes `hosaryStartMs..hosaryEndMs` (`mp3quran.net` `read=120`) via `MediaItem.ClippingConfiguration` d'ExoPlayer.

---

## 6. Données SQLite & Room (`build_warsh_db.py`)
- **Piège 1 :** Certains versets de `warshData_v10.json` chevauchent 2 pages (`"page": "85-86"`). Ne jamais faire `int(item["page"])` directement ; utiliser `parse_page_range()`.
- **Piège 2 :** `wordIndex` doit être numéroté `1..N` **par verset**, jamais réinitialisé par ligne.
- **Piège 3 :** Room vérifie strictement les types SQLite (`NOT NULL`, `PRIMARY KEY`) et les noms d'index (`index_words_pageNumber_lineNumber`, `index_words_ayahId`) à l'ouverture de `quran_warsh.db`. Toute modification du schéma impose d'incrémenter `version` dans `QuranDatabase`.

---

## 7. Outillage Windows / Gradle / Git
- **Gradle Wrapper timeout :** `gradlew.bat` peut expirer sur ce poste en téléchargeant Gradle ; utiliser `.\.android-env\gradle-8.9\bin\gradle.bat` après `. .\env.ps1`.
- **PowerShell 5.1 :** Ne pas utiliser `&&` ou `||` dans `run_command` ; utiliser `;` et `$LASTEXITCODE`.
- **Sécurité Git :** Ne jamais enregistrer un token GitHub (`PAT`) dans `.git/config` ; utiliser `-c "http.extraHeader=Authorization: Basic ..."` et garder `.android-env/`, `scripts/cache/`, `app/build/` et `*.apk` dans `.gitignore`.

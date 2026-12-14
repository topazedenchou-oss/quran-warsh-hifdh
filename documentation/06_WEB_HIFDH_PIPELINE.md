# Mode Hifdh Web (`web/`) — Flux Audio, Temps Réel, Analyse (*Tafrigh*) & Remplissage

Ce document décrit le fonctionnement complet du mode **الحفظ (Hifdh)** sur le portail web PHP 8 + JavaScript ([`web/assets/js/app.js`](../web/assets/js/app.js), [`voiceRecorder.js`](../web/assets/js/voiceRecorder.js), [`wordMatcher.js`](../web/assets/js/wordMatcher.js), [`speech.php`](../web/api/speech.php)).

---

## 1. Étapes Avant de Commencer une Session
1. **Choix du moteur au lancement (`#startup-overlay`)** :
   - **`GEMINI_CLOUD`** (*محرك Gemini السحابي*) : recommandé sur PC, Android Chrome et iPhone Safari. Utilise la capture WAV 16 kHz + VAD côté navigateur et les modèles Gemini côté PHP.
   - **`OPENROUTER_FREE`** (*محرك OpenRouter المجاني `:free`*) : utilise la dictée navigateur (`Web Speech API` `ar-SA`) pour le temps réel et envoie un bilan textuel à OpenRouter (`nvidia/nemotron-3.5-lightning:free`, etc.).
   - **`LOCAL_BROWSER`** (*المحرك المحلي*) : utilise `Web Speech API` + `WarshMatcher` dans le navigateur sans appel IA payant.
2. **Sélection obligatoire de la plage (`تحديد النطاق`)** :
   - Avant toute analyse ou enregistrement (`hasConfirmedRange = true`), l'utilisateur choisit sa plage (par sourate/ayats avec recherche Select2, ou par pages 1–604, plus `maxWords` optionnel et le seuil de tolérance `60%` / `70%` / `80%` / `90%`).
   - Les mots sont chargés via [`GET ./api/range.php`](../web/api/range.php) et affichés avec les bannières de sourates (`Hilal`) et les marqueurs d'ayats `﴿١﴾` toujours visibles.
3. **Modes d'affichage Hifdh** :
   - **صفحة فارغة (`EMPTY_PAGE`)** : tous les mots sont cachés, les numéros d'ayats `﴿١﴾` restent visibles.
   - **أول كلمة (`FIRST_WORDS`)** : seul le **1er mot complet de chaque verset** (`isFirstInAyah`, classe `.cue-first-word`) s'affiche en couleurs Tajwid ; les mots suivants restent cachés jusqu'à récitation.
   - **ملء الفراغات (`BLANKS`)** : un mot sur trois (`idx % 3 === 0`) sert de repère visible, le reste est masqué.

---

## 2. Cycle Audio → Transcription (*Tafrigh*) → Remplissage des Mots

Le remplissage de la grille s'effectue **en deux temps** : d'abord **en direct pendant que vous récitez**, puis **en passe finale complète** quand vous cliquez sur **`✅ إنهاء وتحليل`**.

```mermaid
flowchart TD
    Rec["🎙️ ابدأ التسميع (PCM 16 kHz Mono WAV)"] --> Engine{"Moteur sélectionné"}

    Engine -->|GEMINI_CLOUD| VAD["VAD adaptatif mobile : pause >= 1.2s ou max 3.2s + gain doux"]
    VAD -->|Chunk WAV + recouvrement 0.35s| ChunkAPI["POST ./api/speech.php (action=gemini_chunk)"]
    ChunkAPI -->|deduplicateBoundaryOverlap| LiveMatch["WarshMatcher.matchTranscript()"]

    Engine -->|LOCAL_BROWSER / OPENROUTER_FREE| SR["Web Speech API ar-SA (interimResults=true)"]
    SR -->|interimText positif| InterimMatch["applyInterimTokens() -> vert immédiat"]
    SR -->|finalDelta| LiveMatch
    SR -->|Échec mobile audio-capture / muet| VAD

    LiveMatch --> Grid["Grille DOM : CORRECT (vert) / ERROR (rouge) + #hifdh-live-text"]

    Stop["✅ إنهاء وتحليل (finishAndAnalyzeHifdh)"] --> WaitQ["Attente chunkQueue (max 8s) + WAV complet"]
    WaitQ --> FinalBranch{"Moteur"}

    FinalBranch -->|GEMINI_CLOUD| AnalyzeAPI["POST ./api/speech.php (action=gemini_analyze)"]
    AnalyzeAPI -->|lastEvaluatedIndex & errorsByIndex| FinalFill["Mise à jour complète CORRECT / ERROR"]
    AnalyzeAPI -->|Si lastEvaluatedIndex=0 avec texte OU échec| AlignFB["Repli : WarshMatcher.alignFullRecitation(transcript)"]

    FinalBranch -->|LOCAL / OPENROUTER| CheckEmpty{"liveTranscript vide sur mobile ?"}
    CheckEmpty -->|Oui + clé Gemini serveur + WAV <= 7 Mo| WavFB["Repli automatique : gemini_chunk sur le WAV"]
    CheckEmpty -->|Non| AlignLocal["WarshMatcher.alignFullRecitation(liveTranscript)"]
    WavFB --> AlignLocal
    AlignLocal -->|Si OPENROUTER_FREE| ORFeedback["POST ./api/speech.php (openrouter_feedback)"]

    FinalFill --> Summary["📊 ملخص جلسة الحفظ والتسميع + 🎙️ استماع لتسجيلي"]
    AlignFB --> Summary
    ORFeedback --> Summary
```

---

## 3. Détail Technique des Deux Phases

### Phase A — Pendant l'enregistrement (Temps réel)
- **Capture unifiée ([`voiceRecorder.js`](../web/assets/js/voiceRecorder.js))** :
  - L'audio micro est capturé sans AEC téléphonie bridant le gain sur Android Chrome/Opera (`echoCancellation: false, noiseSuppression: true, autoGainControl: true`), acheminé via un `GainNode` nul (`0`) et rééchantillonné en **PCM 16 kHz Mono** (`Float32Array`) pour Android, iPhone Safari et Desktop.
  - **En mode `GEMINI_CLOUD`** : le détecteur de voix (VAD) haute sensibilité (`BASE_RMS_SILENCE = 0.0022`, seuil crête + bruit de fond adaptatif `noiseFloorRms`) émet un chunk dès `1.2s` de parole suivie d'une pause (`3` trames de `100ms`), ou au plus tard toutes les `3.2s` avec `0.35s` de chevauchement et normalisation douce (`<= 4x` si le micro téléphone est faible). Chaque chunk part vers `gemini_chunk`, passe par `deduplicateBoundaryOverlap()` puis `applyRealtimeMatch()`, révélant les mots en direct même sur téléphone.
  - **En mode `LOCAL_BROWSER` / `OPENROUTER_FREE`** : sur PC, `interimResults` colore immédiatement les mots justes en vert (`applyInterimTokens()`), puis `finalDelta` fait avancer le curseur (`applyRealtimeMatch()`). Sur mobile (**Chrome Android / Opera Mobile / iPhone Safari**) où `getUserMedia` bloque ou désactive `SpeechRecognition` (`audio-capture` / `unsupported` / silence au 1er chunk), [`app.js`](../web/assets/js/app.js) **active automatiquement en direct le streaming `gemini_chunk` dès l'enregistrement** (`liveFallbackActive`), sans attendre la fin de la session.
- **Filtrage de préambule (`stripLeadingPreambleIfNeeded`)** : si le lecteur commence par *Isti'adha* (`أعوذ بالله من الشيطان الرجيم`) ou *Basmala* (`بسم الله الرحمن الرحيم`) alors que le premier mot attendu ne l'est pas, ce préambule est ignoré afin de ne pas bloquer ni pénaliser les premiers mots de la plage.

### Phase B — Après clic sur `✅ إنهاء وتحليل` (Analyse finale & *Tafrigh* complet)
1. **Arrêt et finalisation WAV** : `WarshVoiceRecorder.stop()` ferme le flux audio, émet le dernier segment parlé (`flushTail`) si `>= 0.35s`, assemble le fichier WAV complet en mémoire (`lastWavUrl` + `wavBase64`) et attend jusqu'à `8000 ms` la fin des chunks temps réel en attente (`chunkQueue`).
2. **Analyse / *Tafrigh* complet** :
   - **En `GEMINI_CLOUD`** (pour WAV base64 `<= 7 Mo`) : envoie l'audio complet à `action=gemini_analyze` ([`speech.php`](../web/api/speech.php)). Gemini retourne un JSON structuré `{ transcript, lastEvaluatedIndex, errorsByIndex, feedbackAr }`.
     - Les mots `0..lastEvaluatedIndex` sont marqués `ERROR` (avec la raison explicative) ou `CORRECT`.
     - Si `lastEvaluatedIndex` est absent ou égal à `0` malgré une transcription multi-mots, ou si `gemini_analyze` rencontre une erreur, [`app.js`](../web/assets/js/app.js) bascule automatiquement sur `WarshMatcher.alignFullRecitation()` à partir de `transcript` (ou d'un `gemini_chunk` de secours).
   - **En `LOCAL_BROWSER` / `OPENROUTER_FREE`** :
     - Si la dictée `Web Speech API` n'a rien capturé (fréquent sur **iPhone Safari** ou conflit matériel `getUserMedia` + `SpeechRecognition` sous **Android Chrome**), l'application utilise automatiquement l'audio WAV déjà enregistré pour le transcrire via `gemini_chunk` (si une clé Gemini est active sur le serveur ou en local) avant de remplir toute la grille.
     - L'alignement global (`WarshMatcher.alignFullRecitation`) utilise un alignement libre en préfixe (`bestI = argmax dp[i][m]`) afin que la fin d'une récitation partielle ne soit jamais marquée en erreur jusqu'au dernier mot de la sourate.
     - En `OPENROUTER_FREE`, les mots manqués et la transcription sont ensuite envoyés à `action=openrouter_feedback` (`:free`) pour générer un conseil pédagogique arabe.
3. **Correction interactive & Écoute** :
   - Le récapitulatif final affiche `الصحيح / المقروء`, la précision `%`, la durée, et le bouton `🎙️ استماع لتسجيلي`.
   - Cliquer sur un mot rouge (`ERROR`) ouvre la modale de correction : écoute de votre enregistrement, récitation de référence par le Cheikh Al-Hosary (`hosaryStartMs` → `hosaryEndMs`), ou validation manuelle (`إلغاء الخطأ`).

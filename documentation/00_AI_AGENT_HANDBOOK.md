# AI Agent Handbook — Quran Warsh Hifdh

Ce guide est la source de vérité opérationnelle pour tout agent IA reprenant le développement du projet **مصحف ورش للحفظ** (`com.warshhifdh.app`).

---

## 1. Vision & Règles Non-Négociables
1. **Riwayah exclusive : Warsh 'an Nafi'** (604 pages, 114 sourates, 6 214 versets, découpage Madani). Ne jamais remplacer le texte par du Hafs.
2. **Interface 100 % Arabe RTL** :
   - Tous les libellés utilisateur doivent être en arabe dans `app/src/main/res/values/strings.xml`.
   - `LayoutDirection.Rtl` est imposé à la racine dans `WarshHifdhTheme` (`ui/theme/Theme.kt`).
3. **Architecture Offline-First + Choix Moteur au Lancement** :
   - **100 % hors-ligne par défaut** : texte coranique (`quran_warsh.db`), police Warsh (`uthmanic_warsh_v21.ttf`), affichage Mushaf + coloration Tajwid Warsh, logique Hifdh, reconnaissance vocale IA locale (`whisper.cpp` + `ggml-whisper-base-ar-quran-q8_0.bin`), historique des sessions (`hifdh_sessions`).
   - **Choix au lancement (`StartupModeScreen`)** : l'utilisateur sélectionne à chaque démarrage **Gemini API**, **OpenRouter** ou **Offline (Whisper local)**, avec bascule possible dans la barre du haut de l'écran Hifdh.
   - **En ligne uniquement** : streaming audio MP3 des récitateurs Warsh (avec cache disque `SimpleCache` de 150 Mo) et moteurs cloud optionnels (Gemini API / OpenRouter).
4. **Cible matérielle** : ABI `arm64-v8a` uniquement (pour garder l'APK autour de ~78 Mo avec le modèle `q8_0` embarqué).
5. **Sécurité des clés API** : Ne jamais committer de clés API (`GEMINI_API_KEY`, `OPENROUTER_API_KEY`) ni de token GitHub dans le dépôt public. Les clés locales par défaut sont lues depuis `local.properties` (ignoré par Git) via `BuildConfig` dans `app/build.gradle.kts`, ou saisies dans l'application (DataStore).

---

## 2. Structure du Workspace & Outillage Portable

Le projet n'utilise **ni Android Studio, ni émulateur**. Tout l'environnement de build et de test local est portable dans `.android-env/`, et un workflow CI GitHub Actions compile aussi l'APK sur `ubuntu-latest` :

```text
hifdh/
├── .android-env/                  # NON versionné (.gitignore) : JDK 17, Android SDK 34, NDK 26.3, CMake 3.22.1, Gradle 8.9
├── .github/workflows/build-apk.yml# Workflow CI GitHub Actions (testDebugUnitTest + assembleRelease + artifact APK)
├── env.ps1                        # Script PowerShell à dot-sourcer (. .\env.ps1)
├── local.properties               # NON versionné (.gitignore) : GEMINI_API_KEY, OPENROUTER_API_KEY optionnels
├── documentation/                 # Ce handbook pour agents IA
├── scripts/
│   ├── build_warsh_db.py          # Générateur SQLite complet (114 sourates, 6 214 versets, timings Al-Hosary)
│   ├── package_web.ps1            # Empaquette le portail web autonome (`web-deploy/` + `quran-warsh-web.zip`)
│   └── cache/                     # Cache JSON brut (warshData_v10.json, hosary_timings.json) - ignoré par Git
├── web/                           # Portail Web PWA PHP 8 + SQLite (Android, iPhone Safari, Desktop)
│   ├── index.php                  # SPA RTL Arabe + PWA manifest/sw
│   ├── config.example.php         # Modèle de configuration clés API (copier en config.local.php ignoré par Git)
│   ├── .htaccess                  # Protection HTTP des secrets, includes/ et storage/
│   ├── includes/                  # bootstrap.php, QuranRepository.php (PDO SQLite lecture seule sur quran_warsh.db)
│   ├── api/                       # Endpoints REST JSON : page.php, index_data.php, range.php, font.php, speech.php, health.php
│   └── assets/                    # css/app.css + js/{warshTajwid,wordMatcher,audioPlayer,voiceRecorder,app}.js
├── app/
│   ├── build.gradle.kts           # AGP 8.5.2, Kotlin 2.0.20, Compose BOM, Hilt 2.52, Room 2.6.1, Media3 1.4.1, BuildConfig
│   ├── proguard-rules.pro         # R8 rules (entités Room + méthodes JNI WhisperEngine)
│   └── src/main/
│       ├── assets/
│       │   ├── databases/quran_warsh.db
│       │   ├── fonts/uthmanic_warsh_v21.ttf
│       │   └── models/ggml-whisper-base-ar-quran-q8_0.bin
│       ├── cpp/
│       │   ├── CMakeLists.txt     # Compilation -O3
│       │   ├── whisper_jni.cpp    # Bridge JNI avec prompt dynamique & n_threads plafonné
│       │   └── whisper.cpp/       # Sources v1.7.3
│       └── java/com/warshhifdh/app/
│           ├── data/              # Entities, DAOs, QuranDatabase, Repositories, DataStore
│           ├── di/                # DatabaseModule (Hilt)
│           ├── domain/            # ArabicWarshNormalizer, WordMatcher, HifdhModels
│           ├── audio/             # QuranAudioService, AudioCacheProvider, AudioPlayerManager, WarshReciter
│           ├── speech/            # AudioRecorder, WhisperEngine, GeminiSpeechClient, OpenRouterSpeechClient, VoicePipeline, TasmiiPlayer
│           └── ui/                # theme/ (+ WarshTajwidHighlighter), startup/, mushaf/, hifdh/ (+ HifdhRangeSheet), navigation/, components/ (+ SurahHeaderBanner, TajwidLegendDialog)
└── QuranWarshHifdh.apk            # Copie de l'APK Release signé à la racine (ignoré par Git)
```

---

## 3. Commandes de Build, Test et Déploiement

### Charger l'environnement (obligatoire dans chaque session PowerShell)
```powershell
. .\env.ps1
```

### Regénérer la base de données SQLite
```powershell
python scripts\build_warsh_db.py
```

### Lancer les tests unitaires + compiler l'APK Release localement
> **Important :** Utiliser `.\.android-env\gradle-8.9\bin\gradle.bat` directement pour éviter les timeouts réseau de `gradlew.bat`.
```powershell
. .\env.ps1
.\.android-env\gradle-8.9\bin\gradle.bat testDebugUnitTest assembleRelease --no-daemon
```

### Copier et vérifier la signature de l'APK pour test sur téléphone réel
```powershell
Copy-Item "app\build\outputs\apk\release\app-release.apk" "QuranWarshHifdh.apk" -Force
& "$env:ANDROID_HOME\build-tools\34.0.0\apksigner.bat" verify --verbose "QuranWarshHifdh.apk"
```

### Installer sur téléphone Android via USB (optionnel si ADB actif)
```powershell
adb devices
adb install -r QuranWarshHifdh.apk
```

### Build Cloud via GitHub Actions
- Chaque `push` sur `main` (ou déclenchement manuel `workflow_dispatch`) exécute `.github/workflows/build-apk.yml` et publie l'artifact `QuranWarshHifdh-apk`.

### Portail Web PHP 8 + SQLite (XAMPP local & Hébergement HTTPS)
- **Test local XAMPP (port 80)** : lier `C:\xampp\htdocs\hifdh` vers `web\` (`mklink /J "C:\xampp\htdocs\hifdh" "web"`), puis ouvrir `http://localhost/hifdh/`.
- **Générer le bundle autonome de production (`quran-warsh-web.zip`)** :
```powershell
powershell -ExecutionPolicy Bypass -File scripts\package_web.ps1
```
- **Déploiement sur domaine en ligne (HTTPS requis pour microphone mobile)** : téléverser `web-deploy/` (ou extraire `quran-warsh-web.zip`), puis copier `config.example.php` vers `config.local.php` (jamais versionné) pour renseigner `gemini_api_key` / `openrouter_api_key` si souhaité. Les favoris, thèmes et clés personnalisées visiteurs restent stockés côté client dans `localStorage`.

---

## 4. Index de la Documentation
1. [01_ARCHITECTURE_AND_DATABASE.md](./01_ARCHITECTURE_AND_DATABASE.md) — Architecture Kotlin/Hilt/Room, schéma SQLite, requêtes de plages et DataStore.
2. [02_AUDIO_AND_MUSHAF_UI.md](./02_AUDIO_AND_MUSHAF_UI.md) — Interface Mushaf RTL 604 pages, bannières de sourates (`Hilal`), Tajwid en couleur Warsh, Media3 `SimpleCache` et découpage Al-Hosary.
3. [03_SPEECH_WHISPER_AND_HIFDH.md](./03_SPEECH_WHISPER_AND_HIFDH.md) — Choix des 3 moteurs (`Offline Whisper`, `Gemini API`, `OpenRouter`), pipeline VAD incrémental, `WordMatcher` en bande, formulaire `HifdhRangeSheet` et UX Hifdh.
4. [04_LESSONS_LEARNED_AND_PITFALLS.md](./04_LESSONS_LEARNED_AND_PITFALLS.md) — Catalogue des bugs passés résolus, observations API en direct et règles strictes.
5. [05_CPANEL_DEPLOYMENT.md](./05_CPANEL_DEPLOYMENT.md) — Guide complet de déploiement PHP 8 + SQLite sur cPanel (File Manager, `config.local.php`, SSL et `/api/health.php`).
6. [06_WEB_HIFDH_PIPELINE.md](./06_WEB_HIFDH_PIPELINE.md) — Fonctionnement détaillé du mode Hifdh Web (VAD temps réel, *tafrigh* final `gemini_analyze`, replis mobiles iOS/Android, alignement `WordMatcher` et modes `EMPTY_PAGE` / `FIRST_WORDS` / `BLANKS`).

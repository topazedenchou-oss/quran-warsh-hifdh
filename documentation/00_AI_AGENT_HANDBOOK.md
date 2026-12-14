# AI Agent Handbook — Quran Warsh Hifdh

Ce guide est la source de vérité opérationnelle pour tout agent IA reprenant le développement du projet **مصحف ورش للحفظ** (`com.warshhifdh.app`).

---

## 1. Vision & Règles Non-Négociables
1. **Riwayah exclusive : Warsh 'an Nafi'** (604 pages, 114 sourates, 6 214 versets, découpage Madani). Ne jamais remplacer le texte par du Hafs.
2. **Interface 100 % Arabe RTL** :
   - Tous les libellés utilisateur doivent être en arabe dans `app/src/main/res/values/strings.xml`.
   - `LayoutDirection.Rtl` est imposé à la racine dans `WarshHifdhTheme` (`ui/theme/Theme.kt`).
3. **Architecture Offline-First** :
   - **100 % hors-ligne** : texte coranique (`quran_warsh.db`), police Warsh (`uthmanic_warsh_v21.ttf`), affichage Mushaf, logique Hifdh, reconnaissance vocale IA (`whisper.cpp` + `ggml-whisper-base-ar-quran-q8_0.bin`), historique des sessions (`hifdh_sessions`).
   - **En ligne uniquement** : streaming audio MP3 des récitateurs Warsh (avec cache disque `SimpleCache` de 150 Mo).
4. **Cible matérielle** : ABI `arm64-v8a` uniquement (pour garder l'APK autour de ~78 Mo avec le modèle `q8_0` embarqué).

---

## 2. Structure du Workspace & Outillage Portable

Le projet n'utilise **ni Android Studio, ni émulateur**. Tout l'environnement de build et de test est portable dans `.android-env/` :

```text
andoidapk/
├── .android-env/                  # NON versionné (.gitignore) : JDK 17, Android SDK 34, NDK 26.3, CMake 3.22.1, Gradle 8.9, MinGit
├── env.ps1                        # Script PowerShell à dot-sourcer (. .\env.ps1)
├── documentation/                 # Ce handbook pour agents IA
├── scripts/
│   ├── build_warsh_db.py          # Générateur SQLite complet (114 sourates, 6 214 versets, timings Al-Hosary)
│   └── cache/                     # Cache JSON brut (warshData_v10.json, hosary_timings.json) - ignoré par Git
├── app/
│   ├── build.gradle.kts           # AGP 8.5.2, Kotlin 2.0.20, Compose BOM, Hilt 2.52, Room 2.6.1, Media3 1.4.1
│   ├── proguard-rules.pro         # Règles R8 (entités Room + méthodes JNI WhisperEngine)
│   └── src/main/
│       ├── assets/
│       │   ├── databases/quran_warsh.db
│       │   ├── fonts/uthmanic_warsh_v21.ttf
│       │   └── models/ggml-whisper-base-ar-quran-q8_0.bin
│       ├── cpp/
│       │   ├── CMakeLists.txt
│       │   ├── whisper_jni.cpp
│       │   └── whisper.cpp/       # Sources v1.7.3
│       └── java/com/warshhifdh/app/
│           ├── data/              # Entities, DAOs, QuranDatabase, Repositories, DataStore
│           ├── di/                # DatabaseModule (Hilt)
│           ├── domain/            # ArabicWarshNormalizer, WordMatcher, HifdhModels
│           ├── audio/             # QuranAudioService, AudioCacheProvider, AudioPlayerManager, WarshReciter
│           ├── speech/            # AudioRecorder, WhisperEngine, VoicePipeline, TasmiiPlayer
│           └── ui/                # theme/, mushaf/, hifdh/, navigation/, components/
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

### Lancer les tests unitaires + compiler les APK Debug et Release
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

---

## 4. Index de la Documentation
1. [01_ARCHITECTURE_AND_DATABASE.md](./01_ARCHITECTURE_AND_DATABASE.md) — Architecture Kotlin/Hilt/Room, schéma SQLite exact et pipeline `build_warsh_db.py`.
2. [02_AUDIO_AND_MUSHAF_UI.md](./02_AUDIO_AND_MUSHAF_UI.md) — Interface Mushaf RTL 604 pages, thèmes, Media3 `SimpleCache` et découpage par verset Al-Hosary (`ClippingConfiguration`).
3. [03_SPEECH_WHISPER_AND_HIFDH.md](./03_SPEECH_WHISPER_AND_HIFDH.md) — JNI `whisper.cpp`, enregistrement hybride WAV + temps réel, `WordMatcher` (Levenshtein pondéré + Needleman-Wunsch) et UX Hifdh.
4. [04_LESSONS_LEARNED_AND_PITFALLS.md](./04_LESSONS_LEARNED_AND_PITFALLS.md) — Catalogue des bugs passés résolus et règles strictes pour éviter de les reproduire.

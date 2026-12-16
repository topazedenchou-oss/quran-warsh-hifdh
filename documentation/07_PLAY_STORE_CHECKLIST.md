# Guide de publication Google Play Store — مصحف ورش للحفظ

Ce guide regroupe toutes les étapes et textes prêts à copier-coller pour publier **مصحف ورش للحفظ** (`com.warshhifdh.app`) sur Google Play Console.

---

## 1. Sauvegarde obligatoire du Keystore de publication
- Fichier généré : `app/upload-keystore.jks`
- Identifiants : `keystore.properties` (alias : `warsh_upload`)
- **Action impérative** : copiez `app/upload-keystore.jks` et `keystore.properties` dans un emplacement sûr hors du PC (coffre-fort de mots de passe / clé USB). Ces deux fichiers sont volontairement ignorés par `.gitignore` et ne doivent **jamais** être publiés sur GitHub.

---

## 2. Fichier à téléverser dans Play Console
- **Android App Bundle (`.aab`)** : `app/build/outputs/bundle/release/app-release.aab`
  *(Ne jamais téléverser le `.apk` sur Google Play : seul `.aab` est accepté pour les nouvelles applications.)*
- Lors du premier import dans **Test interne** ou **Test fermé**, activez **Play App Signing** (gestion de la clé par Google — recommandé par défaut).

---

## 3. Fiche Play Store (Textes prêts à copier)

### Arabe (`ar` — Langue principale recommandée)
- **Titre de l'application (≤ 30 car.)** : `مصحف ورش للحفظ`
- **Description courte (≤ 80 car.)** : `مصحف برواية ورش عن نافع للقراءة والاستماع واختبار الحفظ بالصوت دون إنترنت`
- **Description complète** :
```text
تطبيق مصحف ورش للحفظ يساعد جميع الأعمار على قراءة القرآن الكريم، والاستماع للتلاوة، ومراجعة الحفظ بسهولة ووضوح.

المزايا الرئيسية:
١. المصحف (قراءة واستماع):
- مصحف كامل برواية ورش عن نافع (٦٠٤ صفحات، ١١٤ سورة، ٦٢١٤ آية) بخط عثماني واضح.
- ألوان التجويد الخاصة برواية ورش مع دليل مبسّط للقواعد.
- استماع عالي الجودة لتلاوات ورش (الحصري، الدوسري، عبد الباسط) مع التكرار وتحديد مقطع أ-ب والعمل في الخلفية.
- فهرس شامل بالسور والصفحات والأحزاب والأثمان مع المفضلة.
- ٣ مظاهر مريحة للعين (ورقي، نهاري، ليلي OLED).

٢. الحفظ (التسميع الصوتي المحلي ١٠٠٪):
- اختيار سهل لنطاق الحفظ (حسب السورة والآيات أو الصفحات أو عدد الكلمات).
- ٣ أوضاع للتدريب: صفحة فارغة، أول كلمة، وملء الفراغات.
- تعرّف صوتي فوري على التلاوة يعمل محلياً بالكامل على جهازك دون الحاجة للإنترنت في التحليل.
- تلوين فوري للكلمات الصحيحة والأخطاء مع إمكانية الاستماع لتسجيلك وتصحيح الحصري.
```

### Français (`fr-FR`)
- **Titre (≤ 30 car.)** : `Quran Warsh Hifdh`
- **Description courte (≤ 80 car.)** : `Coran Warsh : lecture, écoute audio et récitation Hifdh 100 % locale`
- **Description complète** :
```text
Quran Warsh Hifdh est une application simple et accessible à tous les âges pour lire, écouter et mémoriser le Saint Coran selon la riwayah Warsh 'an Nafi.

1. Mushaf (Lecture & Écoute) :
- Texte complet de 604 pages, 114 sourates et 6 214 versets en graphie Warsh avec calligraphie Uthmanic Warsh.
- Coloration Tajwid adaptée à Warsh et légende claire.
- Écoute des récitateurs Warsh (Al-Hosary, Al-Dosary, Abdul Basit) avec répétition par verset et boucle A-B.
- 3 thèmes confortables (Papier Sepia, Jour, Nuit OLED).

2. Hifdh (Mémorisation vocale 100 % locale) :
- Sélection rapide de la plage à réviser (sourate, versets, pages ou nombre de mots).
- 3 modes d'entraînement : page vierge, premiers mots, texte à trous.
- Reconnaissance vocale embarquée sur l'appareil (hors-ligne), respectueuse de votre vie privée.
```

### Anglais (`en-US`)
- **Title (≤ 30 chars)** : `Quran Warsh Hifdh`
- **Short description (≤ 80 chars)** : `Warsh Mushaf for reading, listening, and offline voice Hifdh checking`

---

## 4. Visuels Play Store générés
Dans le dossier local `play-store-assets/` (ignoré par Git) :
1. **`icon_512x512.png`** : icône d'application officielle `512×512` PNG.
2. **`feature_graphic_1024x500.png`** : bannière graphique `1024×500` PNG.
3. **Captures d'écran à ajouter** : prenez 4 à 6 captures sur votre téléphone Android (`9:16`) :
   - Écran Mushaf (mode Sepia avec bannière sourate et Tajwid)
   - Écran Mushaf (mode Nuit OLED + barre audio)
   - Écran Index (Sourates / Hizb)
   - Écran Hifdh — Étape 1 (Sélecteur de plage `HifdhRangeSheet`)
   - Écran Hifdh — Session en cours (mots révélés + barre compacte)

---

## 5. Déclarations obligatoires dans Play Console (Contenu de l'application)
1. **Politique de confidentialité** : déployez `web/privacy.php` (ou `PRIVACY_POLICY.md` via GitHub Pages) et collez son URL HTTPS publique.
2. **Sécurité des données (Data Safety)** :
   - *Votre application collecte-t-elle ou partage-t-elle des données utilisateur ?* → **Non** (audio traité localement sur l'appareil, aucun compte, aucune télémétrie).
3. **Publicités** : **Non, mon application ne contient pas d'annonces**.
4. **Accès à l'application** : **Toutes les fonctionnalités sont accessibles sans restriction ni connexion**.
5. **Public cible et classification du contenu** : Tout public (PEGI 3 / IARC 3+), catégorie **Livres et références** (ou **Éducation**).
6. **Autorisations sensibles (`RECORD_AUDIO`)** : déclarer que le microphone sert uniquement au contrôle interactif de la récitation coranique localement sur l'appareil.

---

## 6. Parcours de publication (Compte Personnel vs Organisation)
1. Créez l'application dans Play Console et importez `app/build/outputs/bundle/release/app-release.aab` dans **Test interne** pour vérifier les validations automatiques Google (signature, 64-bit `arm64-v8a`, `targetSdk 36`, alignement 16 Ko).
2. Si votre compte Play Console est un **compte Personnel** créé après novembre 2023 : lancez un **Test fermé** avec **au moins 12 testeurs inscrits pendant 14 jours continus**, puis demandez l'accès à la **Production**.
3. Si c'est un **compte Organisation** : vous pouvez soumettre directement en **Production** après validation du test interne.

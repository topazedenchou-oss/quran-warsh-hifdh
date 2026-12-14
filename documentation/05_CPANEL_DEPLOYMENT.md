# Guide de Déploiement cPanel — مصحف ورش للحفظ الذكي (PHP 8 + SQLite)

Ce guide explique comment déployer vous-même l'application web PHP sur votre hébergement **cPanel** (sous votre domaine principal `https://votre-domaine.com/` ou dans un sous-dossier `https://votre-domaine.com/hifdh/`).

---

## 1. Préparer l'archive d'installation (`quran-warsh-web.zip`)
Depuis la racine du projet sous Windows :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\package_web.ps1
```

Cela génère **`quran-warsh-web.zip`** à la racine du projet (~2,3 Mo) contenant :
- L'interface PWA (`index.php`, `assets/`, `manifest.webmanifest`, `sw.js`)
- Les endpoints REST PHP 8 (`api/*.php`, `includes/*.php`)
- La base coranique Warsh prête à l'emploi (`storage/quran_warsh.db`)
- La police Uthmanic Warsh (`assets/fonts/uthmanic_warsh_v21.ttf`)
- La protection Apache/LiteSpeed (`.htaccess`) et le modèle `config.example.php` (**sans** vos clés privées)

> Le ZIP utilise exclusivement des chemins POSIX (`/`), compatibles avec **Extract** dans cPanel File Manager sous Linux.

---

## 2. Téléverser et extraire dans cPanel
1. Connectez-vous à **cPanel → Gestionnaire de fichiers (File Manager)**.
2. Ouvrez le dossier cible :
   - Pour la racine du domaine : `public_html/`
   - Pour un sous-dossier : `public_html/hifdh/` (créez le dossier `hifdh` si besoin).
   - *(Vérifiez dans Settings en haut à droite de File Manager que « Show Hidden Files (dotfiles) » est coché pour voir `.htaccess`.)*
3. Cliquez sur **Téléverser (Upload)** et sélectionnez `quran-warsh-web.zip`.
4. Une fois le chargement à 100 %, revenez au dossier, clic droit sur `quran-warsh-web.zip` → **Extract**, puis supprimez le fichier `.zip` après extraction.

---

## 3. Configurer vos clés API en privé (`config.local.php`)
Dans le même dossier que `index.php` sur cPanel :
1. Faites un clic droit sur **`config.example.php`** → **Copy** (ou **Rename**) vers **`config.local.php`**.
2. Faites un clic droit sur **`config.local.php`** → **Edit** et collez vos clés API :

```php
<?php
return [
    'gemini_api_key' => 'VOTRE_CLE_GEMINI',
    'openrouter_api_key' => 'VOTRE_CLE_OPENROUTER',
];
```

3. Sauvegardez. `.htaccess` bloque automatiquement l'accès HTTP public à `config.local.php` (`HTTP 403 Forbidden`).

---

## 4. Vérifier PHP 8, Extensions & HTTPS (SSL) dans cPanel
1. **Version PHP & Extensions** (`MultiPHP Manager` ou `Select PHP Version` dans cPanel) :
   - Utilisez **PHP 8.1, 8.2 ou 8.3** (minimum 8.0).
   - Vérifiez que les extensions suivantes sont cochées : **`pdo_sqlite`**, **`curl`**, **`mbstring`**, **`openssl`**, **`json`**.
2. **HTTPS obligatoire pour le microphone (iPhone Safari & Android Chrome)** :
   - Dans **cPanel → SSL/TLS Status**, vérifiez qu'AutoSSL / Let's Encrypt est actif pour votre domaine afin d'ouvrir le site en **`https://`**.

---

## 5. Tester l'installation en 2 clics
1. Ouvrez `https://votre-domaine.com/api/health.php` (ou `.../hifdh/api/health.php`) :
   - Vérifiez `"ok": true`, `"dbReadable": true` (`surahCount: 114`), `"fontReadable": true`, `"hasGeminiKey": true`, `"hasOpenRouterKey": true`, `"isHttps": true`.
2. Vérifiez que `https://votre-domaine.com/config.local.php` renvoie bien **403 Forbidden** (jamais le contenu du fichier).
3. Ouvrez `https://votre-domaine.com/` sur Android, iPhone et PC pour lire et réciter en direct.

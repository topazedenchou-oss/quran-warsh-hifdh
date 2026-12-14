# Empaquette le portail web PHP autonome (pret a deployer sur hebergement / domaine)
$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $PSScriptRoot
$WebDir = Join-Path $RootDir "web"
$OutDir = Join-Path $RootDir "web-deploy"
$ZipPath = Join-Path $RootDir "quran-warsh-web.zip"

if (Test-Path $OutDir) { Remove-Item $OutDir -Recurse -Force }
if (Test-Path $ZipPath) { Remove-Item $ZipPath -Force }

New-Item -ItemType Directory -Path $OutDir | Out-Null
Copy-Item -Path (Join-Path $WebDir "*") -Destination $OutDir -Recurse -Force

# Ne pas embarquer config.local.php par defaut dans le zip distribuable
$LocalCfg = Join-Path $OutDir "config.local.php"
if (Test-Path $LocalCfg) { Remove-Item $LocalCfg -Force }

# Copier la base Warsh SQLite et la police Uthmanic Warsh pour un hebergement autonome
$StorageDir = Join-Path $OutDir "storage"
New-Item -ItemType Directory -Path $StorageDir -Force | Out-Null
Copy-Item (Join-Path $RootDir "app\src\main\assets\databases\quran_warsh.db") (Join-Path $StorageDir "quran_warsh.db") -Force

$FontsDir = Join-Path $OutDir "assets\fonts"
New-Item -ItemType Directory -Path $FontsDir -Force | Out-Null
Copy-Item (Join-Path $RootDir "app\src\main\assets\fonts\uthmanic_warsh_v21.ttf") (Join-Path $FontsDir "uthmanic_warsh_v21.ttf") -Force

Compress-Archive -Path (Join-Path $OutDir "*") -DestinationPath $ZipPath -Force
Write-Host "Package web autonome cree :" -ForegroundColor Green
Write-Host "  Dossier : $OutDir"
Write-Host "  Archive : $ZipPath"

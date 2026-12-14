# Empaquette le portail web PHP autonome pour cPanel / hebergement Linux & Apache
$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $PSScriptRoot
$WebDir = Join-Path $RootDir "web"
$OutDir = Join-Path $RootDir "web-deploy"
$ZipPath = Join-Path $RootDir "quran-warsh-web.zip"

if (Test-Path $OutDir) { Remove-Item $OutDir -Recurse -Force }
if (Test-Path $ZipPath) { Remove-Item $ZipPath -Force }

New-Item -ItemType Directory -Path $OutDir | Out-Null
Copy-Item -Path (Join-Path $WebDir "*") -Destination $OutDir -Recurse -Force

# Ne pas embarquer config.local.php dans le zip distribuable (l'utilisateur le configure sur cPanel)
$LocalCfg = Join-Path $OutDir "config.local.php"
if (Test-Path $LocalCfg) { Remove-Item $LocalCfg -Force }

# Copier la base Warsh SQLite et la police Uthmanic Warsh pour un hebergement autonome
$StorageDir = Join-Path $OutDir "storage"
New-Item -ItemType Directory -Path $StorageDir -Force | Out-Null
Copy-Item (Join-Path $RootDir "app\src\main\assets\databases\quran_warsh.db") (Join-Path $StorageDir "quran_warsh.db") -Force
Set-Content -Path (Join-Path $StorageDir "index.php") -Value "<?php http_response_code(403);" -Encoding UTF8

$FontsDir = Join-Path $OutDir "assets\fonts"
New-Item -ItemType Directory -Path $FontsDir -Force | Out-Null
Copy-Item (Join-Path $RootDir "app\src\main\assets\fonts\uthmanic_warsh_v21.ttf") (Join-Path $FontsDir "uthmanic_warsh_v21.ttf") -Force
Set-Content -Path (Join-Path $FontsDir "index.php") -Value "<?php http_response_code(403);" -Encoding UTF8

# Creer l'archive ZIP avec separateurs POSIX '/' obligatoires pour cPanel Linux File Manager Extract
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zipStream = [System.IO.File]::Open($ZipPath, [System.IO.FileMode]::Create)
$archive = New-Object System.IO.Compression.ZipArchive($zipStream, [System.IO.Compression.ZipArchiveMode]::Create, $false)
try {
    $baseLen = $OutDir.TrimEnd('\', '/').Length + 1
    Get-ChildItem -Path $OutDir -File -Recurse -Force | ForEach-Object {
        $rel = $_.FullName.Substring($baseLen).Replace('\', '/')
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $_.FullName, $rel, [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally {
    $archive.Dispose()
    $zipStream.Dispose()
}

Write-Host "Package cPanel PHP autonome cree :" -ForegroundColor Green
Write-Host "  Dossier : $OutDir"
Write-Host "  Archive : $ZipPath"

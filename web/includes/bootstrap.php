<?php

declare(strict_types=1);

if (isset($_SERVER['SCRIPT_NAME']) && str_contains((string)$_SERVER['SCRIPT_NAME'], '/api/')) {
    @ini_set('display_errors', '0');
}

function warsh_web_root(): string
{
    return dirname(__DIR__);
}

function warsh_web_config(): array
{
    static $cached = null;
    if ($cached !== null) {
        return $cached;
    }

    $cfg = [
        'gemini_api_key' => '',
        'openrouter_api_key' => '',
    ];

    /* [LLM API COMMENTED - LOCAL ONLY]
    $localFile = warsh_web_root() . DIRECTORY_SEPARATOR . 'config.local.php';
    if (is_file($localFile)) {
        $loaded = require $localFile;
        if (is_array($loaded)) {
            $cfg = array_merge($cfg, $loaded);
        }
    }

    if ($cfg['gemini_api_key'] === '' || $cfg['openrouter_api_key'] === '') {
        $propsFile = dirname(warsh_web_root()) . DIRECTORY_SEPARATOR . 'local.properties';
        if (is_file($propsFile)) {
            $lines = @file($propsFile, FILE_IGNORE_NEW_LINES | FILE_SKIP_EMPTY_LINES) ?: [];
            foreach ($lines as $line) {
                $trimmed = trim($line);
                if ($trimmed === '' || str_starts_with($trimmed, '#')) {
                    continue;
                }
                $parts = explode('=', $trimmed, 2);
                if (count($parts) !== 2) {
                    continue;
                }
                $k = trim($parts[0]);
                $v = trim($parts[1]);
                if ($k === 'GEMINI_API_KEY' && $cfg['gemini_api_key'] === '') {
                    $cfg['gemini_api_key'] = $v;
                } elseif ($k === 'OPENROUTER_API_KEY' && $cfg['openrouter_api_key'] === '') {
                    $cfg['openrouter_api_key'] = $v;
                }
            }
        }
    }

    if ($cfg['gemini_api_key'] === '') {
        $cfg['gemini_api_key'] = (string)(getenv('GEMINI_API_KEY') ?: '');
    }
    if ($cfg['openrouter_api_key'] === '') {
        $cfg['openrouter_api_key'] = (string)(getenv('OPENROUTER_API_KEY') ?: '');
    }
    */

    $cached = $cfg;
    return $cached;
}

function warsh_resolve_db_path(): string
{
    $candidates = [
        warsh_web_root() . DIRECTORY_SEPARATOR . 'storage' . DIRECTORY_SEPARATOR . 'quran_warsh.db',
        dirname(warsh_web_root()) . DIRECTORY_SEPARATOR . 'app' . DIRECTORY_SEPARATOR . 'src' . DIRECTORY_SEPARATOR . 'main' . DIRECTORY_SEPARATOR . 'assets' . DIRECTORY_SEPARATOR . 'databases' . DIRECTORY_SEPARATOR . 'quran_warsh.db',
    ];
    foreach ($candidates as $path) {
        if (is_file($path)) {
            return $path;
        }
    }
    throw new RuntimeException('Base de données quran_warsh.db introuvable.');
}

function warsh_resolve_font_path(): string
{
    $candidates = [
        warsh_web_root() . DIRECTORY_SEPARATOR . 'assets' . DIRECTORY_SEPARATOR . 'fonts' . DIRECTORY_SEPARATOR . 'uthmanic_warsh_v21.ttf',
        dirname(warsh_web_root()) . DIRECTORY_SEPARATOR . 'app' . DIRECTORY_SEPARATOR . 'src' . DIRECTORY_SEPARATOR . 'main' . DIRECTORY_SEPARATOR . 'assets' . DIRECTORY_SEPARATOR . 'fonts' . DIRECTORY_SEPARATOR . 'uthmanic_warsh_v21.ttf',
    ];
    foreach ($candidates as $path) {
        if (is_file($path)) {
            return $path;
        }
    }
    throw new RuntimeException('Police uthmanic_warsh_v21.ttf introuvable.');
}

function warsh_get_pdo(): PDO
{
    static $pdo = null;
    if ($pdo !== null) {
        return $pdo;
    }
    $dbPath = warsh_resolve_db_path();
    $options = [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
    ];
    if (defined('PDO::SQLITE_ATTR_OPEN_FLAGS') && defined('PDO::SQLITE_OPEN_READONLY')) {
        $options[PDO::SQLITE_ATTR_OPEN_FLAGS] = PDO::SQLITE_OPEN_READONLY;
    }
    $pdo = new PDO('sqlite:' . $dbPath, null, null, $options);
    return $pdo;
}

function warsh_json_response(array $payload, int $status = 200): void
{
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store, no-cache, must-revalidate');
    echo json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

<?php

declare(strict_types=1);

require_once dirname(__DIR__) . '/includes/bootstrap.php';

$checks = [
    'phpVersion' => PHP_VERSION,
    'phpOk' => version_compare(PHP_VERSION, '8.0.0', '>='),
    'extensions' => [
        'pdo_sqlite' => extension_loaded('pdo_sqlite'),
        'curl' => extension_loaded('curl'),
        'json' => extension_loaded('json'),
        'mbstring' => extension_loaded('mbstring'),
        'openssl' => extension_loaded('openssl'),
    ],
    'isHttps' => (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
        || (($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '') === 'https')
        || ((int)($_SERVER['SERVER_PORT'] ?? 0) === 443),
    'dbReadable' => false,
    'surahCount' => 0,
    'ayahCount' => 0,
    'fontReadable' => false,
    'configLocalExists' => is_file(warsh_web_root() . DIRECTORY_SEPARATOR . 'config.local.php'),
    'hasGeminiKey' => false,
    'hasOpenRouterKey' => false,
];

try {
    $pdo = warsh_get_pdo();
    $checks['surahCount'] = (int)$pdo->query('SELECT COUNT(*) FROM surahs')->fetchColumn();
    $checks['ayahCount'] = (int)$pdo->query('SELECT COUNT(*) FROM ayahs')->fetchColumn();
    $checks['dbReadable'] = $checks['surahCount'] === 114 && $checks['ayahCount'] > 6000;
} catch (Throwable $e) {
    $checks['dbError'] = $e->getMessage();
}

try {
    $fontPath = warsh_resolve_font_path();
    $checks['fontReadable'] = is_readable($fontPath) && filesize($fontPath) > 100000;
} catch (Throwable $e) {
    $checks['fontError'] = $e->getMessage();
}

$cfg = warsh_web_config();
$checks['hasGeminiKey'] = trim((string)($cfg['gemini_api_key'] ?? '')) !== '';
$checks['hasOpenRouterKey'] = trim((string)($cfg['openrouter_api_key'] ?? '')) !== '';

$allRequiredOk = $checks['phpOk']
    && $checks['extensions']['pdo_sqlite']
    && $checks['extensions']['curl']
    && $checks['extensions']['mbstring']
    && $checks['dbReadable']
    && $checks['fontReadable'];

warsh_json_response([
    'ok' => $allRequiredOk,
    'readyForAi' => $checks['hasGeminiKey'] || $checks['hasOpenRouterKey'],
    'checks' => $checks,
], $allRequiredOk ? 200 : 500);

<?php

declare(strict_types=1);

require_once dirname(__DIR__) . '/includes/bootstrap.php';

try {
    $fontPath = warsh_resolve_font_path();
    header('Content-Type: font/ttf');
    header('Cache-Control: public, max-age=31536000, immutable');
    header('Content-Length: ' . filesize($fontPath));
    readfile($fontPath);
    exit;
} catch (Throwable $e) {
    http_response_code(404);
    echo $e->getMessage();
}

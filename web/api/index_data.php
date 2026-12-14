<?php

declare(strict_types=1);

require_once dirname(__DIR__) . '/includes/bootstrap.php';
require_once dirname(__DIR__) . '/includes/QuranRepository.php';

try {
    $repo = new QuranRepository(warsh_get_pdo());
    warsh_json_response([
        'ok' => true,
        'data' => [
            'surahs' => $repo->getAllSurahs(),
            'hizbThumn' => $repo->getHizbThumnIndex(),
        ],
    ]);
} catch (Throwable $e) {
    warsh_json_response(['ok' => false, 'error' => $e->getMessage()], 500);
}

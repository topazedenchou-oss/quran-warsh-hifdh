<?php

declare(strict_types=1);

require_once dirname(__DIR__) . '/includes/bootstrap.php';
require_once dirname(__DIR__) . '/includes/QuranRepository.php';

try {
    $repo = new QuranRepository(warsh_get_pdo());
    $content = $repo->getHifdhRangeContent($_GET);
    warsh_json_response(['ok' => true, 'data' => $content]);
} catch (Throwable $e) {
    warsh_json_response(['ok' => false, 'error' => $e->getMessage()], 500);
}

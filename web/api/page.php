<?php

declare(strict_types=1);

require_once dirname(__DIR__) . '/includes/bootstrap.php';
require_once dirname(__DIR__) . '/includes/QuranRepository.php';

try {
    $page = isset($_GET['page']) ? (int)$_GET['page'] : 1;
    $repo = new QuranRepository(warsh_get_pdo());
    warsh_json_response(['ok' => true, 'data' => $repo->getPageContent($page)]);
} catch (Throwable $e) {
    warsh_json_response(['ok' => false, 'error' => $e->getMessage()], 500);
}

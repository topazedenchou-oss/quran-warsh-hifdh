<?php

declare(strict_types=1);

require_once dirname(__DIR__) . '/includes/bootstrap.php';

// [LLM API COMMENTED - LOCAL ONLY]
// $cfg = warsh_web_config();
// $customGeminiKey = trim((string)($_SERVER['HTTP_X_CUSTOM_GEMINI_KEY'] ?? ''));
// $customOrKey = trim((string)($_SERVER['HTTP_X_CUSTOM_OPENROUTER_KEY'] ?? ''));
// 
// $geminiKey = $customGeminiKey !== '' ? $customGeminiKey : trim((string)($cfg['gemini_api_key'] ?? ''));
// $openRouterKey = $customOrKey !== '' ? $customOrKey : trim((string)($cfg['openrouter_api_key'] ?? ''));
$geminiKey = '';
$openRouterKey = '';

if ($_SERVER['REQUEST_METHOD'] === 'GET' && ($_GET['action'] ?? '') === 'status') {
    warsh_json_response([
        'ok' => true,
        'localOnly' => true,
        'hasGeminiKey' => false,
        'hasOpenRouterKey' => false,
    ]);
}

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    warsh_json_response(['ok' => false, 'error' => 'Method not allowed'], 405);
}

// [LLM API COMMENTED - LOCAL ONLY] Endpoints Gemini & OpenRouter désactivés (mode local uniquement)
warsh_json_response(['ok' => false, 'error' => 'local_only_mode'], 410);

// [LLM API COMMENTED - LOCAL ONLY]
// @set_time_limit(60);
// 
// $rawInput = file_get_contents('php://input') ?: '';
// $body = json_decode($rawInput, true);
// if (!is_array($body)) {
//     warsh_json_response(['ok' => false, 'error' => 'Invalid JSON body'], 400);
// }
// 
// $action = (string)($body['action'] ?? '');
// 
// function http_post_json(string $url, array $headers, array $payload, int $timeoutSec = 20): array
// {
//     $ch = curl_init($url);
//     curl_setopt_array($ch, [
//         CURLOPT_POST => true,
//         CURLOPT_RETURNTRANSFER => true,
//         CURLOPT_HTTPHEADER => array_merge(['Content-Type: application/json; charset=UTF-8'], $headers),
//         CURLOPT_POSTFIELDS => json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES),
//         CURLOPT_CONNECTTIMEOUT => 10,
//         CURLOPT_TIMEOUT => $timeoutSec,
//     ]);
//     $respBody = curl_exec($ch);
//     $httpCode = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
//     $err = curl_error($ch);
//     curl_close($ch);
// 
//     return [
//         'code' => $httpCode,
//         'body' => is_string($respBody) ? $respBody : '',
//         'error' => $err,
//     ];
// }
// 
// function parse_gemini_json_text(string $rawText, int $wordCount): ?array
// {
//     $cleaned = trim($rawText);
//     $cleaned = preg_replace('/^```json\s*/i', '', $cleaned) ?? $cleaned;
//     $cleaned = preg_replace('/^```\s*/', '', $cleaned) ?? $cleaned;
//     $cleaned = preg_replace('/\s*```$/', '', $cleaned) ?? $cleaned;
//     $cleaned = trim($cleaned);
// 
//     $obj = json_decode($cleaned, true);
//     if (!is_array($obj) && preg_match('/\{.*\}/s', $cleaned, $matches) === 1) {
//         $obj = json_decode($matches[0], true);
//     }
//     if (!is_array($obj) || $wordCount <= 0) {
//         return null;
//     }
// 
//     $lastIdx = isset($obj['lastEvaluatedIndex']) ? (int)$obj['lastEvaluatedIndex'] : -1;
//     $lastIdx = max(-1, min($wordCount - 1, $lastIdx));
//     $errors = [];
//     if (isset($obj['errors']) && is_array($obj['errors'])) {
//         foreach ($obj['errors'] as $e) {
//             if (!is_array($e) || !isset($e['idx'])) {
//                 continue;
//             }
//             $idx = (int)$e['idx'];
//             if ($idx >= 0 && $idx < $wordCount) {
//                 $reason = trim((string)($e['reason'] ?? ''));
//                 $errors[(string)$idx] = $reason !== '' ? $reason : 'خطأ أو نسيان في التلاوة';
//             }
//         }
//     }
// 
//     return [
//         'transcript' => trim((string)($obj['transcript'] ?? '')),
//         'lastEvaluatedIndex' => $lastIdx,
//         'errorsByIndex' => empty($errors) ? (object)[] : $errors,
//         'feedbackAr' => trim((string)($obj['feedbackAr'] ?? '')),
//     ];
// }
// 
// function call_gemini_models(string $apiKey, array $payload, int $timeoutSec): array
// {
//     $models = ['gemini-3.5-flash-lite', 'gemini-3.8-flash', 'gemini-3.5-flash'];
//     $lastError = 'تعذر الاتصال بخدمة Gemini';
//     foreach ($models as $model) {
//         $url = "https://generativelanguage.googleapis.com/v1beta/models/{$model}:generateContent";
//         $res = http_post_json($url, ["x-goog-api-key: {$apiKey}"], $payload, $timeoutSec);
//         if ($res['code'] >= 200 && $res['code'] < 300) {
//             $decoded = json_decode($res['body'], true);
//             $parts = $decoded['candidates'][0]['content']['parts'] ?? [];
//             $textOut = '';
//             foreach ($parts as $p) {
//                 $txt = trim((string)($p['text'] ?? ''));
//                 if ($txt !== '') {
//                     $textOut .= ($textOut !== '' ? ' ' : '') . $txt;
//                 }
//             }
//             return ['ok' => true, 'text' => $textOut, 'model' => $model];
//         }
//         $errDecoded = json_decode($res['body'], true);
//         $msg = (string)($errDecoded['error']['message'] ?? $res['error'] ?? '');
//         $lastError = $msg !== '' ? "HTTP {$res['code']}: {$msg}" : "HTTP {$res['code']}";
//     }
//     return ['ok' => false, 'error' => $lastError];
// }
// 
// if ($action === 'gemini_chunk') {
//     if ($geminiKey === '') {
//         warsh_json_response(['ok' => false, 'error' => 'مفتاح Gemini API غير مضبوط'], 400);
//     }
//     $audioB64 = (string)($body['audioBase64'] ?? '');
//     $contextPrompt = trim((string)($body['contextPrompt'] ?? ''));
//     if ($audioB64 === '') {
//         warsh_json_response(['ok' => true, 'transcript' => '']);
//     }
// 
//     $prompt = 'انسخ فقط الكلمات العربية القرآنية المسموعة في هذا المقطع الصوتي بدقة، بدون أي شرح أو علامات ترقيم. إذا كان المقطع صمتاً أو ضوضاء فقط فأرجع نصاً فارغاً.';
//     if ($contextPrompt !== '') {
//         $prompt .= ' السياق السابق: ' . mb_substr($contextPrompt, -120);
//     }
// 
//     $payload = [
//         'contents' => [[
//             'role' => 'user',
//             'parts' => [
//                 ['text' => $prompt],
//                 ['inlineData' => ['mimeType' => 'audio/wav', 'data' => $audioB64]],
//             ],
//         ]],
//         'generationConfig' => [
//             'temperature' => 0.0,
//             'maxOutputTokens' => 256,
//         ],
//     ];
// 
//     $res = call_gemini_models($geminiKey, $payload, 15);
//     if ($res['ok']) {
//         warsh_json_response(['ok' => true, 'transcript' => trim($res['text'])]);
//     }
//     warsh_json_response(['ok' => false, 'error' => $res['error']], 502);
// }
// 
// if ($action === 'gemini_analyze') {
//     if ($geminiKey === '') {
//         warsh_json_response(['ok' => false, 'error' => 'مفتاح Gemini API غير مضبوط'], 400);
//     }
//     $audioB64 = (string)($body['audioBase64'] ?? '');
//     $words = is_array($body['words'] ?? null) ? $body['words'] : [];
//     $precisionPct = max(50, min(95, (int)($body['precisionPct'] ?? 60)));
// 
//     if ($audioB64 === '' || empty($words)) {
//         warsh_json_response(['ok' => false, 'error' => 'بيانات الصوت أو الكلمات ناقصة'], 400);
//     }
// 
//     $indexed = [];
//     foreach ($words as $idx => $w) {
//         $txt = is_array($w) ? (string)($w['textWarsh'] ?? '') : (string)$w;
//         $indexed[] = "{$idx}:{$txt}";
//     }
//     $maxIndex = count($words) - 1;
//     $indexedStr = implode(' ', $indexed);
// 
//     $prompt = <<<PROMPT
// أنت محفظ ومصحح قرآن كريم متخصص في رواية ورش عن نافع من طريق الأزرق.
// استمع للتلاوة في الملف الصوتي المرفق وقارنها كلمة بكلمة مع قائمة الكلمات المتوقعة المرقمة (من 0 إلى {$maxIndex}).
// مستوى الدقة المطلوب: {$precisionPct}% (عند 80-90% كن صارماً في الحركات والنطق والمدود؛ وعند 60-70% تساهل مع أخطاء النطق الطفيفة).
// قواعد مهمة:
// 1. التلاوة قد تكون جزئية (قد يتوقف القارئ قبل نهاية القائمة): حدد lastEvaluatedIndex ليكون رقم آخر كلمة وصل إليها القارئ فعلياً. الكلمات بعد lastEvaluatedIndex لم تُقرأ بعد ولا تعتبر أخطاء.
// 2. في الحقل errors أدرج فقط الكلمات التي أخطأ فيها القارئ أو تركها أو بدّلها بين 0 و lastEvaluatedIndex، مع سبب مختصر بالعربية لكل كلمة في reason.
// 3. أعد النتيجة بصيغة JSON صالحة فقط مطابقة لهذا الشكل:
// {"transcript":"النص المسموع","lastEvaluatedIndex":0,"errors":[{"idx":0,"reason":"سبب مختصر"}],"feedbackAr":"ملاحظة توجيهية قصيرة بالعربية"}
// 
// الكلمات المتوقعة:
// {$indexedStr}
// PROMPT;
// 
//     $payload = [
//         'contents' => [[
//             'role' => 'user',
//             'parts' => [
//                 ['text' => $prompt],
//                 ['inlineData' => ['mimeType' => 'audio/wav', 'data' => $audioB64]],
//             ],
//         ]],
//         'generationConfig' => [
//             'temperature' => 0.0,
//             'maxOutputTokens' => 4096,
//             'responseMimeType' => 'application/json',
//         ],
//     ];
// 
//     $res = call_gemini_models($geminiKey, $payload, 25);
//     if (!$res['ok']) {
//         warsh_json_response(['ok' => false, 'error' => $res['error']], 502);
//     }
//     $parsed = parse_gemini_json_text($res['text'], count($words));
//     if ($parsed === null) {
//         warsh_json_response(['ok' => false, 'error' => 'تنسيق JSON غير صالح من Gemini'], 502);
//     }
//     warsh_json_response(['ok' => true, 'analysis' => $parsed]);
// }
// 
// if ($action === 'openrouter_feedback') {
//     if ($openRouterKey === '') {
//         warsh_json_response(['ok' => false, 'error' => 'مفتاح OpenRouter غير مضبوط'], 400);
//     }
//     $transcript = trim((string)($body['transcript'] ?? ''));
//     $expectedSnippet = trim((string)($body['expectedSnippet'] ?? ''));
//     $rawMissed = $body['missedWords'] ?? '';
//     $missedList = is_array($rawMissed)
//         ? implode('، ', array_filter(array_map(static fn ($w) => trim((string)$w), $rawMissed), static fn ($v) => $v !== ''))
//         : trim((string)$rawMissed);
// 
//     if ($transcript === '' || $expectedSnippet === '') {
//         warsh_json_response(['ok' => true, 'feedbackAr' => '']);
//     }
// 
//     $prompt = "أنت محفظ قرآن كريم (رواية ورش). قدّم ملاحظة توجيهية قصيرة بالعربية فقط (جملة أو جملتين، بدون إنجليزية) بناءً على المقارنة:\n"
//         . "النص المتوقع: {$expectedSnippet}\n"
//         . "النص المسموع: {$transcript}\n"
//         . "الكلمات الناقصة أو المخطوء فيها: " . ($missedList !== '' ? $missedList : 'لا توجد');
// 
//     $freeModels = [
//         'nvidia/nemotron-3.5-lightning:free',
//         'google/gemma-4-26b-a4b-it:free',
//         'google/gemma-4-31b-it:free',
//         'openrouter/free',
//         'meta/muse-ember-1.1:free',
//     ];
//     $headers = [
//         "Authorization: Bearer {$openRouterKey}",
//         'HTTP-Referer: https://github.com/topazedenchou-oss/quran-warsh-hifdh',
//         'X-Title: Quran Warsh Hifdh Web',
//     ];
// 
//     foreach ($freeModels as $model) {
//         $payload = [
//             'model' => $model,
//             'temperature' => 0.0,
//             'max_tokens' => 220,
//             'reasoning' => ['enabled' => false],
//             'messages' => [['role' => 'user', 'content' => $prompt]],
//         ];
//         $res = http_post_json('https://openrouter.ai/api/v1/chat/completions', $headers, $payload, 15);
//         if ($res['code'] === 400) {
//             unset($payload['reasoning']);
//             $res = http_post_json('https://openrouter.ai/api/v1/chat/completions', $headers, $payload, 15);
//         }
//         if ($res['code'] >= 200 && $res['code'] < 300) {
//             $decoded = json_decode($res['body'], true);
//             $txt = trim((string)($decoded['choices'][0]['message']['content'] ?? ''));
//             if ($txt !== '') {
//                 warsh_json_response(['ok' => true, 'feedbackAr' => $txt, 'model' => $model]);
//             }
//         }
//     }
// 
//     warsh_json_response(['ok' => true, 'feedbackAr' => '']);
// }
// 
// warsh_json_response(['ok' => false, 'error' => 'Action inconnue'], 400);

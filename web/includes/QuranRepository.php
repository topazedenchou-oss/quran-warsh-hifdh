<?php

declare(strict_types=1);

class QuranRepository
{
    private PDO $pdo;

    public function __construct(PDO $pdo)
    {
        $this->pdo = $pdo;
    }

    public function getAllSurahs(): array
    {
        $stmt = $this->pdo->query(
            'SELECT id, nameAr, nameFr, ayahCountWarsh, startPage FROM surahs ORDER BY id ASC'
        );
        return array_map(static function (array $r): array {
            return [
                'id' => (int)$r['id'],
                'nameAr' => $r['nameAr'],
                'nameFr' => $r['nameFr'],
                'ayahCountWarsh' => (int)$r['ayahCountWarsh'],
                'startPage' => (int)$r['startPage'],
            ];
        }, $stmt->fetchAll());
    }

    public function getHizbThumnIndex(): array
    {
        $stmt = $this->pdo->query(
            'SELECT hizb, thumn, MIN(pageNumber) AS startPage FROM ayahs GROUP BY hizb, thumn ORDER BY hizb ASC, thumn ASC'
        );
        return array_map(static function (array $r): array {
            return [
                'hizb' => (int)$r['hizb'],
                'thumn' => (int)$r['thumn'],
                'startPage' => (int)$r['startPage'],
            ];
        }, $stmt->fetchAll());
    }

    public function getPageContent(int $pageNumber): array
    {
        $page = max(1, min(604, $pageNumber));
        $wordStmt = $this->pdo->prepare(
            'SELECT id, ayahId, pageNumber, lineNumber, wordIndex, textWarsh, textNormalized
             FROM words WHERE pageNumber = :page ORDER BY lineNumber ASC, id ASC'
        );
        $wordStmt->execute([':page' => $page]);
        $words = $this->castWords($wordStmt->fetchAll());

        $ayahIds = array_values(array_unique(array_map(static fn(array $w): int => $w['ayahId'], $words)));
        if (empty($ayahIds)) {
            $ayahStmt = $this->pdo->prepare(
                'SELECT id, surahId, ayahNumber, pageNumber, hizb, thumn FROM ayahs WHERE pageNumber = :page ORDER BY id ASC'
            );
            $ayahStmt->execute([':page' => $page]);
            $ayahs = $this->castAyahs($ayahStmt->fetchAll());
        } else {
            $ayahs = $this->getAyahsByIds($ayahIds);
        }

        $surahsMap = $this->getSurahsMap();
        $audioMap = $this->getAudioMappingsByAyahIds(array_map(static fn(array $a): int => $a['id'], $ayahs));

        $lastWordIds = [];
        if (!empty($ayahIds)) {
            $placeholders = implode(',', array_fill(0, count($ayahIds), '?'));
            $lwStmt = $this->pdo->prepare(
                "SELECT ayahId, MAX(id) AS maxId FROM words WHERE ayahId IN ($placeholders) GROUP BY ayahId"
            );
            $lwStmt->execute(array_values($ayahIds));
            foreach ($lwStmt->fetchAll() as $lw) {
                $lastWordIds[(int)$lw['ayahId']] = (int)$lw['maxId'];
            }
        }

        $surahNames = [];
        $seenSurahs = [];
        foreach ($ayahs as $a) {
            $sid = $a['surahId'];
            if (!isset($seenSurahs[$sid]) && isset($surahsMap[$sid])) {
                $seenSurahs[$sid] = true;
                $surahNames[] = $surahsMap[$sid]['nameAr'];
            }
        }

        $linesAssoc = [];
        foreach ($words as $w) {
            $ln = $w['lineNumber'];
            if (!isset($linesAssoc[$ln])) {
                $linesAssoc[$ln] = [];
            }
            $linesAssoc[$ln][] = $w;
        }
        ksort($linesAssoc);
        $lines = [];
        foreach ($linesAssoc as $ln => $lineWords) {
            $lines[] = [
                'lineNumber' => (int)$ln,
                'words' => $lineWords,
            ];
        }

        return [
            'pageNumber' => $page,
            'ayahs' => $ayahs,
            'surahNames' => $surahNames,
            'surahsById' => $surahsMap,
            'audioMap' => $audioMap,
            'lastWordIds' => $lastWordIds,
            'lines' => $lines,
        ];
    }

    public function getHifdhRangeContent(array $params): array
    {
        $mode = ($params['mode'] ?? 'page') === 'ayah' ? 'ayah' : 'page';
        $maxWords = isset($params['maxWords']) ? (int)$params['maxWords'] : 0;
        $surahsMap = $this->getSurahsMap();

        if ($mode === 'ayah') {
            $startSurah = max(1, min(114, (int)($params['startSurahId'] ?? 1)));
            $startAyahNum = max(1, (int)($params['startAyah'] ?? 1));
            $endSurah = max(1, min(114, (int)($params['endSurahId'] ?? $startSurah)));
            $endAyahNum = max(1, (int)($params['endAyah'] ?? $startAyahNum));

            $a1 = $this->getAyahBySurahAndNumber($startSurah, $startAyahNum);
            $a2 = $this->getAyahBySurahAndNumber($endSurah, $endAyahNum);

            if ($a1 !== null && $a2 !== null) {
                $minId = min($a1['id'], $a2['id']);
                $maxId = max($a1['id'], $a2['id']);
                $stmt = $this->pdo->prepare(
                    'SELECT id, ayahId, pageNumber, lineNumber, wordIndex, textWarsh, textNormalized
                     FROM words WHERE ayahId BETWEEN :minId AND :maxId ORDER BY ayahId ASC, wordIndex ASC'
                );
                $stmt->execute([':minId' => $minId, ':maxId' => $maxId]);
                $rawWords = $this->castWords($stmt->fetchAll());
            } else {
                $rawWords = [];
            }
        } else {
            $p1 = max(1, min(604, (int)($params['startPage'] ?? 1)));
            $p2 = max(1, min(604, (int)($params['endPage'] ?? $p1)));
            $startP = min($p1, $p2);
            $endP = max($p1, $p2);
            $stmt = $this->pdo->prepare(
                'SELECT id, ayahId, pageNumber, lineNumber, wordIndex, textWarsh, textNormalized
                 FROM words WHERE pageNumber BETWEEN :sp AND :ep ORDER BY pageNumber ASC, lineNumber ASC, id ASC'
            );
            $stmt->execute([':sp' => $startP, ':ep' => $endP]);
            $rawWords = $this->castWords($stmt->fetchAll());
        }

        $words = ($maxWords > 0 && count($rawWords) > $maxWords)
            ? array_slice($rawWords, 0, $maxWords)
            : $rawWords;

        $ayahIds = array_values(array_unique(array_map(static fn(array $w): int => $w['ayahId'], $words)));
        $ayahs = $this->getAyahsByIds($ayahIds);
        $ayahsById = [];
        foreach ($ayahs as $a) {
            $ayahsById[$a['id']] = $a;
        }

        $enrichedWords = [];
        foreach ($words as $w) {
            $a = $ayahsById[$w['ayahId']] ?? null;
            $w['surahId'] = $a ? $a['surahId'] : 1;
            $w['ayahNumber'] = $a ? $a['ayahNumber'] : 1;
            $enrichedWords[] = $w;
        }

        $surahNames = [];
        $seenSurahs = [];
        foreach ($ayahs as $a) {
            $sid = $a['surahId'];
            if (!isset($seenSurahs[$sid]) && isset($surahsMap[$sid])) {
                $seenSurahs[$sid] = true;
                $surahNames[] = $surahsMap[$sid]['nameAr'];
            }
        }

        $pages = array_map(static fn(array $w): int => $w['pageNumber'], $enrichedWords);
        $startPage = !empty($pages) ? min($pages) : ($mode === 'page' ? max(1, min(604, (int)($params['startPage'] ?? 1))) : ($surahsMap[(int)($params['startSurahId'] ?? 1)]['startPage'] ?? 1));
        $endPage = !empty($pages) ? max($pages) : $startPage;

        return [
            'mode' => $mode,
            'words' => $enrichedWords,
            'ayahs' => $ayahs,
            'surahsById' => $surahsMap,
            'surahNames' => $surahNames,
            'audioMap' => $this->getAudioMappingsByAyahIds($ayahIds),
            'startPage' => $startPage,
            'endPage' => $endPage,
            'ayahCount' => count($ayahIds),
            'wordCount' => count($enrichedWords),
        ];
    }

    private function getAyahBySurahAndNumber(int $surahId, int $ayahNumber): ?array
    {
        $stmt = $this->pdo->prepare(
            'SELECT id, surahId, ayahNumber, pageNumber, hizb, thumn FROM ayahs WHERE surahId = :s AND ayahNumber = :a LIMIT 1'
        );
        $stmt->execute([':s' => $surahId, ':a' => $ayahNumber]);
        $row = $stmt->fetch();
        if (!$row) {
            return null;
        }
        return $this->castAyahs([$row])[0];
    }

    private function getAyahsByIds(array $ayahIds): array
    {
        if (empty($ayahIds)) {
            return [];
        }
        $result = [];
        foreach (array_chunk($ayahIds, 800) as $chunk) {
            $placeholders = implode(',', array_fill(0, count($chunk), '?'));
            $stmt = $this->pdo->prepare(
                "SELECT id, surahId, ayahNumber, pageNumber, hizb, thumn FROM ayahs WHERE id IN ($placeholders) ORDER BY id ASC"
            );
            $stmt->execute(array_values($chunk));
            foreach ($this->castAyahs($stmt->fetchAll()) as $a) {
                $result[] = $a;
            }
        }
        return $result;
    }

    private function getAudioMappingsByAyahIds(array $ayahIds): array
    {
        if (empty($ayahIds)) {
            return [];
        }
        $map = [];
        foreach (array_chunk($ayahIds, 800) as $chunk) {
            $placeholders = implode(',', array_fill(0, count($chunk), '?'));
            $stmt = $this->pdo->prepare(
                "SELECT warshAyahId, mp3FileCode, sequenceOrder, hosaryStartMs, hosaryEndMs
                 FROM ayah_audio_map WHERE warshAyahId IN ($placeholders) ORDER BY sequenceOrder ASC"
            );
            $stmt->execute(array_values($chunk));
            foreach ($stmt->fetchAll() as $r) {
                $id = (int)$r['warshAyahId'];
                $map[$id] = [
                    'warshAyahId' => $id,
                    'mp3FileCode' => $r['mp3FileCode'],
                    'sequenceOrder' => (int)$r['sequenceOrder'],
                    'hosaryStartMs' => (int)$r['hosaryStartMs'],
                    'hosaryEndMs' => (int)$r['hosaryEndMs'],
                ];
            }
        }
        return $map;
    }

    private function getSurahsMap(): array
    {
        $map = [];
        foreach ($this->getAllSurahs() as $s) {
            $map[$s['id']] = $s;
        }
        return $map;
    }

    private function castWords(array $rows): array
    {
        return array_map(static function (array $r): array {
            return [
                'id' => (int)$r['id'],
                'ayahId' => (int)$r['ayahId'],
                'pageNumber' => (int)$r['pageNumber'],
                'lineNumber' => (int)$r['lineNumber'],
                'wordIndex' => (int)$r['wordIndex'],
                'textWarsh' => $r['textWarsh'],
                'textNormalized' => $r['textNormalized'],
            ];
        }, $rows);
    }

    private function castAyahs(array $rows): array
    {
        return array_map(static function (array $r): array {
            return [
                'id' => (int)$r['id'],
                'surahId' => (int)$r['surahId'],
                'ayahNumber' => (int)$r['ayahNumber'],
                'pageNumber' => (int)$r['pageNumber'],
                'hizb' => (int)$r['hizb'],
                'thumn' => (int)$r['thumn'],
            ];
        }, $rows);
    }
}

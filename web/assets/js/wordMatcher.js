// Portage exact de ArabicWarshNormalizer.kt et WordMatcher.kt
window.WarshMatcher = (() => {
    const DIACRITICS_RE = /[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]/g;
    const NON_ARABIC_RE = /[^\u0621-\u064A]/g;

    function normalize(text) {
        if (!text) return '';
        return text
            .replace(DIACRITICS_RE, '')
            .replace(/[أإآٱ]/g, 'ا')
            .replace(/ة/g, 'ه')
            .replace(/ى/g, 'ي')
            .replace(/ؤ/g, 'و')
            .replace(/ئ/g, 'ي')
            .replace(NON_ARABIC_RE, '')
            .trim();
    }

    function combineWithNaql(w1, w2) {
        const a = normalize(w1);
        const b = normalize(w2);
        if (!a || !b) return a + b;
        return b.startsWith('ا') ? a + b.slice(1) : a + b;
    }

    function indelCost(ch) {
        return (ch === 'ا' || ch === 'و' || ch === 'ي') ? 0.5 : 1.0;
    }

    function subCost(c1, c2) {
        if (c1 === c2) return 0.0;
        const a = c1 < c2 ? c1 : c2;
        const b = c1 < c2 ? c2 : c1;
        const pair = a + b;
        if (pair === 'تط' || pair === 'سص' || pair === 'دض' ||
            pair === 'ذز' || pair === 'ذظ' || pair === 'زظ' ||
            pair === 'حه' || pair === 'قك' ||
            pair === 'او' || pair === 'اي' || pair === 'وي') {
            return 0.4;
        }
        return 1.0;
    }

    function weightedLevenshtein(a, b) {
        const m = a.length;
        const n = b.length;
        let prev = new Float32Array(n + 1);
        for (let j = 1; j <= n; j++) prev[j] = prev[j - 1] + indelCost(b[j - 1]);
        let curr = new Float32Array(n + 1);

        for (let i = 1; i <= m; i++) {
            curr[0] = prev[0] + indelCost(a[i - 1]);
            for (let j = 1; j <= n; j++) {
                const sub = prev[j - 1] + subCost(a[i - 1], b[j - 1]);
                const del = prev[j] + indelCost(a[i - 1]);
                const ins = curr[j - 1] + indelCost(b[j - 1]);
                curr[j] = Math.min(sub, del, ins);
            }
            const tmp = prev; prev = curr; curr = tmp;
        }
        return prev[n];
    }

    function similarity(a, b, minThreshold = 0) {
        if (a === b) return 1.0;
        if (!a || !b) return 0.0;
        const maxLen = Math.max(a.length, b.length);
        if (minThreshold > 0 && 1.0 - (Math.abs(a.length - b.length) * 0.5 / maxLen) < minThreshold - 1e-4) {
            return 0.0;
        }
        const dist = weightedLevenshtein(a, b);
        return Math.max(0.0, Math.min(1.0, 1.0 - dist / maxLen));
    }

    function matchTranscript(words, currentIndex, transcript, threshold = 0.60, lookahead = 2) {
        const tokens = transcript.split(/\s+/).map(normalize).filter(Boolean);
        if (!tokens.length || currentIndex < 0 || currentIndex >= words.length) {
            return { updatedWords: words, nextCursorIndex: currentIndex, matchedAny: false, hadSkippedError: false };
        }

        const updated = words.map(w => ({ ...w }));
        let cursor = currentIndex;
        let matchedAny = false;
        let hadSkippedError = false;
        const naqlThreshold = Math.max(0.80, threshold);

        for (const token of tokens) {
            if (cursor >= updated.length) break;

            if (cursor + 1 < updated.length) {
                const w1 = normalize(updated[cursor].textNormalized || updated[cursor].textWarsh);
                const w2 = normalize(updated[cursor + 1].textNormalized || updated[cursor + 1].textWarsh);
                const naql = combineWithNaql(w1, w2);
                if (similarity(token, naql, naqlThreshold) >= naqlThreshold) {
                    updated[cursor].state = 'CORRECT';
                    updated[cursor + 1].state = 'CORRECT';
                    cursor += 2;
                    matchedAny = true;
                    continue;
                }
            }

            const maxLook = Math.min(cursor + lookahead, updated.length - 1);
            let matchedOffset = -1;
            for (let idx = cursor; idx <= maxLook; idx++) {
                const target = normalize(updated[idx].textNormalized || updated[idx].textWarsh);
                if (similarity(token, target, threshold) >= threshold) {
                    matchedOffset = idx;
                    break;
                }
            }

            if (matchedOffset >= 0) {
                for (let s = cursor; s < matchedOffset; s++) {
                    if (updated[s].state === 'HIDDEN') {
                        updated[s].state = 'ERROR';
                        hadSkippedError = true;
                    }
                }
                updated[matchedOffset].state = 'CORRECT';
                cursor = matchedOffset + 1;
                matchedAny = true;
            }
        }

        return { updatedWords: updated, nextCursorIndex: cursor, matchedAny, hadSkippedError };
    }

    function alignFullRecitation(words, transcript, threshold = 0.60) {
        const tokens = transcript.split(/\s+/).map(normalize).filter(Boolean);
        if (!words.length || !tokens.length) {
            return { updatedWords: words, nextCursorIndex: 0, matchedAny: false, hadSkippedError: false };
        }

        const expected = words.map(w => normalize(w.textNormalized || w.textWarsh));
        const n = expected.length;
        const m = tokens.length;
        const useBanded = n > 150 && m > 150;
        const bandHalf = useBanded ? Math.max(100, Math.floor(Math.max(n, m) / 3)) : Math.max(n, m) + 1;
        const NEG_INF = -1000000;
        const dp = Array.from({ length: n + 1 }, () => new Int32Array(m + 1).fill(NEG_INF));

        dp[0][0] = 0;
        for (let i = 1; i <= n; i++) {
            if (!useBanded || i <= bandHalf) dp[i][0] = dp[i - 1][0] - 1;
        }
        for (let j = 1; j <= m; j++) {
            if (!useBanded || j <= bandHalf) dp[0][j] = dp[0][j - 1] - 1;
        }

        const naqlThreshold = Math.max(0.80, threshold);
        const span = Math.min(n, m + Math.max(40, Math.floor(m / 3)));

        for (let j = 1; j <= m; j++) {
            const center = useBanded ? Math.floor((j * span) / m) : 0;
            const iStart = useBanded ? Math.max(1, center - bandHalf) : 1;
            const iEnd = useBanded ? Math.min(n, center + bandHalf) : n;
            const tok = tokens[j - 1];

            for (let i = iStart; i <= iEnd; i++) {
                const sim = similarity(expected[i - 1], tok, threshold);
                const diag = dp[i - 1][j - 1] + (sim >= threshold ? Math.floor(sim * 10) : -4);
                const up = dp[i - 1][j] - 2;
                const left = dp[i][j - 1] - 2;
                let best = Math.max(diag, up, left);

                if (i >= 2) {
                    const naql = combineWithNaql(expected[i - 2], expected[i - 1]);
                    const nSim = similarity(naql, tok, naqlThreshold);
                    if (nSim >= naqlThreshold) {
                        best = Math.max(best, dp[i - 2][j - 1] + Math.floor(nSim * 14));
                    }
                }
                dp[i][j] = best;
            }
        }

        let bestI = n;
        if (useBanded) {
            let bestScore = dp[n][m];
            for (let i = 1; i <= n; i++) {
                if (dp[i][m] > bestScore) {
                    bestScore = dp[i][m];
                    bestI = i;
                }
            }
        }

        const matched = new Array(n).fill(false);
        let i = bestI;
        let j = m;
        while (i > 0 && j > 0) {
            const cur = dp[i][j];
            const tok = tokens[j - 1];
            if (i >= 2) {
                const naql = combineWithNaql(expected[i - 2], expected[i - 1]);
                const nSim = similarity(naql, tok, naqlThreshold);
                if (nSim >= naqlThreshold && cur === dp[i - 2][j - 1] + Math.floor(nSim * 14)) {
                    matched[i - 1] = true;
                    matched[i - 2] = true;
                    i -= 2; j -= 1;
                    continue;
                }
            }
            const sim = similarity(expected[i - 1], tok, threshold);
            const diagStep = sim >= threshold ? Math.floor(sim * 10) : -4;
            if (cur === dp[i - 1][j - 1] + diagStep) {
                if (sim >= threshold) matched[i - 1] = true;
                i -= 1; j -= 1;
            } else if (cur === dp[i - 1][j] - 2) {
                i -= 1;
            } else {
                j -= 1;
            }
        }

        const lastMatchedIdx = matched.lastIndexOf(true);
        if (lastMatchedIdx < 0) {
            return { updatedWords: words, nextCursorIndex: 0, matchedAny: false, hadSkippedError: false };
        }

        let hadSkippedError = false;
        const updated = words.map((item, idx) => {
            if (matched[idx]) return { ...item, state: 'CORRECT', errorReason: null };
            if (idx < lastMatchedIdx) {
                hadSkippedError = true;
                return item.state === 'HINT' ? { ...item } : { ...item, state: 'ERROR' };
            }
            return { ...item };
        });

        return {
            updatedWords: updated,
            nextCursorIndex: Math.min(words.length, lastMatchedIdx + 1),
            matchedAny: true,
            hadSkippedError,
        };
    }

    return { normalize, combineWithNaql, matchTranscript, alignFullRecitation };
})();

// Portage exact de WarshTajwidHighlighter.kt et des utilitaires Warsh RTL
window.WarshTajwid = (() => {
    const QALQALAH = new Set(['ق', 'ط', 'ب', 'ج', 'د']);
    const IDGHAM_GHUNNAH = new Set(['ي', 'ن', 'م', 'و']);
    const IKHFA = new Set(['ت', 'ث', 'ج', 'د', 'ذ', 'ز', 'س', 'ش', 'ص', 'ض', 'ط', 'ظ', 'ف', 'ق', 'ك']);
    const TANWIN = new Set(['\u064B', '\u064C', '\u064D', '\u065E']);
    const VOWELS = new Set(['\u064E', '\u064F', '\u0650', '\u064B', '\u064C', '\u064D', '\u065E', '\u0670']);
    const WAQF_SYMBOLS = new Set(['\u06D2', '\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC', '\u06E9']);

    const BASMALA_TEXT = 'بِسْمِ اِ۬للَّهِ اِ۬لرَّحْمَٰنِ اِ۬لرَّحِيمِ';

    function isCombiningMark(ch) {
        if (WAQF_SYMBOLS.has(ch)) return false;
        const c = ch.charCodeAt(0);
        return (c >= 0x0610 && c <= 0x061A) ||
            (c >= 0x064B && c <= 0x065F) ||
            c === 0x0670 || c === 0x06DF || c === 0x06E2 ||
            c === 0x06E5 || c === 0x06E6 || c === 0x06E7 ||
            c === 0x06E8 || c === 0x06EA || c === 0x06EC;
    }

    function isArabicLetter(ch) {
        const c = ch.charCodeAt(0);
        return (c >= 0x0621 && c <= 0x064A) || c === 0x0671;
    }

    function tokenizeClusters(text) {
        const clusters = [];
        let i = 0;
        while (i < text.length) {
            const ch = text[i];
            if (WAQF_SYMBOLS.has(ch) || !isArabicLetter(ch)) {
                clusters.push({ raw: ch, baseChar: ch, marks: '', isStandalone: true });
                i++;
                continue;
            }
            const start = i;
            i++;
            let marks = '';
            while (i < text.length && isCombiningMark(text[i])) {
                marks += text[i];
                i++;
            }
            clusters.push({ raw: text.slice(start, i), baseChar: ch, marks, isStandalone: false });
        }
        return clusters;
    }

    function nextArabicCluster(clusters, fromIdx) {
        for (let i = fromIdx + 1; i < clusters.length; i++) {
            if (!clusters[i].isStandalone) return clusters[i];
        }
        return null;
    }

    function escapeHtml(s) {
        return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    }

    function colorizeHtml(text, enabled = true) {
        if (!text) return '';
        if (!enabled) return escapeHtml(text);

        const clusters = tokenizeClusters(text);
        let html = '';
        for (let idx = 0; idx < clusters.length; idx++) {
            const c = clusters[idx];
            if (c.isStandalone) {
                if (WAQF_SYMBOLS.has(c.baseChar)) {
                    html += `<span class="tw-waqf">${escapeHtml(c.raw)}</span>`;
                } else {
                    html += escapeHtml(c.raw);
                }
                continue;
            }

            const m = c.marks;
            const hasMaddah = m.includes('\u0653') || m.includes('\u06E5') || m.includes('\u06E6') || m.includes('\u06E7');
            const hasSilent = m.includes('\u06DF');
            const hasIqlab = m.includes('\u06E2');
            const hasShadda = m.includes('\u0651');
            const hasSukun = m.includes('\u0652');
            const hasTaqlil = m.includes('\u06EA') && c.baseChar !== 'ا';
            const hasWarshDot = m.includes('\u06EC') && c.baseChar !== 'ا';
            let hasTanwin = false;
            let hasVowel = false;
            for (const ch of m) {
                if (TANWIN.has(ch)) hasTanwin = true;
                if (VOWELS.has(ch)) hasVowel = true;
            }

            const nextC = nextArabicCluster(clusters, idx);
            const nextBase = nextC ? nextC.baseChar : null;

            let cls = '';
            if (hasSilent) cls = 'tw-silent';
            else if (hasMaddah) cls = 'tw-madd';
            else if (hasIqlab) cls = 'tw-ghunnah';
            else if (hasTaqlil || hasWarshDot) cls = 'tw-warsh';
            else if ((c.baseChar === 'ن' || c.baseChar === 'م') && hasShadda) cls = 'tw-ghunnah';
            else if (QALQALAH.has(c.baseChar) && hasSukun) cls = 'tw-qalqalah';
            else if ((hasTanwin || (c.baseChar === 'ن' && (hasSukun || !hasVowel))) &&
                nextBase && (IDGHAM_GHUNNAH.has(nextBase) || IKHFA.has(nextBase))) cls = 'tw-ghunnah';
            else if (c.baseChar === 'م' && (hasSukun || !hasVowel) &&
                (nextBase === 'م' || nextBase === 'ب')) cls = 'tw-ghunnah';

            html += cls ? `<span class="${cls}">${escapeHtml(c.raw)}</span>` : escapeHtml(c.raw);
        }
        return html;
    }

    function toArabicIndicDigits(num) {
        const digits = ['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'];
        return String(num).replace(/[0-9]/g, d => digits[Number(d)]);
    }

    function hilalSvg(mirrored = false) {
        const transform = mirrored ? 'transform="scale(-1,1)" style="transform-origin:center"' : '';
        return `<svg class="hilal-icon" viewBox="0 0 24 24" aria-hidden="true">
            <path ${transform} fill="currentColor" d="M13.5 2a9.8 9.8 0 0 0-9.5 10c0 5.5 4.3 10 9.5 10 2.6 0 5-1.1 6.7-2.9a8.1 8.1 0 0 1-3.2.6c-4.4 0-8-3.6-8-8.1 0-3.7 2.4-6.8 5.8-7.8A9.2 9.2 0 0 0 13.5 2z"/>
        </svg>`;
    }

    return {
        BASMALA_TEXT,
        colorizeHtml,
        toArabicIndicDigits,
        hilalSvg,
    };
})();

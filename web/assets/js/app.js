/* ==========================================================================
   مصحف ورش للحفظ الذكي - Main SPA Controller (Mushaf + Audio + Hifdh + AI)
   ========================================================================== */
(function () {
  'use strict';

  const STORAGE_KEYS = {
    theme: 'warsh_web_v1_theme',
    lastPage: 'warsh_web_v1_last_page',
    engineMode: 'warsh_web_v1_engine_mode',
    tajwidEnabled: 'warsh_web_v1_tajwid',
    precisionPct: 'warsh_web_v1_precision_pct',
    bookmarks: 'warsh_web_v1_bookmarks',
    customGeminiKey: 'warsh_web_v1_custom_gemini_key',
    customOpenRouterKey: 'warsh_web_v1_custom_openrouter_key',
    recentSessions: 'warsh_web_v1_sessions',
  };

  const ENGINE_LABELS = {
    GEMINI_CLOUD: 'Gemini ✨',
    OPENROUTER_FREE: 'OpenRouter مجاني 🌐',
    LOCAL_BROWSER: 'محلي 🎙️',
  };

  const THEME_ORDER = ['sepia', 'light', 'oled'];
  const THEME_LABELS = {
    sepia: 'ورقي',
    light: 'نهاري',
    oled: 'ليلي',
  };

  const state = {
    appMode: 'READING', // 'READING' | 'HIFDH'
    theme: loadStorage(STORAGE_KEYS.theme, 'sepia'),
    currentPage: clampPage(parseInt(loadStorage(STORAGE_KEYS.lastPage, '1'), 10) || 1),
    engineMode: loadStorage(STORAGE_KEYS.engineMode, ''),
    tajwidEnabled: loadStorage(STORAGE_KEYS.tajwidEnabled, 'true') !== 'false',
    precisionPct: parseInt(loadStorage(STORAGE_KEYS.precisionPct, '60'), 10) || 60,
    bookmarks: loadJsonStorage(STORAGE_KEYS.bookmarks, []),
    recentSessions: loadJsonStorage(STORAGE_KEYS.recentSessions, []),
    customGeminiKey: loadStorage(STORAGE_KEYS.customGeminiKey, ''),
    customOpenRouterKey: loadStorage(STORAGE_KEYS.customOpenRouterKey, ''),
    serverStatus: { hasGeminiKey: false, hasOpenRouterKey: false },

    indexData: null, // { surahs, hizbThumn }
    pageData: null,  // current Mushaf page JSON
    audioState: null,

    hifdh: {
      hasConfirmedRange: false,
      displayMode: 'EMPTY_PAGE', // 'EMPTY_PAGE' | 'FIRST_WORDS' | 'BLANKS'
      rangeParams: {
        mode: 'ayah',
        startPage: 1,
        endPage: 1,
        startSurahId: 1,
        startAyah: 1,
        endSurahId: 1,
        endAyah: 7,
        maxWords: '',
      },
      rangeData: null,
      words: [],
      cursorIndex: 0,
      isRecording: false,
      isPaused: false,
      isAnalyzing: false,
      durationSec: 0,
      liveTranscript: '',
      lastChunkTailTokens: [],
      interimConsumedCount: 0,
      srReceivedAny: false,
      liveFallbackActive: false,
      chunkCount: 0,
      chunkErrorCount: 0,
      chunkQueue: Promise.resolve(),
      lastWavUrl: null,
      errorWordAudioWindows: {}, // wordIdx -> { startMs, endMs }

      selectionMode: false,
      selAnchorIdx: null,
      selStartIdx: null,
      selEndIdx: null,
    },
  };

  /* ------------------------------------------------------------------------
     Storage & Utility Helpers
     ------------------------------------------------------------------------ */
  function loadStorage(key, fallback) {
    try {
      const val = localStorage.getItem(key);
      return val === null ? fallback : val;
    } catch (_) {
      return fallback;
    }
  }

  function saveStorage(key, val) {
    try {
      localStorage.setItem(key, String(val));
    } catch (_) {}
  }

  function loadJsonStorage(key, fallback) {
    try {
      const raw = localStorage.getItem(key);
      return raw ? JSON.parse(raw) : fallback;
    } catch (_) {
      return fallback;
    }
  }

  function clampPage(p) {
    if (!Number.isFinite(p)) return 1;
    return Math.max(1, Math.min(604, p));
  }

  function escapeHtml(str) {
    return String(str || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function arDigits(val) {
    return window.WarshTajwid.toArabicIndicDigits(val);
  }

  function formatTimer(sec) {
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return `${arDigits(String(m).padStart(2, '0'))}:${arDigits(String(s).padStart(2, '0'))}`;
  }

  let toastTimer = null;
  function showToast(msg, durationMs = 3200) {
    const el = document.getElementById('toast-msg');
    el.textContent = msg;
    el.classList.remove('hidden');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add('hidden'), durationMs);
  }

  function apiHeaders(extra = {}) {
    const headers = Object.assign({}, extra);
    if (state.customGeminiKey) headers['X-Custom-Gemini-Key'] = state.customGeminiKey;
    if (state.customOpenRouterKey) headers['X-Custom-OpenRouter-Key'] = state.customOpenRouterKey;
    return headers;
  }

  async function apiGet(url) {
    const res = await fetch(url, { headers: apiHeaders() });
    const json = await res.json();
    if (!res.ok || !json.ok) {
      throw new Error(json.error || `HTTP ${res.status}`);
    }
    return json;
  }

  async function apiPost(url, body) {
    const res = await fetch(url, {
      method: 'POST',
      headers: apiHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(body),
    });
    const json = await res.json();
    if (!res.ok || !json.ok) {
      throw new Error(json.error || `HTTP ${res.status}`);
    }
    return json;
  }

  /* ------------------------------------------------------------------------
     Modal Management
     ------------------------------------------------------------------------ */
  function openModal(htmlContent) {
    const backdrop = document.getElementById('modal-backdrop');
    const sheet = document.getElementById('modal-sheet');
    sheet.innerHTML = htmlContent;
    backdrop.classList.remove('hidden');
    return sheet;
  }

  function closeModal() {
    document.getElementById('modal-backdrop').classList.add('hidden');
    document.getElementById('modal-sheet').innerHTML = '';
  }

  /* ------------------------------------------------------------------------
     Theme, Top Bar & Startup Screen
     ------------------------------------------------------------------------ */
  function applyTheme(theme) {
    state.theme = THEME_ORDER.includes(theme) ? theme : 'sepia';
    saveStorage(STORAGE_KEYS.theme, state.theme);
    document.body.classList.remove('theme-sepia', 'theme-light', 'theme-oled');
    document.body.classList.add(`theme-${state.theme}`);
    document.getElementById('theme-label').textContent = THEME_LABELS[state.theme];
  }

  function cycleTheme() {
    const nextIdx = (THEME_ORDER.indexOf(state.theme) + 1) % THEME_ORDER.length;
    applyTheme(THEME_ORDER[nextIdx]);
  }

  function updateTajwidButton() {
    const btn = document.getElementById('btn-tajwid');
    btn.classList.toggle('active', state.tajwidEnabled);
    document.getElementById('tajwid-status-text').textContent = state.tajwidEnabled
      ? 'التجويد ✓'
      : 'التجويد';
  }

  function updateEngineButton() {
    const label = ENGINE_LABELS[state.engineMode] || 'اختر المحرك';
    document.getElementById('current-engine-label').textContent = label;
  }

  async function refreshServerStatus() {
    try {
      const data = await apiGet('./api/speech.php?action=status');
      state.serverStatus = {
        hasGeminiKey: Boolean(data.hasGeminiKey),
        hasOpenRouterKey: Boolean(data.hasOpenRouterKey),
      };
      const badgeEl = document.getElementById('server-key-badges');
      if (badgeEl) {
        const g = state.serverStatus.hasGeminiKey ? 'Gemini ✓' : 'Gemini ✗';
        const o = state.serverStatus.hasOpenRouterKey ? 'OpenRouter ✓' : 'OpenRouter ✗';
        badgeEl.innerHTML = `<span class="badge ${state.serverStatus.hasGeminiKey ? '' : 'neutral'}">${g}</span> <span class="badge ${state.serverStatus.hasOpenRouterKey ? '' : 'neutral'}">${o}</span>`;
      }
    } catch (_) {
      const badgeEl = document.getElementById('server-key-badges');
      if (badgeEl) badgeEl.textContent = 'غير متاح';
    }
  }

  function showStartupOverlay(allowDismiss = false) {
    const overlay = document.getElementById('startup-overlay');
    document.getElementById('input-custom-gemini').value = state.customGeminiKey;
    document.getElementById('input-custom-openrouter').value = state.customOpenRouterKey;
    document.getElementById('startup-dismiss-wrap').classList.toggle('hidden', !allowDismiss);
    overlay.classList.remove('hidden');
    refreshServerStatus();
  }

  function selectEngineMode(mode) {
    state.engineMode = mode;
    saveStorage(STORAGE_KEYS.engineMode, mode);
    updateEngineButton();
    document.getElementById('startup-overlay').classList.add('hidden');
    showToast(`تم تفعيل: ${ENGINE_LABELS[mode] || mode}`);
  }

  /* ------------------------------------------------------------------------
     Mushaf Reading Mode (604 Pages, Swipe, Hilal Banners, Tajwid)
     ------------------------------------------------------------------------ */
  function checkBasmalaTextStartsWord(textNormalized) {
    const norm = (textNormalized || '').trim();
    return norm.startsWith('بسم الله') || norm.startsWith('بسم الل');
  }

  function cleanSurahTokenMarkers(text) {
    // Strip standalone ayah-number glyphs if already rendered separately in Hifdh,
    // or format them nicely in Mushaf.
    return String(text || '');
  }

  async function loadPage(pageNum) {
    const target = clampPage(pageNum);
    state.currentPage = target;
    saveStorage(STORAGE_KEYS.lastPage, target);

    const container = document.getElementById('mushaf-content');
    container.innerHTML = '<p style="text-align:center;color:var(--muted);">جاري تحميل الصفحة...</p>';

    try {
      const res = await apiGet(`./api/page.php?page=${target}`);
      state.pageData = res.data;
      renderReadingPage();
    } catch (err) {
      container.innerHTML = `<p style="text-align:center;color:var(--error);">تعذر تحميل الصفحة: ${escapeHtml(err.message)}</p>`;
    }
  }

  function buildSurahBannerHtml(surahInfo) {
    const hilalR = window.WarshTajwid.hilalSvg(false);
    const hilalL = window.WarshTajwid.hilalSvg(true);
    const ayahCountStr = surahInfo && surahInfo.ayahCountWarsh
      ? `(${arDigits(surahInfo.ayahCountWarsh)} آية)`
      : '';
    return `
      <div class="surah-banner">
        ${hilalR}
        <div class="surah-banner-title">سورة ${escapeHtml(surahInfo ? surahInfo.nameAr : '')} <span style="font-size:0.85rem;font-weight:500;">${ayahCountStr}</span></div>
        ${hilalL}
      </div>
    `;
  }

  function renderReadingPage() {
    const page = state.pageData;
    if (!page) return;

    // Header meta strip
    const surahLabel = (page.surahNames || []).map((n) => `سورة ${escapeHtml(n)}`).join(' • ');
    document.getElementById('meta-surah-names').innerHTML = `<strong>${surahLabel || 'المصحف'}</strong>`;
    const firstAyah = page.ayahs && page.ayahs[0];
    document.getElementById('meta-hizb-info').textContent = firstAyah
      ? `الحزب ${arDigits(firstAyah.hizb)} • الثمن ${arDigits(firstAyah.thumn)}`
      : '';
    document.getElementById('meta-page-num').textContent = `صفحة ${arDigits(page.pageNumber)} / ${arDigits(604)}`;
    document.getElementById('footer-page-indicator').textContent = `${arDigits(page.pageNumber)} / ${arDigits(604)}`;
    document.getElementById('btn-prev-page').disabled = page.pageNumber <= 1;
    document.getElementById('btn-next-page').disabled = page.pageNumber >= 604;

    const ayahById = new Map();
    for (const a of page.ayahs || []) {
      ayahById.set(a.id, a);
    }

    const activeAyahId = state.audioState ? state.audioState.activeAyahId : null;
    const shownSurahBanners = new Set();
    let htmlParts = [];

    for (const line of page.lines || []) {
      let currentLineWordsHtml = [];

      const flushLine = () => {
        if (currentLineWordsHtml.length > 0) {
          htmlParts.push(`<div class="mushaf-line">${currentLineWordsHtml.join('')}</div>`);
          currentLineWordsHtml = [];
        }
      };

      for (const word of line.words || []) {
        const ayah = ayahById.get(word.ayahId);
        if (ayah && ayah.ayahNumber === 1 && !shownSurahBanners.has(ayah.surahId)) {
          // Verify this is the first word of ayah 1 on this page
          const surahInfo = (page.surahsById && page.surahsById[ayah.surahId]) || null;
          shownSurahBanners.add(ayah.surahId);
          flushLine();
          htmlParts.push(buildSurahBannerHtml(surahInfo));
          if (ayah.surahId !== 9 && !checkBasmalaTextStartsWord(word.textNormalized)) {
            const basmalaHtml = window.WarshTajwid.colorizeHtml(
              window.WarshTajwid.BASMALA_TEXT,
              state.tajwidEnabled
            );
            htmlParts.push(`<div class="basmala-line">${basmalaHtml}</div>`);
          }
        }

        const isActive = activeAyahId && activeAyahId === word.ayahId;
        const coloredWord = window.WarshTajwid.colorizeHtml(
          cleanSurahTokenMarkers(word.textWarsh),
          state.tajwidEnabled
        );
        currentLineWordsHtml.push(
          `<span class="ayah-word ${isActive ? 'active-audio' : ''}" data-ayah-id="${word.ayahId}">${coloredWord}</span>`
        );
        const lastWordId = page.lastWordIds && page.lastWordIds[word.ayahId];
        if (ayah && lastWordId && word.id === lastWordId) {
          currentLineWordsHtml.push(
            `<span class="ayah-end-marker" title="الآية ${arDigits(ayah.ayahNumber)}">﴿${arDigits(ayah.ayahNumber)}﴾</span>`
          );
        }
      }

      flushLine();
    }

    const container = document.getElementById('mushaf-content');
    container.innerHTML = htmlParts.join('') || '<p style="text-align:center;">لا توجد بيانات في هذه الصفحة.</p>';

    // Attach tap/click handlers on words to open Ayah Action Sheet
    container.querySelectorAll('.ayah-word').forEach((el) => {
      el.addEventListener('click', () => {
        const ayahId = parseInt(el.getAttribute('data-ayah-id'), 10);
        const ayah = ayahById.get(ayahId);
        if (ayah) openAyahActionSheet(ayah);
      });
    });
  }

  function openAyahActionSheet(ayah) {
    const page = state.pageData;
    const surahInfo = (page && page.surahsById && page.surahsById[ayah.surahId]) || {
      id: ayah.surahId,
      nameAr: '',
      ayahCountWarsh: 7,
    };

    const sheet = openModal(`
      <div class="modal-header">
        <h3>سورة ${escapeHtml(surahInfo.nameAr)} — الآية ${arDigits(ayah.ayahNumber)}</h3>
        <button type="button" class="icon-btn" data-close-modal>✕</button>
      </div>
      <div style="display:flex;flex-direction:column;gap:10px;">
        <button type="button" id="act-ayah-play" class="icon-btn primary" style="justify-content:flex-start;padding:12px;">
          🔊 الاستماع من هذه الآية
        </button>
        <button type="button" id="act-ayah-bookmark" class="icon-btn" style="justify-content:flex-start;padding:12px;">
          🔖 حفظ علامة مرجعية في المفضلة
        </button>
        <button type="button" id="act-ayah-hifdh" class="icon-btn" style="justify-content:flex-start;padding:12px;">
          🎯 اختبار الحفظ من هذه الآية
        </button>
      </div>
    `);

    sheet.querySelector('[data-close-modal]').addEventListener('click', closeModal);
    sheet.querySelector('#act-ayah-play').addEventListener('click', () => {
      closeModal();
      window.WarshAudio.playAyahs(page.ayahs, page.audioMap, ayah.id);
    });
    sheet.querySelector('#act-ayah-bookmark').addEventListener('click', () => {
      addBookmark(ayah, surahInfo.nameAr);
      closeModal();
    });
    sheet.querySelector('#act-ayah-hifdh').addEventListener('click', () => {
      closeModal();
      state.hifdh.rangeParams = {
        mode: 'ayah',
        startPage: page.pageNumber,
        endPage: page.pageNumber,
        startSurahId: ayah.surahId,
        startAyah: ayah.ayahNumber,
        endSurahId: ayah.surahId,
        endAyah: surahInfo.ayahCountWarsh || ayah.ayahNumber,
        maxWords: '',
      };
      switchAppMode('HIFDH');
      openHifdhRangeSheet();
    });
  }

  function addBookmark(ayah, surahNameAr) {
    const entry = {
      id: `${ayah.pageNumber}_${ayah.id}`,
      pageNumber: ayah.pageNumber,
      ayahId: ayah.id,
      surahId: ayah.surahId,
      ayahNumber: ayah.ayahNumber,
      surahNameAr: surahNameAr || '',
      createdAt: new Date().toLocaleDateString('ar'),
    };
    state.bookmarks = [
      entry,
      ...state.bookmarks.filter((b) => b.id !== entry.id),
    ].slice(0, 50);
    saveStorage(STORAGE_KEYS.bookmarks, JSON.stringify(state.bookmarks));
    showToast(`تم حفظ العلامة: سورة ${surahNameAr} آية ${arDigits(ayah.ayahNumber)}`);
  }

  /* ------------------------------------------------------------------------
     Index Sheet Modal (4 Tabs: Surahs, Pages, Hizb/Thumn, Bookmarks)
     ------------------------------------------------------------------------ */
  async function ensureIndexData() {
    if (state.indexData) return state.indexData;
    const res = await apiGet('./api/index_data.php');
    state.indexData = res.data;
    return state.indexData;
  }

  async function openIndexSheet(initialTab = 'surahs') {
    const sheet = openModal(`
      <div class="modal-header">
        <h3>فهرس المصحف (ورش)</h3>
        <button type="button" class="icon-btn" data-close-modal>✕</button>
      </div>
      <div class="tabs-row">
        <button type="button" class="tab-btn ${initialTab === 'surahs' ? 'active' : ''}" data-idx-tab="surahs">السور</button>
        <button type="button" class="tab-btn ${initialTab === 'pages' ? 'active' : ''}" data-idx-tab="pages">الصفحات</button>
        <button type="button" class="tab-btn ${initialTab === 'hizb' ? 'active' : ''}" data-idx-tab="hizb">الأحزاب</button>
        <button type="button" class="tab-btn ${initialTab === 'bookmarks' ? 'active' : ''}" data-idx-tab="bookmarks">المفضلة</button>
      </div>
      <input id="idx-search-input" type="search" class="form-input" placeholder="ابحث عن سورة أو رقم صفحة...">
      <div id="idx-list" class="index-list"><p style="text-align:center;color:var(--muted);">جاري التحميل...</p></div>
    `);

    sheet.querySelector('[data-close-modal]').addEventListener('click', closeModal);

    let activeTab = initialTab;
    let indexData;
    try {
      indexData = await ensureIndexData();
    } catch (err) {
      sheet.querySelector('#idx-list').innerHTML = `<p style="color:var(--error);">${escapeHtml(err.message)}</p>`;
      return;
    }

    const searchEl = sheet.querySelector('#idx-search-input');
    const listEl = sheet.querySelector('#idx-list');

    function renderTab() {
      const q = window.WarshMatcher.normalize(searchEl.value || '').trim();
      const rawQ = (searchEl.value || '').trim();

      if (activeTab === 'surahs') {
        searchEl.classList.remove('hidden');
        const rows = indexData.surahs.filter((s) => {
          if (!q && !rawQ) return true;
          const normName = window.WarshMatcher.normalize(s.nameAr);
          return normName.includes(q) || String(s.id) === rawQ || String(s.startPage) === rawQ;
        });
        listEl.innerHTML = rows
          .map(
            (s) => `
          <button type="button" class="index-item" data-jump-page="${s.startPage}">
            <span><strong>${arDigits(s.id)}. سورة ${escapeHtml(s.nameAr)}</strong> <small style="color:var(--muted);">(${arDigits(s.ayahCountWarsh)} آية)</small></span>
            <span class="badge neutral">صفحة ${arDigits(s.startPage)}</span>
          </button>`
          )
          .join('');
      } else if (activeTab === 'pages') {
        searchEl.classList.remove('hidden');
        const items = [];
        for (let p = 1; p <= 604; p++) {
          if (rawQ && !String(p).includes(rawQ)) continue;
          items.push(`
            <button type="button" class="index-item" data-jump-page="${p}">
              <span><strong>صفحة ${arDigits(p)}</strong></span>
              <span class="badge neutral">${p === state.currentPage ? 'الحالية' : 'انتقال'}</span>
            </button>`);
        }
        listEl.innerHTML = items.join('') || '<p style="text-align:center;">لا توجد صفحة مطابقة.</p>';
      } else if (activeTab === 'hizb') {
        searchEl.classList.remove('hidden');
        const rows = indexData.hizbThumn.filter((h) => {
          if (!rawQ) return true;
          return String(h.hizb).includes(rawQ) || String(h.startPage).includes(rawQ);
        });
        listEl.innerHTML = rows
          .map(
            (h) => `
          <button type="button" class="index-item" data-jump-page="${h.startPage}">
            <span><strong>الحزب ${arDigits(h.hizb)}</strong> — الثمن ${arDigits(h.thumn)}</span>
            <span class="badge neutral">صفحة ${arDigits(h.startPage)}</span>
          </button>`
          )
          .join('');
      } else if (activeTab === 'bookmarks') {
        searchEl.classList.add('hidden');
        if (state.bookmarks.length === 0) {
          listEl.innerHTML = '<p style="text-align:center;color:var(--muted);">لا توجد علامات مرجعية محفوظة بعد. اضغط على أي آية في المصحف لحفظ علامة.</p>';
        } else {
          listEl.innerHTML = state.bookmarks
            .map(
              (b) => `
            <div class="index-item">
              <button type="button" style="flex:1;text-align:right;" data-jump-page="${b.pageNumber}">
                <strong>سورة ${escapeHtml(b.surahNameAr)} — الآية ${arDigits(b.ayahNumber)}</strong>
                <div style="font-size:0.78rem;color:var(--muted);">صفحة ${arDigits(b.pageNumber)} • ${escapeHtml(b.createdAt)}</div>
              </button>
              <button type="button" class="icon-btn" data-del-bookmark="${escapeHtml(b.id)}" title="حذف">🗑️</button>
            </div>`
            )
            .join('');
        }
      }

      listEl.querySelectorAll('[data-jump-page]').forEach((btn) => {
        btn.addEventListener('click', () => {
          const p = parseInt(btn.getAttribute('data-jump-page'), 10);
          closeModal();
          switchAppMode('READING');
          loadPage(p);
        });
      });

      listEl.querySelectorAll('[data-del-bookmark]').forEach((btn) => {
        btn.addEventListener('click', () => {
          const id = btn.getAttribute('data-del-bookmark');
          state.bookmarks = state.bookmarks.filter((b) => b.id !== id);
          saveStorage(STORAGE_KEYS.bookmarks, JSON.stringify(state.bookmarks));
          renderTab();
        });
      });
    }

    sheet.querySelectorAll('[data-idx-tab]').forEach((btn) => {
      btn.addEventListener('click', () => {
        activeTab = btn.getAttribute('data-idx-tab');
        sheet.querySelectorAll('[data-idx-tab]').forEach((b) => b.classList.toggle('active', b === btn));
        renderTab();
      });
    });

    searchEl.addEventListener('input', renderTab);
    renderTab();
  }

  /* ------------------------------------------------------------------------
     Tajwid Legend Modal
     ------------------------------------------------------------------------ */
  function openTajwidModal() {
    const sheet = openModal(`
      <div class="modal-header">
        <h3>ألوان أحكام التجويد (رواية ورش)</h3>
        <button type="button" class="icon-btn" data-close-modal>✕</button>
      </div>
      <div style="display:flex;align-items:center;justify-content:space-between;padding:8px 12px;background:var(--bg);border-radius:var(--radius-sm);border:1px solid var(--border);">
        <span style="font-weight:700;">تفعيل تلوين التجويد في المصحف والحفظ</span>
        <button type="button" id="modal-toggle-tajwid" class="icon-btn primary">
          ${state.tajwidEnabled ? 'مُفعّل ✓ (اضغط للإيقاف)' : 'معطّل ✗ (اضغط للتفعيل)'}
        </button>
      </div>
      <div style="display:flex;flex-direction:column;gap:8px;">
        <div class="legend-item"><span class="legend-swatch" style="background:var(--tw-madd);"></span><div><strong>المدود والمد اللازم</strong><div style="font-size:0.8rem;color:var(--muted);">علامة المد (~) والمد المتصل والمنفصل والبدل عند ورش</div></div></div>
        <div class="legend-item"><span class="legend-swatch" style="background:var(--tw-ghunnah);"></span><div><strong>الغنة والإدغام والإخفاء</strong><div style="font-size:0.8rem;color:var(--muted);">النون والميم المشددتان (نّ / مّ) والتنوين والغنة</div></div></div>
        <div class="legend-item"><span class="legend-swatch" style="background:var(--tw-qalqalah);"></span><div><strong>القلقلة</strong><div style="font-size:0.8rem;color:var(--muted);">حروف قطب جد الساكنة</div></div></div>
        <div class="legend-item"><span class="legend-swatch" style="background:var(--tw-warsh);"></span><div><strong>خصائص ورش (الإمالة / الصلة / النقل)</strong><div style="font-size:0.8rem;color:var(--muted);">علامات النقطة تحت الياء/الألف والنقل والتسهيل في رسم ورش</div></div></div>
        <div class="legend-item"><span class="legend-swatch" style="background:var(--tw-silent);"></span><div><strong>حروف لا تُنطق / همزة الوصل</strong><div style="font-size:0.8rem;color:var(--muted);">الألف الفارقة وما سقط وصلاً</div></div></div>
        <div class="legend-item"><span class="legend-swatch" style="background:var(--tw-waqf);"></span><div><strong>علامات الوقف</strong><div style="font-size:0.8rem;color:var(--muted);">علامات الوقف اللازم والجائز والأولى في مصحف ورش</div></div></div>
      </div>
    `);
    sheet.querySelector('[data-close-modal]').addEventListener('click', closeModal);
    sheet.querySelector('#modal-toggle-tajwid').addEventListener('click', () => {
      state.tajwidEnabled = !state.tajwidEnabled;
      saveStorage(STORAGE_KEYS.tajwidEnabled, String(state.tajwidEnabled));
      updateTajwidButton();
      renderReadingPage();
      if (state.hifdh.hasConfirmedRange) renderHifdhWords();
      closeModal();
    });
  }

  /* ------------------------------------------------------------------------
     Switch Between Reading & Hifdh Modes
     ------------------------------------------------------------------------ */
  function switchAppMode(mode) {
    state.appMode = mode;
    const isReading = mode === 'READING';
    document.getElementById('reading-view').classList.toggle('hidden', !isReading);
    document.getElementById('hifdh-view').classList.toggle('hidden', isReading);
    const readBtn = document.getElementById('btn-mode-reading');
    const hifdhBtn = document.getElementById('btn-mode-hifdh');
    readBtn.classList.toggle('active', isReading);
    readBtn.setAttribute('aria-selected', String(isReading));
    hifdhBtn.classList.toggle('active', !isReading);
    hifdhBtn.setAttribute('aria-selected', String(!isReading));

    if (!isReading && !state.hifdh.hasConfirmedRange) {
      // Pre-fill default range from current reading page's first Surah!
      const p = state.pageData;
      if (p && p.ayahs && p.ayahs.length > 0) {
        const firstA = p.ayahs[0];
        const lastA = p.ayahs[p.ayahs.length - 1];
        const sInfo = (p.surahsById && p.surahsById[firstA.surahId]) || null;
        state.hifdh.rangeParams = {
          mode: 'ayah',
          startPage: p.pageNumber,
          endPage: p.pageNumber,
          startSurahId: firstA.surahId,
          startAyah: firstA.ayahNumber,
          endSurahId: lastA.surahId,
          endAyah: sInfo ? sInfo.ayahCountWarsh : lastA.ayahNumber,
          maxWords: '',
        };
      }
      updateHifdhRangeVisibility();
      openHifdhRangeSheet();
    }
  }

  function updateHifdhRangeVisibility() {
    const ok = state.hifdh.hasConfirmedRange;
    document.getElementById('hifdh-lock-card').classList.toggle('hidden', ok);
    document.getElementById('hifdh-canvas').classList.toggle('hidden', !ok);
    document.getElementById('btn-rec-toggle').disabled = !ok;
  }

  /* ------------------------------------------------------------------------
     Hifdh Range Selection Sheet (Select2 Searchable Surah + Precision %)
     ------------------------------------------------------------------------ */
  function createSelect2SurahControl(containerEl, surahs, initialId, onChange) {
    let selectedSurah = surahs.find((s) => s.id === initialId) || surahs[0];

    containerEl.innerHTML = `
      <div class="select2-container">
        <button type="button" class="select2-trigger">
          <span class="s2-label">${arDigits(selectedSurah.id)}. سورة ${escapeHtml(selectedSurah.nameAr)}</span>
          <span>▾</span>
        </button>
        <div class="select2-dropdown hidden">
          <input type="search" class="form-input s2-search" placeholder="ابحث عن السورة بالاسم أو الرقم...">
          <div class="select2-list"></div>
        </div>
      </div>
    `;

    const trigger = containerEl.querySelector('.select2-trigger');
    const labelEl = containerEl.querySelector('.s2-label');
    const dropdown = containerEl.querySelector('.select2-dropdown');
    const searchEl = containerEl.querySelector('.s2-search');
    const listEl = containerEl.querySelector('.select2-list');

    function renderOptions() {
      const q = window.WarshMatcher.normalize(searchEl.value || '').trim();
      const rawQ = (searchEl.value || '').trim();
      const filtered = surahs.filter((s) => {
        if (!q && !rawQ) return true;
        return (
          window.WarshMatcher.normalize(s.nameAr).includes(q) ||
          String(s.id) === rawQ ||
          String(s.startPage) === rawQ
        );
      });
      listEl.innerHTML = filtered
        .map(
          (s) => `
        <button type="button" class="select2-option ${s.id === selectedSurah.id ? 'active' : ''}" data-s2-id="${s.id}">
          <span>${arDigits(s.id)}. سورة ${escapeHtml(s.nameAr)}</span>
          <small style="color:var(--muted);">ص ${arDigits(s.startPage)} • ${arDigits(s.ayahCountWarsh)} آية</small>
        </button>`
        )
        .join('');

      listEl.querySelectorAll('[data-s2-id]').forEach((btn) => {
        btn.addEventListener('click', () => {
          const id = parseInt(btn.getAttribute('data-s2-id'), 10);
          selectedSurah = surahs.find((s) => s.id === id) || selectedSurah;
          labelEl.textContent = `${arDigits(selectedSurah.id)}. سورة ${selectedSurah.nameAr}`;
          dropdown.classList.add('hidden');
          onChange(selectedSurah);
        });
      });
    }

    trigger.addEventListener('click', () => {
      const wasHidden = dropdown.classList.contains('hidden');
      document.querySelectorAll('.select2-dropdown').forEach((d) => d.classList.add('hidden'));
      if (wasHidden) {
        dropdown.classList.remove('hidden');
        searchEl.value = '';
        renderOptions();
        setTimeout(() => searchEl.focus(), 40);
      }
    });

    searchEl.addEventListener('input', renderOptions);

    return {
      getSelected: () => selectedSurah,
    };
  }

  async function openHifdhRangeSheet() {
    let indexData;
    try {
      indexData = await ensureIndexData();
    } catch (err) {
      showToast(`تعذر تحميل قائمة السور: ${err.message}`);
      return;
    }

    const rp = state.hifdh.rangeParams;
    const sheet = openModal(`
      <div class="modal-header">
        <h3>تحديد نطاق الحفظ والتسميع</h3>
        <button type="button" class="icon-btn" data-close-modal>✕</button>
      </div>

      <div class="tabs-row" style="grid-template-columns:1fr 1fr;">
        <button type="button" class="tab-btn ${rp.mode === 'ayah' ? 'active' : ''}" data-rng-mode="ayah">بالسورة والآيات</button>
        <button type="button" class="tab-btn ${rp.mode === 'page' ? 'active' : ''}" data-rng-mode="page">بصفحات المصحف</button>
      </div>

      <div id="rng-ayah-fields" class="${rp.mode === 'ayah' ? '' : 'hidden'}" style="display:flex;flex-direction:column;gap:10px;">
        <div class="form-field">
          <label>سورة البداية</label>
          <div id="s2-start-surah"></div>
        </div>
        <div class="form-grid-2">
          <div class="form-field">
            <label for="inp-start-ayah">من الآية رقم</label>
            <input id="inp-start-ayah" type="number" min="1" class="form-input" value="${rp.startAyah}">
          </div>
          <div class="form-field">
            <label for="inp-end-ayah">إلى الآية رقم</label>
            <input id="inp-end-ayah" type="number" min="1" class="form-input" value="${rp.endAyah}">
          </div>
        </div>
        <div class="form-field">
          <label>سورة النهاية</label>
          <div id="s2-end-surah"></div>
        </div>
      </div>

      <div id="rng-page-fields" class="${rp.mode === 'page' ? '' : 'hidden'}" style="display:flex;flex-direction:column;gap:10px;">
        <div class="form-grid-2">
          <div class="form-field">
            <label for="inp-start-page">من صفحة (١ - ٦٠٤)</label>
            <input id="inp-start-page" type="number" min="1" max="604" class="form-input" value="${rp.startPage}">
          </div>
          <div class="form-field">
            <label for="inp-end-page">إلى صفحة (١ - ٦٠٤)</label>
            <input id="inp-end-page" type="number" min="1" max="604" class="form-input" value="${rp.endPage}">
          </div>
        </div>
      </div>

      <div class="form-grid-2">
        <div class="form-field">
          <label for="inp-max-words">الحد الأقصى للكلمات (اختياري)</label>
          <input id="inp-max-words" type="number" min="5" max="1500" class="form-input" placeholder="كل النطاق" value="${escapeHtml(rp.maxWords || '')}">
        </div>
        <div class="form-field">
          <label for="sel-precision">دقة تصحيح النموذج</label>
          <select id="sel-precision" class="form-select">
            <option value="60" ${state.precisionPct === 60 ? 'selected' : ''}>60% (الافتراضي المتوازن)</option>
            <option value="70" ${state.precisionPct === 70 ? 'selected' : ''}>70% (دقة متوسطة)</option>
            <option value="80" ${state.precisionPct === 80 ? 'selected' : ''}>80% (دقة عالية)</option>
            <option value="90" ${state.precisionPct === 90 ? 'selected' : ''}>90% (دقة صارمة جداً)</option>
          </select>
        </div>
      </div>

      <button type="button" id="btn-confirm-range" class="icon-btn primary" style="padding:12px;font-size:1rem;justify-content:center;">
        تطبيق النطاق والبدء
      </button>
    `);

    sheet.querySelector('[data-close-modal]').addEventListener('click', closeModal);

    let rngMode = rp.mode;
    const ayahFields = sheet.querySelector('#rng-ayah-fields');
    const pageFields = sheet.querySelector('#rng-page-fields');
    const startAyahEl = sheet.querySelector('#inp-start-ayah');
    const endAyahEl = sheet.querySelector('#inp-end-ayah');

    const startCtrl = createSelect2SurahControl(
      sheet.querySelector('#s2-start-surah'),
      indexData.surahs,
      rp.startSurahId,
      (surah) => {
        startAyahEl.value = 1;
        endCtrlObj = createSelect2SurahControl(
          sheet.querySelector('#s2-end-surah'),
          indexData.surahs,
          surah.id,
          (endS) => {
            endAyahEl.value = endS.ayahCountWarsh;
          }
        );
        endAyahEl.value = surah.ayahCountWarsh;
      }
    );

    let endCtrlObj = createSelect2SurahControl(
      sheet.querySelector('#s2-end-surah'),
      indexData.surahs,
      rp.endSurahId,
      (endS) => {
        endAyahEl.value = endS.ayahCountWarsh;
      }
    );

    sheet.querySelectorAll('[data-rng-mode]').forEach((btn) => {
      btn.addEventListener('click', () => {
        rngMode = btn.getAttribute('data-rng-mode');
        sheet.querySelectorAll('[data-rng-mode]').forEach((b) => b.classList.toggle('active', b === btn));
        ayahFields.classList.toggle('hidden', rngMode !== 'ayah');
        pageFields.classList.toggle('hidden', rngMode !== 'page');
      });
    });

    sheet.querySelector('#btn-confirm-range').addEventListener('click', async () => {
      const startSurah = startCtrl.getSelected();
      const endSurah = endCtrlObj.getSelected();
      const nextParams = {
        mode: rngMode,
        startPage: clampPage(parseInt(sheet.querySelector('#inp-start-page').value, 10) || state.currentPage),
        endPage: clampPage(parseInt(sheet.querySelector('#inp-end-page').value, 10) || state.currentPage),
        startSurahId: startSurah.id,
        startAyah: Math.max(1, parseInt(startAyahEl.value, 10) || 1),
        endSurahId: endSurah.id,
        endAyah: Math.max(1, parseInt(endAyahEl.value, 10) || endSurah.ayahCountWarsh),
        maxWords: (sheet.querySelector('#inp-max-words').value || '').trim(),
      };

      if (nextParams.mode === 'page' && nextParams.endPage < nextParams.startPage) {
        nextParams.endPage = nextParams.startPage;
      }

      const precision = parseInt(sheet.querySelector('#sel-precision').value, 10) || 60;
      state.precisionPct = precision;
      saveStorage(STORAGE_KEYS.precisionPct, precision);

      const confirmBtn = sheet.querySelector('#btn-confirm-range');
      confirmBtn.disabled = true;
      confirmBtn.textContent = 'جاري تحميل كلمات النطاق...';

      try {
        const qs = new URLSearchParams({
          mode: nextParams.mode,
          startPage: String(nextParams.startPage),
          endPage: String(nextParams.endPage),
          startSurahId: String(nextParams.startSurahId),
          startAyah: String(nextParams.startAyah),
          endSurahId: String(nextParams.endSurahId),
          endAyah: String(nextParams.endAyah),
          maxWords: nextParams.maxWords,
        });
        const res = await apiGet(`./api/range.php?${qs.toString()}`);
        applyConfirmedHifdhRange(nextParams, res.data);
        closeModal();
      } catch (err) {
        showToast(`تعذر تحميل النطاق: ${err.message}`);
        confirmBtn.disabled = false;
        confirmBtn.textContent = 'تطبيق النطاق والبدء';
      }
    });
  }

  function applyConfirmedHifdhRange(params, data) {
    stopRecordingSilently();
    state.hifdh.hasConfirmedRange = true;
    state.hifdh.rangeParams = params;
    state.hifdh.rangeData = data;
    state.hifdh.cursorIndex = 0;
    state.hifdh.liveTranscript = '';
    state.hifdh.lastChunkTailTokens = [];
    state.hifdh.interimConsumedCount = 0;
    state.hifdh.srReceivedAny = false;
    state.hifdh.liveFallbackActive = false;
    state.hifdh.chunkCount = 0;
    state.hifdh.chunkErrorCount = 0;
    state.hifdh.lastWavUrl = null;
    state.hifdh.errorWordAudioWindows = {};
    state.hifdh.selAnchorIdx = null;
    state.hifdh.selStartIdx = null;
    state.hifdh.selEndIdx = null;
    window.WarshVoiceRecorder.resetSession();

    const rawWords = data.words || [];
    state.hifdh.words = rawWords.map((w, idx) => ({
      ...w,
      idx,
      isFirstInAyah:
        Number(w.wordIndex) === 1 ||
        idx === 0 ||
        rawWords[idx - 1].ayahId !== w.ayahId,
      state: computeInitialWordState(idx, rawWords.length),
      errorReason: '',
    }));

    const surahSummary = (data.surahNames || []).join('، ');
    document.getElementById('btn-range-label').textContent = `${surahSummary || 'النطاق المحدد'} (${arDigits(state.hifdh.words.length)} كلمة)`;

    updateHifdhRangeVisibility();
    updateHifdhStatsBadge();
    renderHifdhWords();
  }

  function computeInitialWordState(idx, total) {
    if (state.hifdh.displayMode === 'BLANKS') {
      // Keep ~35% anchor words visible deterministically, hide ~65%
      return idx % 3 === 0 ? 'CORRECT' : 'HIDDEN';
    }
    return 'HIDDEN';
  }

  function resetHifdhWords() {
    if (!state.hifdh.hasConfirmedRange) return;
    stopRecordingSilently();
    window.WarshVoiceRecorder.resetSession();
    state.hifdh.cursorIndex = 0;
    state.hifdh.liveTranscript = '';
    state.hifdh.lastChunkTailTokens = [];
    state.hifdh.interimConsumedCount = 0;
    state.hifdh.srReceivedAny = false;
    state.hifdh.liveFallbackActive = false;
    state.hifdh.chunkCount = 0;
    state.hifdh.chunkErrorCount = 0;
    state.hifdh.lastWavUrl = null;
    state.hifdh.errorWordAudioWindows = {};
    const total = state.hifdh.words.length;
    state.hifdh.words = state.hifdh.words.map((w, idx) => ({
      ...w,
      state: computeInitialWordState(idx, total),
      errorReason: '',
    }));
    document.getElementById('hifdh-live-box').classList.add('hidden');
    updateHifdhStatsBadge();
    renderHifdhWords();
  }

  function updateHifdhStatsBadge() {
    const words = state.hifdh.words;
    if (!state.hifdh.hasConfirmedRange || words.length === 0) {
      document.getElementById('hifdh-stats-badge').textContent = 'لم يُحدد نطاق';
      return;
    }
    let correct = 0;
    let error = 0;
    let hint = 0;
    for (const w of words) {
      if (w.state === 'CORRECT') correct++;
      else if (w.state === 'ERROR') error++;
      else if (w.state === 'HINT') hint++;
    }
    const evaluated = correct + error + hint;
    const pct = evaluated > 0 ? Math.round((correct / evaluated) * 100) : 0;
    document.getElementById('hifdh-stats-badge').textContent =
      `الصحيح: ${arDigits(correct)} / ${arDigits(words.length)} (${arDigits(pct)}٪) • دقة ${arDigits(state.precisionPct)}٪`;
  }

  function isFirstWordCueVisible() {
    return state.hifdh.displayMode === 'FIRST_WORDS' || state.hifdh.displayMode === 'FIRST_LETTER';
  }

  function renderHifdhWords() {
    const container = document.getElementById('hifdh-words-container');
    const data = state.hifdh.rangeData;
    const words = state.hifdh.words;
    if (!data || words.length === 0) {
      container.innerHTML = '<p style="text-align:center;color:var(--muted);">لا توجد كلمات في هذا النطاق.</p>';
      return;
    }

    let html = [];
    let currentFlow = [];
    let lastSurahId = null;

    const flushFlow = () => {
      if (currentFlow.length > 0) {
        html.push(`<div class="hifdh-word-flow">${currentFlow.join('')}</div>`);
        currentFlow = [];
      }
    };

    for (let i = 0; i < words.length; i++) {
      const w = words[i];
      if (w.surahId !== lastSurahId) {
        flushFlow();
        lastSurahId = w.surahId;
        const sInfo = (data.surahsById && data.surahsById[w.surahId]) || {
          id: w.surahId,
          nameAr: '',
          ayahCountWarsh: 0,
        };
        html.push(buildSurahBannerHtml(sInfo));
      }

      const isSelected =
        state.hifdh.selStartIdx !== null &&
        state.hifdh.selEndIdx !== null &&
        i >= state.hifdh.selStartIdx &&
        i <= state.hifdh.selEndIdx;

      const isPureMarker = !w.textNormalized && /[\u0660-\u0669\u06F0-\u06F9\d\u06DD]/u.test(w.textWarsh || '');
      if (isPureMarker) {
        currentFlow.push(`<span class="ayah-end-marker">﴿${arDigits(w.ayahNumber)}﴾</span>`);
        continue;
      }

      let innerContent = '';
      let extraClass = '';

      if (w.state === 'HIDDEN') {
        const isFirstWordsMode =
          state.hifdh.displayMode === 'FIRST_WORDS' ||
          state.hifdh.displayMode === 'FIRST_LETTER';
        if (isFirstWordsMode && w.isFirstInAyah) {
          extraClass = 'cue-first-word';
          innerContent = window.WarshTajwid.colorizeHtml(w.textWarsh, state.tajwidEnabled);
        } else {
          // Reserve realistic width while keeping text hidden
          innerContent = `<span style="visibility:hidden;">${escapeHtml(w.textWarsh)}</span>`;
        }
      } else {
        innerContent = window.WarshTajwid.colorizeHtml(w.textWarsh, state.tajwidEnabled);
      }

      currentFlow.push(
        `<span class="hifdh-word state-${w.state} ${extraClass} ${isSelected ? 'is-selected' : ''}" data-word-idx="${i}">${innerContent}</span>`
      );

      // Always keep visible ayah number marker at end of each ayah (even when EMPTY_PAGE!)
      const nextWord = words[i + 1];
      const nextIsPureMarker =
        nextWord &&
        !nextWord.textNormalized &&
        /[\u0660-\u0669\u06F0-\u06F9\d\u06DD]/u.test(nextWord.textWarsh || '');

      if ((!nextWord || nextWord.ayahId !== w.ayahId) && !nextIsPureMarker) {
        currentFlow.push(`<span class="ayah-end-marker">﴿${arDigits(w.ayahNumber)}﴾</span>`);
      }
    }

    flushFlow();
    container.innerHTML = html.join('');

    container.querySelectorAll('.hifdh-word').forEach((el) => {
      el.addEventListener('click', () => {
        const idx = parseInt(el.getAttribute('data-word-idx'), 10);
        handleHifdhWordClick(idx);
      });
    });
  }

  function handleHifdhWordClick(idx) {
    const words = state.hifdh.words;
    const word = words[idx];
    if (!word) return;

    // 1. Audio selection mode inside Hifdh
    if (state.hifdh.selectionMode) {
      if (state.hifdh.selAnchorIdx === null || state.hifdh.selStartIdx !== state.hifdh.selEndIdx) {
        state.hifdh.selAnchorIdx = idx;
        state.hifdh.selStartIdx = idx;
        state.hifdh.selEndIdx = idx;
      } else {
        state.hifdh.selStartIdx = Math.min(state.hifdh.selAnchorIdx, idx);
        state.hifdh.selEndIdx = Math.max(state.hifdh.selAnchorIdx, idx);
      }
      const startAyah = words[state.hifdh.selStartIdx].ayahNumber;
      const endAyah = words[state.hifdh.selEndIdx].ayahNumber;
      document.getElementById('hifdh-selection-label').textContent =
        `المحدد: من الآية ${arDigits(startAyah)} إلى الآية ${arDigits(endAyah)}`;
      renderHifdhWords();
      return;
    }

    // 2. Normal review / peek interaction
    if (word.state === 'ERROR') {
      openErrorCorrectionSheet(word);
    } else if (word.state === 'HIDDEN') {
      word.state = 'HINT';
      updateHifdhStatsBadge();
      renderHifdhWords();
    } else if (word.state === 'HINT') {
      word.state = 'HIDDEN';
      updateHifdhStatsBadge();
      renderHifdhWords();
    }
  }

  function openErrorCorrectionSheet(word) {
    const data = state.hifdh.rangeData;
    const ayah = (data.ayahs || []).find((a) => a.id === word.ayahId);
    const mapEntry = data.audioMap && ayah ? data.audioMap[ayah.id] : null;
    const surahInfo = (data.surahsById && data.surahsById[word.surahId]) || { nameAr: '' };
    const win = state.hifdh.errorWordAudioWindows[word.idx];

    const sheet = openModal(`
      <div class="modal-header">
        <h3>تصحيح الخطأ — سورة ${escapeHtml(surahInfo.nameAr)} (${arDigits(word.ayahNumber)})</h3>
        <button type="button" class="icon-btn" data-close-modal>✕</button>
      </div>
      <div style="text-align:center;padding:12px;background:var(--bg);border-radius:var(--radius-sm);border:1px solid var(--border);">
        <div style="font-family:var(--font-mushaf);font-size:2rem;color:var(--error);">${window.WarshTajwid.colorizeHtml(word.textWarsh, state.tajwidEnabled)}</div>
        <div style="font-size:0.86rem;color:var(--muted);margin-top:4px;">${escapeHtml(word.errorReason || 'موضع يحتاج إلى تثبيت أو ضبط')}</div>
      </div>
      <div style="display:flex;flex-direction:column;gap:8px;">
        <button type="button" id="err-play-user" class="icon-btn" ${state.hifdh.lastWavUrl ? '' : 'disabled'} style="justify-content:flex-start;padding:11px;">
          🎙️ استماع لتسجيلي ${state.hifdh.lastWavUrl ? '' : '(لا يوجد تسجيل متاح)'}
        </button>
        <button type="button" id="err-play-hosary" class="icon-btn primary" ${ayah && mapEntry ? '' : 'disabled'} style="justify-content:flex-start;padding:11px;">
          🕌 تصحيح بالشيخ الحصري (ورش)
        </button>
        <button type="button" id="err-mark-correct" class="icon-btn" style="justify-content:flex-start;padding:11px;">
          ✅ إلغاء الخطأ واحتسابها صحيحة
        </button>
      </div>
    `);

    sheet.querySelector('[data-close-modal]').addEventListener('click', closeModal);
    sheet.querySelector('#err-play-user').addEventListener('click', () => {
      if (!state.hifdh.lastWavUrl) return;
      if (win && typeof win.startMs === 'number') {
        window.WarshAudio.playUserSegment(state.hifdh.lastWavUrl, win.startMs, win.endMs);
      } else {
        window.WarshAudio.toggleUserRecording(state.hifdh.lastWavUrl);
      }
    });
    sheet.querySelector('#err-play-hosary').addEventListener('click', () => {
      if (ayah && mapEntry) {
        window.WarshAudio.playHosaryCorrection(ayah, mapEntry);
      }
    });
    sheet.querySelector('#err-mark-correct').addEventListener('click', () => {
      word.state = 'CORRECT';
      word.errorReason = '';
      updateHifdhStatsBadge();
      renderHifdhWords();
      closeModal();
    });
  }

  /* ------------------------------------------------------------------------
     Hifdh Recording, Real-Time Chunks & Final Analysis
     ------------------------------------------------------------------------ */
  function updateRecordingUI() {
    const recBtn = document.getElementById('btn-rec-toggle');
    const recLabel = document.getElementById('btn-rec-label');
    const pauseBtn = document.getElementById('btn-rec-pause');
    const finishBtn = document.getElementById('btn-rec-finish');
    const timerBadge = document.getElementById('rec-timer-badge');
    const liveBox = document.getElementById('hifdh-live-box');

    const active = state.hifdh.isRecording || state.hifdh.isPaused;
    recBtn.classList.toggle('recording', state.hifdh.isRecording);
    recBtn.classList.toggle('hidden', active);
    pauseBtn.classList.toggle('hidden', !active);
    finishBtn.classList.toggle('hidden', !active);
    timerBadge.classList.toggle('hidden', !active && state.hifdh.durationSec === 0);
    liveBox.classList.toggle('hidden', !active && !state.hifdh.liveTranscript);

    pauseBtn.textContent = state.hifdh.isPaused ? '▶ متابعة التسجيل' : '⏸ إيقاف مؤقت';
    timerBadge.textContent = formatTimer(state.hifdh.durationSec);
    recLabel.textContent = state.hifdh.isAnalyzing ? 'جاري التحليل...' : 'ابدأ التسميع';
  }

  function stopRecordingSilently() {
    if (state.hifdh.isRecording || state.hifdh.isPaused) {
      window.WarshVoiceRecorder.stop();
      state.hifdh.isRecording = false;
      state.hifdh.isPaused = false;
      updateRecordingUI();
    }
  }

  function stripLeadingPreambleIfNeeded(rawText, words, cursorIndex) {
    const trimmed = String(rawText || '').trim();
    if (!trimmed || cursorIndex > 1 || !words || !words.length) return trimmed;

    const firstExpectedNorm = window.WarshMatcher.normalize(words[0].textNormalized || words[0].textWarsh);
    if (firstExpectedNorm.startsWith('اعوذ') || firstExpectedNorm.startsWith('بسم')) {
      return trimmed;
    }

    const rawTokens = trimmed.split(/\s+/).filter(Boolean);
    const normTokens = rawTokens.map((t) => window.WarshMatcher.normalize(t));
    let drop = 0;

    // Optional Isti'adha: أعوذ بالله من الشيطان الرجيم
    if (normTokens[0] === 'اعوذ' || normTokens[0] === 'اعود') {
      const idxR = normTokens.findIndex((t, i) => i >= 2 && i <= 6 && t.includes('رجيم'));
      if (idxR >= 0) drop = idxR + 1;
    }

    // Optional Basmala: بسم الله الرحمن الرحيم
    if (normTokens[drop] === 'بسم' && normTokens[drop + 1] === 'الله') {
      const idxB = normTokens.findIndex((t, i) => i >= drop + 2 && i <= drop + 5 && t.includes('رحيم'));
      if (idxB >= 0) drop = idxB + 1;
    }

    return drop > 0 ? rawTokens.slice(drop).join(' ') : trimmed;
  }

  function deduplicateBoundaryOverlap(rawTranscript) {
    const rawWords = String(rawTranscript || '').trim().split(/\s+/).filter(Boolean);
    if (!rawWords.length) return '';
    const normWords = rawWords.map((w) => window.WarshMatcher.normalize(w));

    let overlapCount = 0;
    const prevTail = state.hifdh.lastChunkTailTokens || [];
    if (prevTail.length > 0) {
      const maxCheck = Math.min(2, prevTail.length, normWords.length);
      for (let k = maxCheck; k >= 1; k--) {
        const tailSlice = prevTail.slice(-k);
        const headSlice = normWords.slice(0, k);
        if (tailSlice.every((val, i) => val === headSlice[i])) {
          overlapCount = k;
          break;
        }
      }
    }

    const nonEmptyNorms = normWords.filter(Boolean);
    state.hifdh.lastChunkTailTokens = nonEmptyNorms.slice(-2);
    return rawWords.slice(overlapCount).join(' ');
  }

  function scrollActiveWordIntoView() {
    const targetIdx = Math.max(0, state.hifdh.cursorIndex - 1);
    const container = document.getElementById('hifdh-words-container');
    if (!container || typeof container.querySelector !== 'function') return;
    const el = container.querySelector(`[data-word-idx="${targetIdx}"]`);
    if (el && typeof el.scrollIntoView === 'function') {
      try {
        el.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      } catch (_) {}
    }
  }

  async function startHifdhRecording(append = false) {
    if (!state.hifdh.hasConfirmedRange) {
      showToast('يجب تحديد النطاق أولاً قبل بدء التسجيل');
      openHifdhRangeSheet();
      return;
    }

    if (!append) {
      window.WarshVoiceRecorder.resetSession();
      state.hifdh.durationSec = 0;
      state.hifdh.liveTranscript = '';
      state.hifdh.lastChunkTailTokens = [];
      state.hifdh.interimConsumedCount = 0;
      state.hifdh.srReceivedAny = false;
      state.hifdh.liveFallbackActive = false;
      state.hifdh.chunkCount = 0;
      state.hifdh.chunkErrorCount = 0;
      state.hifdh.chunkQueue = Promise.resolve();
      state.hifdh.cursorIndex = 0;
      state.hifdh.errorWordAudioWindows = {};
    }

    const useBrowserSR = state.engineMode !== 'GEMINI_CLOUD';
    const hasGeminiBackup = Boolean(state.serverStatus.hasGeminiKey || state.customGeminiKey);
    if (useBrowserSR && !window.WarshVoiceRecorder.isSpeechRecognitionSupported()) {
      if (hasGeminiBackup) {
        state.hifdh.liveFallbackActive = true;
      } else {
        showToast('التعرف الفوري غير متاح في هذا المتصفح — سيتم تحليل الصوت المسجّل عند الإنهاء.');
      }
    }

    try {
      await window.WarshVoiceRecorder.start({
        append,
        useBrowserSR,
        onDurationSeconds: (sec) => {
          state.hifdh.durationSec = sec;
          document.getElementById('rec-timer-badge').textContent = formatTimer(sec);
        },
        onInputLevel: ({ rms, hasSpeech }) => {
          if (!state.hifdh.liveTranscript && hasSpeech && rms >= 0.002) {
            const liveEl = document.getElementById('hifdh-live-text');
            if (liveEl.textContent === 'جاري الاستماع لتلاوتك...') {
              liveEl.textContent = '🎙️ صوت مسموع — جاري التعرّف المباشر...';
            }
          }
        },
        onBrowserSpeechError: (errCode) => {
          if (errCode !== 'no-speech' && hasGeminiBackup) {
            state.hifdh.liveFallbackActive = true;
            document.getElementById('hifdh-chunk-badge').textContent = 'بث مباشر (بديل الهاتف)';
          } else {
            document.getElementById('hifdh-chunk-badge').textContent = `تنبيه صوتي (${errCode})`;
          }
        },
        onBrowserSpeechResult: (srPayload) => {
          const finalDelta = typeof srPayload === 'string' ? srPayload : (srPayload.finalDelta || '');
          const finalText = typeof srPayload === 'string' ? srPayload : (srPayload.finalText || '');
          const interimText = typeof srPayload === 'string' ? '' : (srPayload.interimText || '');

          const displayCombined = `${finalText} ${interimText}`.trim();
          if (!displayCombined) return;

          state.hifdh.srReceivedAny = true;
          state.hifdh.liveTranscript = finalText || displayCombined;
          document.getElementById('hifdh-live-text').textContent = displayCombined;

          if (interimText) {
            applyInterimTokens(interimText);
          }

          if (finalDelta) {
            const rawTokens = finalDelta.trim().split(/\s+/).filter(Boolean);
            const startOffset = Math.min(state.hifdh.interimConsumedCount, rawTokens.length);
            const remaining = rawTokens.slice(startOffset).join(' ');
            state.hifdh.interimConsumedCount = 0;
            if (remaining) {
              applyRealtimeMatch(remaining, null);
            }
          }
        },
        onSpeechChunk: (chunk) => {
          const shouldStreamGemini =
            state.engineMode === 'GEMINI_CLOUD' ||
            state.hifdh.liveFallbackActive ||
            (useBrowserSR && !state.hifdh.srReceivedAny && hasGeminiBackup);

          if (!shouldStreamGemini) return;
          if (state.engineMode !== 'GEMINI_CLOUD' && !state.hifdh.liveFallbackActive) {
            state.hifdh.liveFallbackActive = true;
          }

          state.hifdh.chunkCount++;
          document.getElementById('hifdh-chunk-badge').textContent =
            state.hifdh.liveFallbackActive && state.engineMode !== 'GEMINI_CLOUD'
              ? `${arDigits(state.hifdh.chunkCount)} مقطع (بث مباشر)`
              : `${arDigits(state.hifdh.chunkCount)} مقطع`;

          // Enqueue chunk recognition sequentially without blocking UI
          state.hifdh.chunkQueue = state.hifdh.chunkQueue.then(async () => {
            try {
              const snippetWords = state.hifdh.words
                .slice(Math.max(0, state.hifdh.cursorIndex - 2), state.hifdh.cursorIndex + 25)
                .map((w) => w.textWarsh)
                .join(' ');

              const res = await apiPost('./api/speech.php', {
                action: 'gemini_chunk',
                audioBase64: chunk.wavBase64,
                contextPrompt: snippetWords,
              });
              const rawTr = (res.transcript || '').trim();
              const deduped = deduplicateBoundaryOverlap(rawTr);
              if (deduped) {
                state.hifdh.liveTranscript = `${state.hifdh.liveTranscript} ${deduped}`.trim();
                document.getElementById('hifdh-live-text').textContent = state.hifdh.liveTranscript;
                applyRealtimeMatch(deduped, chunk);
              }
            } catch (_) {
              state.hifdh.chunkErrorCount++;
              document.getElementById('hifdh-chunk-badge').textContent =
                `${arDigits(state.hifdh.chunkCount)} مقطع (${arDigits(state.hifdh.chunkErrorCount)} تعثر)`;
            }
          });
        },
      });

      state.hifdh.isRecording = true;
      state.hifdh.isPaused = false;
      document.getElementById('hifdh-live-text').textContent = 'جاري الاستماع لتلاوتك...';
      updateRecordingUI();
    } catch (err) {
      showToast(`تعذر فتح الميكروفون: ${err.message}`);
    }
  }

  function applyInterimTokens(interimText) {
    const rawTokens = String(interimText || '').trim().split(/\s+/).filter(Boolean);
    if (rawTokens.length <= state.hifdh.interimConsumedCount) return;

    const sliceText = rawTokens.slice(state.hifdh.interimConsumedCount).join(' ');
    const cleaned = stripLeadingPreambleIfNeeded(sliceText, state.hifdh.words, state.hifdh.cursorIndex);
    if (!cleaned) return;

    const threshold = state.precisionPct / 100;
    const res = window.WarshMatcher.matchTranscript(
      state.hifdh.words,
      state.hifdh.cursorIndex,
      cleaned,
      threshold,
      2
    );

    if (res.matchedAny) {
      // Commit only positive CORRECT matches tentatively during interim speech; defer skips to final
      let changed = false;
      let highestCorrect = state.hifdh.cursorIndex - 1;
      for (let i = state.hifdh.cursorIndex; i < res.nextCursorIndex && i < state.hifdh.words.length; i++) {
        if (res.updatedWords[i].state === 'CORRECT' && state.hifdh.words[i].state !== 'CORRECT') {
          state.hifdh.words[i].state = 'CORRECT';
          state.hifdh.words[i].errorReason = '';
          highestCorrect = i;
          changed = true;
        }
      }
      if (changed) {
        state.hifdh.cursorIndex = Math.max(state.hifdh.cursorIndex, highestCorrect + 1);
        state.hifdh.interimConsumedCount = rawTokens.length;
        updateHifdhStatsBadge();
        renderHifdhWords();
        scrollActiveWordIntoView();
      }
    }
  }

  function applyRealtimeMatch(transcriptText, chunkInfo = null) {
    const cleaned = stripLeadingPreambleIfNeeded(
      transcriptText,
      state.hifdh.words,
      state.hifdh.cursorIndex
    );
    if (!cleaned) return;

    const threshold = state.precisionPct / 100;
    const prevCursor = state.hifdh.cursorIndex;
    const res = window.WarshMatcher.matchTranscript(
      state.hifdh.words,
      state.hifdh.cursorIndex,
      cleaned,
      threshold,
      3
    );
    state.hifdh.words = res.updatedWords;
    state.hifdh.cursorIndex = res.nextCursorIndex;

    if (chunkInfo && res.nextCursorIndex > prevCursor) {
      for (let i = prevCursor; i < res.nextCursorIndex; i++) {
        if (state.hifdh.words[i] && state.hifdh.words[i].state === 'ERROR') {
          state.hifdh.errorWordAudioWindows[i] = {
            startMs: chunkInfo.startMs,
            endMs: chunkInfo.endMs,
          };
        }
      }
    }

    if (res.matchedAny || res.hadSkippedError) {
      updateHifdhStatsBadge();
      renderHifdhWords();
      scrollActiveWordIntoView();
    }
  }

  function togglePauseRecording() {
    if (state.hifdh.isRecording) {
      const stopRes = window.WarshVoiceRecorder.stop();
      if (stopRes && stopRes.wavUrl) state.hifdh.lastWavUrl = stopRes.wavUrl;
      state.hifdh.isRecording = false;
      state.hifdh.isPaused = true;
      updateRecordingUI();
    } else if (state.hifdh.isPaused) {
      startHifdhRecording(true);
    }
  }

  function countNormalizedTokens(text) {
    return String(text || '')
      .split(/\s+/)
      .map((t) => window.WarshMatcher.normalize(t))
      .filter(Boolean).length;
  }

  function applyAlignedWordsToState(transcript) {
    const cleaned = stripLeadingPreambleIfNeeded(transcript, state.hifdh.words, 0);
    if (!cleaned) return false;
    const aligned = window.WarshMatcher.alignFullRecitation(
      state.hifdh.words,
      cleaned,
      state.precisionPct / 100
    );
    state.hifdh.words = aligned.updatedWords;
    state.hifdh.cursorIndex = aligned.nextCursorIndex;
    return aligned.matchedAny;
  }

  async function finishAndAnalyzeHifdh() {
    if (!state.hifdh.hasConfirmedRange) return;

    const stopRes = window.WarshVoiceRecorder.stop();
    const srStatus = window.WarshVoiceRecorder.getStatus
      ? window.WarshVoiceRecorder.getStatus()
      : { srAccumulatedFinal: '', srLastError: '' };
    if (srStatus.srAccumulatedFinal && !state.hifdh.liveTranscript) {
      state.hifdh.liveTranscript = srStatus.srAccumulatedFinal;
    }

    state.hifdh.isRecording = false;
    state.hifdh.isPaused = false;
    state.hifdh.isAnalyzing = true;
    updateRecordingUI();

    const finishBtn = document.getElementById('btn-rec-finish');
    finishBtn.disabled = true;
    finishBtn.textContent = 'جاري تحليل التلاوة...';

    try {
      // Wait for pending live VAD chunk requests before full analysis
      await Promise.race([
        state.hifdh.chunkQueue,
        new Promise((resolve) => setTimeout(resolve, 8000)),
      ]);

      const fullWav = (stopRes && stopRes.wavUrl) ? stopRes : window.WarshVoiceRecorder.getFullWavInfo();
      if (fullWav && fullWav.wavUrl) {
        state.hifdh.lastWavUrl = fullWav.wavUrl;
      }

      const canUploadFullWav = Boolean(fullWav && fullWav.wavBase64 && fullWav.wavBase64.length <= 7_000_000);
      let aiFeedback = '';
      let usedModel = '';

      if (state.engineMode === 'GEMINI_CLOUD' && canUploadFullWav) {
        try {
          const payloadWords = state.hifdh.words.map((w) => ({ textWarsh: w.textWarsh }));
          const res = await apiPost('./api/speech.php', {
            action: 'gemini_analyze',
            audioBase64: fullWav.wavBase64,
            words: payloadWords,
            precisionPct: state.precisionPct,
          });
          const analysis = res.analysis || {};
          const effectiveTr = (analysis.transcript || state.hifdh.liveTranscript || '').trim();
          if (effectiveTr) {
            state.hifdh.liveTranscript = effectiveTr;
            document.getElementById('hifdh-live-text').textContent = effectiveTr;
          }

          const lastEval = Number.isFinite(analysis.lastEvaluatedIndex)
            ? Math.min(state.hifdh.words.length - 1, analysis.lastEvaluatedIndex)
            : -1;
          const errMap = analysis.errorsByIndex || {};
          const tokenCount = countNormalizedTokens(effectiveTr);

          // If Gemini returned realistic lastEvaluatedIndex, apply it; otherwise use local full alignment on transcript
          if (lastEval >= 0 && !(lastEval === 0 && tokenCount >= 3)) {
            for (let i = 0; i <= lastEval; i++) {
              if (errMap[i] !== undefined) {
                state.hifdh.words[i].state = 'ERROR';
                state.hifdh.words[i].errorReason = String(errMap[i] || 'خطأ في التلاوة');
              } else {
                state.hifdh.words[i].state = 'CORRECT';
                state.hifdh.words[i].errorReason = '';
              }
            }
            state.hifdh.cursorIndex = lastEval + 1;
          } else if (effectiveTr) {
            applyAlignedWordsToState(effectiveTr);
          }

          aiFeedback = analysis.feedbackAr || '';
          usedModel = 'Gemini Flash-Lite';
        } catch (gemErr) {
          showToast(`تعذر التحليل السحابي الكامل لـ Gemini (${gemErr.message}) — تم اعتماد المطابقة المحلية.`);
          if (state.hifdh.liveTranscript) {
            applyAlignedWordsToState(state.hifdh.liveTranscript);
          } else {
            // Last-chance transcription via gemini_chunk if analyze JSON failed
            try {
              const fb = await apiPost('./api/speech.php', {
                action: 'gemini_chunk',
                audioBase64: fullWav.wavBase64,
                contextPrompt: state.hifdh.words.slice(0, 30).map((w) => w.textWarsh).join(' '),
              });
              if (fb.transcript) {
                state.hifdh.liveTranscript = fb.transcript.trim();
                document.getElementById('hifdh-live-text').textContent = state.hifdh.liveTranscript;
                applyAlignedWordsToState(state.hifdh.liveTranscript);
              }
            } catch (_) {}
          }
        }
      } else {
        // LOCAL_BROWSER / OPENROUTER_FREE / oversized WAV
        let effectiveTr = (state.hifdh.liveTranscript || '').trim();

        // Mobile fallback: if Browser Web Speech captured no transcript despite clean WAV, use server Gemini if configured
        if (!effectiveTr && canUploadFullWav && (state.serverStatus.hasGeminiKey || state.customGeminiKey)) {
          try {
            const fb = await apiPost('./api/speech.php', {
              action: 'gemini_chunk',
              audioBase64: fullWav.wavBase64,
              contextPrompt: state.hifdh.words.slice(0, 30).map((w) => w.textWarsh).join(' '),
            });
            if (fb.transcript && fb.transcript.trim()) {
              effectiveTr = fb.transcript.trim();
              state.hifdh.liveTranscript = effectiveTr;
              document.getElementById('hifdh-live-text').textContent = effectiveTr;
              showToast('تم تفريغ الصوت المسجل تلقائياً لعدم توفر الإملاء الصوتي في المتصفح.');
            }
          } catch (_) {}
        }

        if (effectiveTr) {
          applyAlignedWordsToState(effectiveTr);
        }

        if (state.engineMode === 'OPENROUTER_FREE' && effectiveTr) {
          try {
            const missed = state.hifdh.words
              .filter((w) => w.state === 'ERROR')
              .slice(0, 10)
              .map((w) => w.textWarsh);
            const expectedSnippet = state.hifdh.words
              .slice(0, 40)
              .map((w) => w.textWarsh)
              .join(' ');
            const res = await apiPost('./api/speech.php', {
              action: 'openrouter_feedback',
              transcript: effectiveTr,
              expectedSnippet,
              missedWords: missed,
            });
            aiFeedback = res.feedbackAr || '';
            usedModel = res.model || 'OpenRouter :free';
          } catch (orErr) {
            aiFeedback = `تعذّر الحصول على مراجعة OpenRouter (${orErr.message}).`;
          }
        }
      }

      if (!state.hifdh.liveTranscript.trim()) {
        showToast('لم يُلتقط كلام مقروء في التسجيل — تأكد من الصوت أو اختر محرك Gemini.');
      }

      updateHifdhStatsBadge();
      renderHifdhWords();
      openHifdhSummaryModal(aiFeedback, usedModel);
    } finally {
      state.hifdh.isAnalyzing = false;
      finishBtn.disabled = false;
      finishBtn.textContent = '✅ إنهاء وتحليل';
      updateRecordingUI();
    }
  }

  function openHifdhSummaryModal(aiFeedback, usedModel) {
    const words = state.hifdh.words;
    let correct = 0;
    let errors = 0;
    let hints = 0;
    for (const w of words) {
      if (w.state === 'CORRECT') correct++;
      else if (w.state === 'ERROR') errors++;
      else if (w.state === 'HINT') hints++;
    }
    const evaluated = correct + errors + hints;
    const accuracy = evaluated > 0 ? Math.round((correct / evaluated) * 100) : 0;

    // Persist local session log
    const sessionLog = {
      date: new Date().toLocaleDateString('ar'),
      rangeLabel: document.getElementById('btn-range-label').textContent,
      correctCount: correct,
      evaluatedCount: evaluated,
      accuracyPct: accuracy,
      durationSec: state.hifdh.durationSec,
    };
    state.recentSessions = [sessionLog, ...state.recentSessions].slice(0, 20);
    saveStorage(STORAGE_KEYS.recentSessions, JSON.stringify(state.recentSessions));

    const sheet = openModal(`
      <div class="modal-header">
        <h3>ملخص جلسة الحفظ والتسميع</h3>
        <button type="button" class="icon-btn" data-close-modal>✕</button>
      </div>
      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-value">${arDigits(correct)} / ${arDigits(evaluated || words.length)}</div>
          <div class="stat-label">الكلمات الصحيحة</div>
        </div>
        <div class="stat-card">
          <div class="stat-value">${arDigits(accuracy)}٪</div>
          <div class="stat-label">نسبة الإتقان</div>
        </div>
        <div class="stat-card">
          <div class="stat-value">${formatTimer(state.hifdh.durationSec)}</div>
          <div class="stat-label">مدة التلاوة</div>
        </div>
      </div>
      <div style="display:flex;justify-content:space-around;font-size:0.88rem;color:var(--muted);">
        <span>الأخطاء: <strong style="color:var(--error);">${arDigits(errors)}</strong></span>
        <span>التلميحات: <strong style="color:var(--hint);">${arDigits(hints)}</strong></span>
        <span>دقة التصحيح: <strong>${arDigits(state.precisionPct)}٪</strong></span>
      </div>
      ${
        aiFeedback
          ? `<div style="background:var(--bg);border:1px solid var(--border);border-radius:var(--radius-sm);padding:12px;line-height:1.7;">
              <div style="font-weight:700;color:var(--primary);margin-bottom:4px;">ملاحظات التلاوة (${escapeHtml(usedModel)})</div>
              <div>${escapeHtml(aiFeedback)}</div>
            </div>`
          : ''
      }
      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button type="button" id="sum-play-user" class="icon-btn" ${state.hifdh.lastWavUrl ? '' : 'disabled'} style="flex:1;justify-content:center;">
          🎙️ استماع لتسجيلي
        </button>
        <button type="button" id="sum-close" class="icon-btn primary" style="flex:1;justify-content:center;">
          مراجعة الكلمات
        </button>
      </div>
    `);

    sheet.querySelector('[data-close-modal]').addEventListener('click', closeModal);
    sheet.querySelector('#sum-close').addEventListener('click', closeModal);
    sheet.querySelector('#sum-play-user').addEventListener('click', () => {
      if (state.hifdh.lastWavUrl) {
        window.WarshAudio.toggleUserRecording(state.hifdh.lastWavUrl);
      }
    });
  }

  /* ------------------------------------------------------------------------
     Selection Audio Playback inside Hifdh
     ------------------------------------------------------------------------ */
  function toggleSelectionMode() {
    if (!state.hifdh.hasConfirmedRange) {
      showToast('حدّد النطاق أولاً');
      return;
    }
    state.hifdh.selectionMode = !state.hifdh.selectionMode;
    document.getElementById('btn-toggle-select-mode').classList.toggle('active', state.hifdh.selectionMode);
    document.getElementById('hifdh-selection-banner').classList.toggle('hidden', !state.hifdh.selectionMode);
    if (!state.hifdh.selectionMode) {
      state.hifdh.selAnchorIdx = null;
      state.hifdh.selStartIdx = null;
      state.hifdh.selEndIdx = null;
      renderHifdhWords();
    }
  }

  function playSelectedHifdhAyahs() {
    const data = state.hifdh.rangeData;
    const words = state.hifdh.words;
    if (!data || !words.length) return;

    let ayahsToPlay = data.ayahs || [];
    if (state.hifdh.selStartIdx !== null && state.hifdh.selEndIdx !== null) {
      const startAyahId = words[state.hifdh.selStartIdx].ayahId;
      const endAyahId = words[state.hifdh.selEndIdx].ayahId;
      const startPos = ayahsToPlay.findIndex((a) => a.id === startAyahId);
      const endPos = ayahsToPlay.findIndex((a) => a.id === endAyahId);
      if (startPos >= 0 && endPos >= startPos) {
        ayahsToPlay = ayahsToPlay.slice(startPos, endPos + 1);
      }
    }
    if (ayahsToPlay.length > 0) {
      window.WarshAudio.playAyahs(ayahsToPlay, data.audioMap, ayahsToPlay[0].id);
    }
  }

  /* ------------------------------------------------------------------------
     Audio Bar Subscription
     ------------------------------------------------------------------------ */
  function bindAudioSubscription() {
    window.WarshAudio.subscribe((snap) => {
      state.audioState = snap;
      const bar = document.getElementById('audio-bar');
      bar.classList.toggle('hidden', !snap.hasMedia);

      document.getElementById('btn-audio-play').textContent = snap.isPlaying ? '⏸️' : '▶️';
      document.getElementById('btn-audio-speed').textContent = `${snap.speed}x`;
      document.getElementById('btn-audio-repeat').textContent =
        snap.repeatPerAyah > 0 ? `تكرار ×${arDigits(snap.repeatPerAyah)}` : 'تكرار ∞';
      document.getElementById('btn-audio-loop').classList.toggle('active', snap.loopStartAyahId !== null);
      document.getElementById('select-reciter').value = snap.selectedReciterId;

      if (snap.activeAyahId) {
        const list = (state.pageData && state.pageData.ayahs) || (state.hifdh.rangeData && state.hifdh.rangeData.ayahs) || [];
        const a = list.find((item) => item.id === snap.activeAyahId);
        document.getElementById('audio-status-label').textContent = a
          ? `الآية ${arDigits(a.ayahNumber)}`
          : 'جاري التشغيل';
      } else {
        document.getElementById('audio-status-label').textContent = 'متوقف';
      }

      if (state.appMode === 'READING' && state.pageData) {
        document.querySelectorAll('#mushaf-content .ayah-word').forEach((el) => {
          const aid = parseInt(el.getAttribute('data-ayah-id'), 10);
          el.classList.toggle('active-audio', Boolean(snap.activeAyahId && aid === snap.activeAyahId));
        });
      }
    });
  }

  /* ------------------------------------------------------------------------
     Event Wiring & Initialization
     ------------------------------------------------------------------------ */
  function bindEvents() {
    // Startup Engine Choice
    document.querySelectorAll('[data-select-engine]').forEach((btn) => {
      btn.addEventListener('click', () => {
        selectEngineMode(btn.getAttribute('data-select-engine'));
      });
    });

    document.getElementById('btn-save-custom-keys').addEventListener('click', () => {
      state.customGeminiKey = document.getElementById('input-custom-gemini').value.trim();
      state.customOpenRouterKey = document.getElementById('input-custom-openrouter').value.trim();
      saveStorage(STORAGE_KEYS.customGeminiKey, state.customGeminiKey);
      saveStorage(STORAGE_KEYS.customOpenRouterKey, state.customOpenRouterKey);
      showToast('تم حفظ المفاتيح الخاصة في متصفحك');
      refreshServerStatus();
    });

    document.getElementById('btn-close-startup').addEventListener('click', () => {
      document.getElementById('startup-overlay').classList.add('hidden');
    });

    document.getElementById('btn-engine-switch').addEventListener('click', () => {
      showStartupOverlay(true);
    });

    // Top bar & Reading controls
    document.getElementById('btn-open-index').addEventListener('click', () => openIndexSheet('surahs'));
    document.getElementById('btn-mode-reading').addEventListener('click', () => switchAppMode('READING'));
    document.getElementById('btn-mode-hifdh').addEventListener('click', () => switchAppMode('HIFDH'));
    document.getElementById('btn-tajwid').addEventListener('click', openTajwidModal);
    document.getElementById('btn-theme').addEventListener('click', cycleTheme);

    document.getElementById('btn-prev-page').addEventListener('click', () => loadPage(state.currentPage - 1));
    document.getElementById('btn-next-page').addEventListener('click', () => loadPage(state.currentPage + 1));

    // Swipe navigation on Mushaf page card (RTL: swipe right -> next page, swipe left -> prev page)
    let touchStartX = null;
    let touchStartY = null;
    const mushafCard = document.getElementById('mushaf-card');
    mushafCard.addEventListener('touchstart', (e) => {
      if (e.touches.length !== 1) return;
      touchStartX = e.touches[0].clientX;
      touchStartY = e.touches[0].clientY;
    }, { passive: true });
    mushafCard.addEventListener('touchend', (e) => {
      if (touchStartX === null || e.changedTouches.length !== 1) return;
      const dx = e.changedTouches[0].clientX - touchStartX;
      const dy = e.changedTouches[0].clientY - touchStartY;
      touchStartX = null;
      touchStartY = null;
      if (Math.abs(dx) > 65 && Math.abs(dx) > Math.abs(dy) * 1.4) {
        if (dx > 0) loadPage(state.currentPage + 1);
        else loadPage(state.currentPage - 1);
      }
    }, { passive: true });

    // Hifdh controls
    document.getElementById('btn-open-range').addEventListener('click', openHifdhRangeSheet);
    document.getElementById('btn-lock-open-range').addEventListener('click', openHifdhRangeSheet);
    document.getElementById('btn-reset-hifdh').addEventListener('click', resetHifdhWords);
    document.getElementById('btn-toggle-select-mode').addEventListener('click', toggleSelectionMode);

    document.querySelectorAll('[data-hifdh-mode]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.hifdh.displayMode = btn.getAttribute('data-hifdh-mode');
        document.querySelectorAll('[data-hifdh-mode]').forEach((b) => b.classList.toggle('selected', b === btn));
        if (state.hifdh.hasConfirmedRange) {
          resetHifdhWords();
        }
      });
    });

    document.getElementById('btn-sel-play').addEventListener('click', playSelectedHifdhAyahs);
    document.getElementById('btn-sel-pause').addEventListener('click', () => window.WarshAudio.togglePlayPause());
    document.getElementById('btn-sel-stop').addEventListener('click', () => window.WarshAudio.stopPlayback());
    document.getElementById('btn-sel-clear').addEventListener('click', () => {
      state.hifdh.selAnchorIdx = null;
      state.hifdh.selStartIdx = null;
      state.hifdh.selEndIdx = null;
      document.getElementById('hifdh-selection-label').textContent = 'اضغط على كلمات النطاق لتحديد البداية والنهاية ثم استمع';
      renderHifdhWords();
    });

    document.getElementById('btn-rec-toggle').addEventListener('click', () => startHifdhRecording(false));
    document.getElementById('btn-rec-pause').addEventListener('click', togglePauseRecording);
    document.getElementById('btn-rec-finish').addEventListener('click', finishAndAnalyzeHifdh);

    // Persistent Audio Bar controls
    document.getElementById('btn-audio-play').addEventListener('click', () => window.WarshAudio.togglePlayPause());
    document.getElementById('btn-audio-stop').addEventListener('click', () => window.WarshAudio.stopPlayback());
    document.getElementById('btn-audio-prev').addEventListener('click', () => window.WarshAudio.prevAyah());
    document.getElementById('btn-audio-next').addEventListener('click', () => window.WarshAudio.nextAyah());
    document.getElementById('btn-audio-speed').addEventListener('click', () => {
      const speeds = [0.75, 1.0, 1.25, 1.5];
      const curr = (state.audioState && state.audioState.speed) || 1.0;
      const next = speeds[(speeds.indexOf(curr) + 1) % speeds.length];
      window.WarshAudio.setSpeed(next);
    });
    document.getElementById('btn-audio-repeat').addEventListener('click', () => window.WarshAudio.cycleRepeat());
    document.getElementById('btn-audio-loop').addEventListener('click', () => window.WarshAudio.cycleLoop());
    document.getElementById('select-reciter').addEventListener('change', (e) => {
      const ctx = state.appMode === 'READING' ? state.pageData : state.hifdh.rangeData;
      window.WarshAudio.setReciter(e.target.value, ctx ? ctx.ayahs : [], ctx ? ctx.audioMap : {});
    });

    // Backdrop click & Escape key close modal
    document.getElementById('modal-backdrop').addEventListener('click', (e) => {
      if (e.target.id === 'modal-backdrop') closeModal();
    });
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') closeModal();
      if (state.appMode === 'READING' && document.getElementById('modal-backdrop').classList.contains('hidden')) {
        if (e.key === 'ArrowLeft') loadPage(state.currentPage + 1);
        if (e.key === 'ArrowRight') loadPage(state.currentPage - 1);
      }
    });
  }

  function init() {
    applyTheme(state.theme);
    updateTajwidButton();
    updateEngineButton();
    bindAudioSubscription();
    bindEvents();

    if (!state.engineMode) {
      showStartupOverlay(false);
    } else {
      refreshServerStatus();
    }

    loadPage(state.currentPage);
  }

  document.addEventListener('DOMContentLoaded', init);
})();

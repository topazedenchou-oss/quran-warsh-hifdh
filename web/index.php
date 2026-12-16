<?php
declare(strict_types=1);
header('Content-Type: text/html; charset=utf-8');
?>
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
  <meta name="theme-color" content="#5D4037">
  <meta name="apple-mobile-web-app-capable" content="yes">
  <meta name="apple-mobile-web-app-status-bar-style" content="default">
  <meta name="apple-mobile-web-app-title" content="حفظ ورش">
  <title>مصحف ورش للحفظ الذكي</title>
  <link rel="icon" type="image/svg+xml" href="./assets/icon.svg">
  <link rel="apple-touch-icon" href="./assets/logo.png">
  <link rel="manifest" href="./manifest.webmanifest">
  <style>
    @font-face {
      font-family: 'WarshUthmanic';
      src: url('./api/font.php') format('truetype');
      font-display: swap;
    }
  </style>
  <link rel="stylesheet" href="./assets/css/app.css?v=4">
</head>
<body class="theme-sepia">

  <!-- Toast Notification -->
  <div id="toast-msg" class="toast-msg hidden" role="status" aria-live="polite"></div>

  <!-- [LLM API COMMENTED - LOCAL ONLY] Startup AI Engine Selection Overlay (Gemini & OpenRouter désactivés)
  <div id="startup-overlay" class="startup-overlay hidden" role="dialog" aria-modal="true" aria-labelledby="startup-title">
    <div class="startup-card">
      <div style="text-align:center;">
        <img src="./assets/icon.svg" alt="شعار مصحف ورش" style="width:44px;height:44px;border-radius:10px;">
      </div>
      <h1 id="startup-title" class="startup-title">مصحف ورش للحفظ الذكي</h1>
      <p class="startup-subtitle">اختر محرك التعرّف على الصوت وتصحيح التلاوة المناسب لك. يمكنك تغيير هذا الخيار في أي وقت من الشريط العلوي.</p>

      <div id="server-key-status" class="legend-item" style="justify-content:space-between;font-size:0.84rem;">
        <span>حالة المفاتيح على الخادم:</span>
        <span id="server-key-badges">جاري التحقق...</span>
      </div>

      <button type="button" class="engine-option-card recommended" data-select-engine="GEMINI_CLOUD">
        <div class="engine-title-row">
          <span>محرك Gemini السحابي</span>
          <span class="badge">الأدق لتلاوة ورش</span>
        </div>
        <span style="font-size:0.84rem;color:var(--muted);">استماع وتحليل صوتي فوري لتلاوتك بدقة عالية عبر Gemini Flash-Lite، يعمل على الآيفون والأندرويد والكمبيوتر.</span>
      </button>

      <button type="button" class="engine-option-card" data-select-engine="OPENROUTER_FREE">
        <div class="engine-title-row">
          <span>🌐 محرك OpenRouter المجاني (:free)</span>
          <span class="badge neutral">مجاني دون رصيد</span>
        </div>
        <span style="font-size:0.84rem;color:var(--muted);">يستخدم التعرف الصوتي المحلي مع مراجعة ذكية مجانية للأخطاء عبر نماذج <code>:free</code>.</span>
      </button>

      <button type="button" class="engine-option-card" data-select-engine="LOCAL_BROWSER">
        <div class="engine-title-row">
          <span>🎙️ المحرك المحلي (المتصفح)</span>
          <span class="badge neutral">سريع بدون مفتاح AI</span>
        </div>
        <span style="font-size:0.84rem;color:var(--muted);">مطابقة فورية كلمة بكلمة عبر Web Speech API مع خوارزمية ورش الذكية داخل المتصفح.</span>
      </button>

      <details style="background:var(--bg);border:1px solid var(--border);border-radius:var(--radius-sm);padding:10px 12px;">
        <summary style="cursor:pointer;font-weight:700;font-size:0.88rem;">إعدادات المفاتيح الخاصة (اختياري — تُحفظ في متصفحك فقط)</summary>
        <div style="display:flex;flex-direction:column;gap:8px;margin-top:10px;">
          <div class="form-field">
            <label for="input-custom-gemini">مفتاح Gemini API خاص بك (اختياري)</label>
            <input id="input-custom-gemini" type="password" class="form-input" placeholder="اتركه فارغاً لاستخدام مفتاح الخادم" autocomplete="off">
          </div>
          <div class="form-field">
            <label for="input-custom-openrouter">مفتاح OpenRouter API خاص بك (اختياري)</label>
            <input id="input-custom-openrouter" type="password" class="form-input" placeholder="اتركه فارغاً لاستخدام مفتاح الخادم" autocomplete="off">
          </div>
          <button type="button" id="btn-save-custom-keys" class="icon-btn primary" style="align-self:flex-start;">حفظ المفاتيح محلياً</button>
        </div>
      </details>

      <div id="startup-dismiss-wrap" class="hidden" style="text-align:center;">
        <button type="button" id="btn-close-startup" class="icon-btn">متابعة الوضع الحالي</button>
      </div>
    </div>
  </div>
  -->

  <!-- App Shell -->
  <div class="app-shell">
    <!-- Top Header -->
    <header class="top-bar">
      <div class="top-bar-group">
        <img src="./assets/icon.svg" alt="شعار مصحف ورش" class="brand-logo">
        <button type="button" id="btn-open-index" class="icon-btn primary" title="الفهرس">
          <span>📖</span>
          <span>الفهرس</span>
        </button>
        <!-- [LLM API COMMENTED - LOCAL ONLY]
        <button type="button" id="btn-engine-switch" class="icon-btn" title="تغيير محرك الذكاء الاصطناعي">
          <span>⚙️</span>
          <span id="current-engine-label">Gemini</span>
        </button>
        -->
      </div>

      <div class="mode-switch" role="tablist" aria-label="وضع التطبيق">
        <button type="button" id="btn-mode-reading" class="active" role="tab" aria-selected="true">📖 المصحف</button>
        <button type="button" id="btn-mode-hifdh" role="tab" aria-selected="false">🎯 الحفظ</button>
      </div>

      <div class="top-bar-group">
        <button type="button" id="btn-tajwid" class="icon-btn active" title="ألوان التجويد">
          <span>🎨</span>
          <span id="tajwid-status-text">التجويد</span>
        </button>
        <button type="button" id="btn-theme" class="icon-btn" title="تغيير المظهر">
          <span>☀️</span>
          <span id="theme-label">ورقي</span>
        </button>
      </div>
    </header>

    <!-- Page Metadata Bar -->
    <div class="page-meta-strip">
      <span id="meta-surah-names"><strong>سورة الفاتحة</strong></span>
      <span id="meta-hizb-info">الحزب ١ • الثمن ١</span>
      <span id="meta-page-num">صفحة ١ / ٦٠٤</span>
    </div>

    <!-- Main Workspace -->
    <main class="main-area">

      <!-- All-Ages Friendly Quick Guide -->
      <div id="welcome-guide-card" class="welcome-guide-card">
        <div class="welcome-guide-steps">
          <div><strong>١. المصحف:</strong> اقرأ الصفحة أو اضغط «استماع للصفحة» أو على أي آية.</div>
          <div><strong>٢. الحفظ:</strong> اختر النطاق (سورة أو صفحة) ثم ابدأ التسميع.</div>
        </div>
        <button type="button" id="btn-dismiss-guide" class="icon-btn primary">فهمت</button>
      </div>

      <!-- Reading View -->
      <section id="reading-view">
        <div class="reading-action-strip">
          <span style="font-size:0.84rem;color:var(--muted);">اضغط على أي آية للاستماع أو الحفظ</span>
          <button type="button" id="btn-mushaf-listen" class="icon-btn primary">
            <span>🔊</span>
            <span>استماع للصفحة</span>
          </button>
        </div>
        <article id="mushaf-card" class="mushaf-card">
          <div id="mushaf-content" class="mushaf-inner-frame">
            <p style="text-align:center;color:var(--muted);">جاري تحميل الصفحة...</p>
          </div>
        </article>

        <nav class="page-nav-footer" aria-label="تصفح الصفحات">
          <button type="button" id="btn-prev-page">السابقة →</button>
          <span id="footer-page-indicator" style="font-weight:700;color:var(--muted);">١ / ٦٠٤</span>
          <button type="button" id="btn-next-page">← التالية</button>
        </nav>
      </section>

      <!-- Hifdh View -->
      <section id="hifdh-view" class="hidden">
        <div class="hifdh-toolbar">
          <div class="hifdh-row">
            <button type="button" id="btn-open-range" class="icon-btn primary">
              <span>🎯</span>
              <span id="btn-range-label">تحديد النطاق (مطلوب)</span>
            </button>
            <span id="hifdh-stats-badge" class="badge neutral">لم يُحدد نطاق</span>
          </div>

          <div class="hifdh-row">
            <div class="chip-group" role="group" aria-label="طريقة عرض الحفظ">
              <button type="button" class="chip-btn selected" data-hifdh-mode="EMPTY_PAGE">صفحة فارغة</button>
              <button type="button" class="chip-btn" data-hifdh-mode="FIRST_WORDS">أول كلمة</button>
              <button type="button" class="chip-btn" data-hifdh-mode="BLANKS">ملء الفراغات</button>
            </div>
            <div style="display:flex;gap:6px;">
              <button type="button" id="btn-toggle-select-mode" class="icon-btn" title="تحديد نص للاستماع">🔊 تحديد آيات</button>
              <button type="button" id="btn-reset-hifdh" class="icon-btn" title="إعادة إخفاء الكلمات">🔄 إعادة</button>
            </div>
          </div>

          <!-- Selection Audio Banner inside Hifdh -->
          <div id="hifdh-selection-banner" class="selection-audio-banner hidden">
            <span id="hifdh-selection-label" style="font-weight:700;font-size:0.88rem;">اضغط على كلمات النطاق لتحديد البداية والنهاية ثم استمع</span>
            <div style="display:flex;gap:6px;flex-wrap:wrap;">
              <button type="button" id="btn-sel-play" class="icon-btn primary">▶ استماع للتحديد</button>
              <button type="button" id="btn-sel-pause" class="icon-btn">⏸ إيقاف مؤقت / متابعة</button>
              <button type="button" id="btn-sel-stop" class="icon-btn">⏹ إيقاف</button>
              <button type="button" id="btn-sel-clear" class="icon-btn">مسح التحديد</button>
            </div>
          </div>

          <!-- Recording Controls -->
          <div class="hifdh-controls-bar">
            <button type="button" id="btn-rec-toggle" class="record-btn">
              <span>🎙️</span>
              <span id="btn-rec-label">ابدأ التسميع</span>
            </button>
            <button type="button" id="btn-rec-pause" class="icon-btn hidden">⏸ إيقاف مؤقت</button>
            <button type="button" id="btn-rec-finish" class="icon-btn primary hidden">✅ إنهاء وتحليل</button>
            <span id="rec-timer-badge" class="badge neutral hidden">٠٠:٠٠</span>
          </div>

          <!-- Live Transcript / Progress -->
          <div id="hifdh-live-box" class="live-transcript-box hidden">
            <span class="live-transcript-text" id="hifdh-live-text">في انتظار التلاوة...</span>
            <span id="hifdh-chunk-badge" class="badge neutral">0 مقطع</span>
          </div>
        </div>

        <!-- Lock Screen when range not confirmed -->
        <div id="hifdh-lock-card" class="mushaf-card hifdh-range-lock-card">
          <div style="font-size:2.4rem;">🎯</div>
          <h2 style="margin:0;color:var(--primary);">١. اختر النطاق للحفظ</h2>
          <p style="margin:0;color:var(--muted);max-width:420px;line-height:1.7;">
            حدّد السورة أو الصفحات التي تريد اختبار حفظك فيها أولاً، ثم ابدأ التسميع بصوتك.
          </p>
          <button type="button" id="btn-lock-open-range" class="icon-btn primary" style="padding:10px 22px;font-size:1rem;">
            تحديد النطاق (سورة / صفحة)
          </button>
        </div>

        <!-- Interactive Hifdh Canvas -->
        <div id="hifdh-canvas" class="mushaf-card hidden">
          <div id="hifdh-words-container" class="mushaf-inner-frame"></div>
        </div>
      </section>

    </main>
  </div>

  <!-- Persistent Audio Bar -->
  <div id="audio-bar" class="audio-bar hidden" role="region" aria-label="مشغل التلاوة">
    <div class="audio-bar-inner">
      <div class="audio-controls">
        <button type="button" id="btn-audio-prev" class="icon-btn" title="الآية السابقة">⏮</button>
        <button type="button" id="btn-audio-play" class="icon-btn primary" title="تشغيل / إيقاف مؤقت">▶️</button>
        <button type="button" id="btn-audio-next" class="icon-btn" title="الآية التالية">⏭</button>
        <button type="button" id="btn-audio-stop" class="icon-btn" title="إيقاف">⏹</button>
        <span id="audio-status-label" style="font-size:0.84rem;font-weight:700;padding:0 4px;">جاري التحضير</span>
      </div>

      <div class="audio-meta">
        <select id="select-reciter" class="audio-select" aria-label="اختر القارئ">
          <option value="hosary_warsh">الحصري (ورش)</option>
          <option value="ibrahim_dosary">الدوسري (ورش)</option>
          <option value="abdulbasit_warsh">عبد الباسط (ورش)</option>
        </select>
        <button type="button" id="btn-audio-speed" class="icon-btn" title="سرعة التلاوة">1.0x</button>
        <button type="button" id="btn-audio-repeat" class="icon-btn" title="تكرار الآية">تكرار ×1</button>
        <button type="button" id="btn-audio-loop" class="icon-btn" title="حلقة أ ← ب">حلقة أ←ب</button>
      </div>
    </div>
  </div>

  <!-- Shared Modal Backdrop & Container -->
  <div id="modal-backdrop" class="modal-backdrop hidden" role="dialog" aria-modal="true">
    <div id="modal-sheet" class="modal-sheet"></div>
  </div>

  <!-- Application Scripts -->
  <script src="./assets/js/warshTajwid.js?v=4"></script>
  <script src="./assets/js/wordMatcher.js?v=4"></script>
  <script src="./assets/js/audioPlayer.js?v=4"></script>
  <script src="./assets/js/voiceRecorder.js?v=4"></script>
  <script src="./assets/js/app.js?v=4"></script>
  <script>
    if ('serviceWorker' in navigator) {
      window.addEventListener('load', () => {
        navigator.serviceWorker.register('./sw.js').catch(() => {});
      });
    }
  </script>
</body>
</html>

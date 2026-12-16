<?php
declare(strict_types=1);
header('Content-Type: text/html; charset=utf-8');
?>
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>سياسة الخصوصية — مصحف ورش للحفظ</title>
  <link rel="icon" type="image/svg+xml" href="./assets/icon.svg">
  <style>
    body {
      margin: 0;
      padding: 24px 16px;
      background: #F6EFE0;
      color: #2B2118;
      font-family: 'Noto Naskh Arabic', 'Segoe UI', Tahoma, Arial, sans-serif;
      line-height: 1.85;
    }
    .card {
      max-width: 820px;
      margin: 0 auto;
      background: #FBF6EA;
      border: 1.5px solid #D9CBB2;
      border-radius: 16px;
      padding: 24px;
    }
    .head {
      display: flex;
      align-items: center;
      gap: 12px;
      border-bottom: 1px solid #D9CBB2;
      padding-bottom: 14px;
      margin-bottom: 18px;
    }
    .head img {
      width: 44px;
      height: 44px;
      border-radius: 10px;
    }
    h1 { margin: 0; font-size: 1.45rem; color: #12583E; }
    h2 { font-size: 1.12rem; color: #5D4037; margin-top: 20px; }
    .ltr { direction: ltr; text-align: left; font-family: system-ui, -apple-system, Segoe UI, sans-serif; }
    hr { border: none; border-top: 1px solid #D9CBB2; margin: 24px 0; }
  </style>
</head>
<body>
  <main class="card">
    <div class="head">
      <img src="./assets/icon.svg" alt="مصحف ورش للحفظ">
      <div>
        <h1>سياسة الخصوصية — تطبيق مصحف ورش للحفظ</h1>
        <small>com.warshhifdh.app • آخر تحديث: 15 ديسمبر 2026</small>
      </div>
    </div>

    <h2>١. نظرة عامة</h2>
    <p>يحترم تطبيق <strong>مصحف ورش للحفظ</strong> خصوصيتك بشكل كامل. التطبيق مصمم للعمل دون حساب مستخدم، ودون إعلانات، ودون أي أدوات تتبع أو تحليلات.</p>

    <h2>٢. البيانات والصوتيات (معالجة محلية ١٠٠٪)</h2>
    <ul>
      <li><strong>الميكروفون (RECORD_AUDIO)</strong>: يُستخدم فقط عند بدء التسميع (اختبار الحفظ). يتم تحليل التلاوة <strong>محلياً بالكامل على جهازك</strong> عبر نموذج Whisper المدمج، ولا يتم إرسال أي تسجيل صوتي إلى أي خادم خارجي.</li>
      <li><strong>التسجيل المحلي</strong>: يُحفظ آخر تسجيل مؤقتاً داخل مساحة التطبيق الخاصة على جهازك لتمكينك من الاستماع إليه ومراجعة أخطائك.</li>
      <li><strong>سجل الحفظ والمفضلة</strong>: يُحفظ سجل الجلسات والعلامات المرجعية محلياً على جهازك فقط.</li>
    </ul>

    <h2>٣. الاتصال بالإنترنت (INTERNET)</h2>
    <p>يُستخدم الاتصال بالإنترنت فقط لتشغيل وبث التلاوات الصوتية القرآنية برواية ورش عن نافع من خوادم الصوتيات العامة (<code>mp3quran.net</code> و <code>everyayah.com</code>) مع التخزين المؤقت محلياً لتسهيل الاستماع.</p>

    <h2>٤. عدم جمع أو مشاركة البيانات</h2>
    <p>لا يجمع التطبيق أي بيانات شخصية (الاسم، البريد الإلكتروني، الموقع الجغرافي، المعرفات الإعلانية)، ولا يشارك أي بيانات مع أطراف ثالثة.</p>

    <hr>

    <div class="ltr">
      <h2>Privacy Policy (English)</h2>
      <p><strong>Quran Warsh Hifdh</strong> (<code>com.warshhifdh.app</code>) does not collect, store, sell, or share any personal data. The app contains no ads and no analytics SDKs.</p>
      <ul>
        <li><strong>Microphone (RECORD_AUDIO)</strong>: Used solely when the user starts a memorization recitation check. Voice recognition runs <strong>100% locally on-device</strong> via embedded Whisper; no audio is uploaded to external servers.</li>
        <li><strong>Local Storage</strong>: Bookmarks, reading position, theme preferences, and memorization history are stored strictly locally on the user's device.</li>
        <li><strong>Internet</strong>: Used solely to stream Warsh Quran recitations from public audio CDNs (<code>mp3quran.net</code>, <code>everyayah.com</code>).</li>
      </ul>

      <h2>Politique de confidentialité (Français)</h2>
      <p><strong>Quran Warsh Hifdh</strong> (<code>com.warshhifdh.app</code>) ne collecte, ne vend et ne partage aucune donnée personnelle. L'application ne contient aucune publicité ni traceur.</p>
      <ul>
        <li><strong>Microphone (RECORD_AUDIO)</strong> : utilisé uniquement pour la vérification de mémorisation (Hifdh), traitée <strong>100 % localement sur l'appareil</strong>. Aucun audio n'est envoyé vers un serveur externe.</li>
        <li><strong>Stockage local</strong> : marque-pages, progression et historique restent sur votre appareil.</li>
        <li><strong>Internet</strong> : utilisé uniquement pour la lecture audio des récitateurs Warsh.</li>
      </ul>
    </div>
  </main>
</body>
</html>

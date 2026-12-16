const CACHE_NAME = 'warsh-hifdh-v4';
const APP_SHELL = [
  './',
  './index.php',
  './manifest.webmanifest',
  './assets/icon.svg',
  './assets/logo.png',
  './assets/css/app.css',
  './assets/js/warshTajwid.js',
  './assets/js/wordMatcher.js',
  './assets/js/audioPlayer.js',
  './assets/js/voiceRecorder.js',
  './assets/js/app.js',
  './api/font.php',
  './api/index_data.php'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(APP_SHELL)).then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;

  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  // Never cache speech status/AI endpoints
  if (url.pathname.includes('/api/speech.php')) return;

  // Cache-first for font, static assets, and index data; network-first with cache fallback for pages
  const isStatic =
    url.pathname.includes('/assets/') ||
    url.pathname.includes('/api/font.php') ||
    url.pathname.includes('/api/index_data.php');

  if (isStatic) {
    event.respondWith(
      caches.match(req).then((cached) => {
        if (cached) return cached;
        return fetch(req).then((res) => {
          if (res.ok) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy));
          }
          return res;
        });
      })
    );
    return;
  }

  event.respondWith(
    fetch(req)
      .then((res) => {
        if (res.ok) {
          const copy = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, copy));
        }
        return res;
      })
      .catch(() => caches.match(req))
  );
});

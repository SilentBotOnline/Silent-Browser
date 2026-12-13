/**
 * Silent Browser — Production Service Worker
 * Pre-caches core UI shells for <50ms instant offline-ready launches
 * Preserves strict network-first routing for api.php endpoints and search routing.
 */

const CACHE_NAME = 'silent-browser-v0.8.1-20261206';
const PRECACHE_ASSETS = [
  '/',
  '/index.html',
  '/app.js',
  '/js/theme.js',
  '/css/design-system.css',
  '/opensearch.xml',
  '/assets/brand/manifest.webmanifest',
  '/favicon.ico',
  '/favicon.svg',
  '/assets/brand/icons/favicon/favicon.svg',
  '/assets/brand/icons/favicon/favicon-32.png',
  '/assets/brand/icons/favicon/favicon-16.png',
  '/assets/brand/logo/silent-browsers-emblem-transparent-256.png',
  '/assets/brand/icons/pwa/icon-192.png',
  '/assets/brand/icons/pwa/icon-512.png',
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches
      .open(CACHE_NAME)
      .then((cache) => {
        return cache.addAll(PRECACHE_ASSETS).catch((err) => {
          console.warn('[SilentBrowser SW] Pre-cache item failed non-fatally:', err);
        });
      })
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys.map((key) => {
            if (key !== CACHE_NAME) {
              return caches.delete(key);
            }
          })
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  const url = new URL(req.url);

  // Network-first for api.php, dynamic actions, non-GET, and search query routes
  if (
    req.method !== 'GET' ||
    url.pathname.includes('api.php') ||
    url.pathname.includes('webhooks.php') ||
    url.pathname.includes('search.php') ||
    url.searchParams.has('action')
  ) {
    event.respondWith(
      fetch(req).catch(() => {
        return new Response(
          JSON.stringify({ ok: false, error: 'Offline - network connection unavailable' }),
          {
            headers: { 'Content-Type': 'application/json' },
            status: 503,
          }
        );
      })
    );
    return;
  }

  // Stale-while-revalidate for local origin shell assets
  if (url.origin === self.location.origin) {
    event.respondWith(
      caches.match(req).then((cachedResp) => {
        const fetchPromise = fetch(req)
          .then((networkResp) => {
            if (networkResp && networkResp.status === 200) {
              const respClone = networkResp.clone();
              caches.open(CACHE_NAME).then((cache) => cache.put(req, respClone));
            }
            return networkResp;
          })
          .catch(() => cachedResp);

        return cachedResp || fetchPromise;
      })
    );
    return;
  }

  // Default passthrough
  event.respondWith(fetch(req));
});

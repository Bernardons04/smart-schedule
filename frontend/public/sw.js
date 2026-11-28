// SmartSchedule — Vanilla Service Worker
// Scope: Fallback de contingência offline estrito para navegação
// RESTRAINTS: ZERO cache de dados de negócio (API, agendamentos, clientes e métricas).

const CACHE_NAME = 'smartschedule-offline-v1';

const STATIC_PRECACHE_URLS = [
  '/offline',
  '/icons/icon-192.png',
  '/icons/icon-maskable-512.png',
  '/icons/apple-touch-icon.png',
  '/favicon.ico',
];

// Install: pre-cache static offline fallback page and icons
self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => {
      return cache.addAll(STATIC_PRECACHE_URLS);
    }).then(() => {
      return self.skipWaiting();
    })
  );
});

// Activate: clean up older SmartSchedule caches
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) => {
      return Promise.all(
        keys.map((key) => {
          if (key.startsWith('smartschedule-') && key !== CACHE_NAME) {
            return caches.delete(key);
          }
        })
      );
    }).then(() => {
      return self.clients.claim();
    })
  );
});

// Fetch: intercept ONLY HTML navigation requests for offline fallback
self.addEventListener('fetch', (event) => {
  const request = event.request;

  // 1. Never intercept non-GET requests (mutations, posts)
  if (request.method !== 'GET') {
    return;
  }

  // 2. Strict Bypass: Never intercept or cache backend API calls (/api/v1/*) or Supabase auth calls
  const url = new URL(request.url);
  if (
    url.pathname.startsWith('/api/v1/') ||
    url.hostname.includes('supabase.co') ||
    url.pathname.startsWith('/auth/')
  ) {
    return;
  }

  // 3. For navigation requests (opening a page), attempt Network-First with /offline fallback
  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request).catch(async () => {
        const cache = await caches.open(CACHE_NAME);
        const cachedFallback = await cache.match('/offline');
        if (cachedFallback) {
          return cachedFallback;
        }
        return new Response('Sem conexão com a internet.', {
          status: 503,
          headers: { 'Content-Type': 'text/plain; charset=utf-8' },
        });
      })
    );
    return;
  }

  // 4. For precached static icons/assets, serve from cache if network fails
  if (
    url.pathname.startsWith('/icons/') ||
    url.pathname === '/favicon.ico'
  ) {
    event.respondWith(
      caches.match(request).then((cachedResponse) => {
        return cachedResponse || fetch(request);
      })
    );
  }
});

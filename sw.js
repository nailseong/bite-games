// 페이지는 새 버전을 먼저 받고, 인터넷이 없으면 저장본을 씀. 나머지는 저장본 먼저.
// 글꼴이나 아이콘을 바꾸면 V를 올린다.
const V = 'bite-v2';
const FILES = ['./', 'manifest.webmanifest', 'fonts/jua.woff2', 'icons/icon-192.png'];
self.addEventListener('install', e => e.waitUntil(caches.open(V).then(c => c.addAll(FILES)).then(() => self.skipWaiting())));
self.addEventListener('activate', e => e.waitUntil(
  caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith('bite-') && k !== V).map(k => caches.delete(k)))).then(() => self.clients.claim())));
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method !== 'GET' || u.origin !== location.origin) return;
  if (e.request.mode === 'navigate') {
    e.respondWith(fetch(e.request).then(r => {
      if (r.ok) { const k = r.clone(); caches.open(V).then(c => c.put(e.request.url.split('#')[0].split('?')[0], k)); }
      return r;
    }).catch(() => caches.match(e.request.url.split('#')[0].split('?')[0])));
    return;
  }
  e.respondWith(caches.match(e.request).then(m => m || fetch(e.request)));
});

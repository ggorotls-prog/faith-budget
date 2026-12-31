// 화면을 이 폰에 받아 둔 것으로 먼저 열고, 뒤에서 새로 받는다(2026-12-31 룡 「클릭하는 속도 0.1초로」).
// 화면 파일만 다룬다. 기록(내용)과 다른 주소는 손대지 않는다. 새 화면이 왔으면 화면에 알린다(fresh).
// 앱은 …/faith-budget/, 브라우저는 money.mpyo.kr/ 로 연다. 앞 주소는 다른 앱과 저장소를 같이 쓰므로 이름을 따로 둔다
const CACHE = 'fin-shell-v1', HOME = new URL('./', self.location).pathname;
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (e) => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.mode !== 'navigate' || url.origin !== location.origin || url.pathname !== HOME) return;
  if (url.searchParams.has('code') || url.searchParams.has('error')) return; // 구글 로그인에서 돌아온 주소
  e.respondWith((async () => {
    const old = await (await caches.open(CACHE)).match(url.pathname), was = old ? old.clone() : null;
    const net = fetch(e.request).then(async (res) => {
      if (!res.ok || res.redirected) return res;
      const changed = was && (await was.text()) !== (await res.clone().text());
      await (await caches.open(CACHE)).put(url.pathname, res.clone());
      if (changed) for (const wait of [0, 1500]) { // 화면이 아직 듣기 전일 수 있어 두 번 알린다
        await new Promise((r) => setTimeout(r, wait));
        (await self.clients.get(e.resultingClientId || e.clientId))?.postMessage({ fresh: true });
      }
      return res;
    });
    if (old) { e.waitUntil(net.catch(() => {})); return old; }
    return net;
  })());
});

const CACHE_NAME = "inclusave-pwa-v3";
const APP_SHELL = [
  "/",
  "/index.html",
  "/styles.css?v=20261229pwa",
  "/dual_feed.css?v=20261229df1",
  "/echo_auth.js",
  "/emulator.js?v=20261229pwa",
  "/dual_feed.js?v=20261229df1",
  "/alerts_hub.html",
  "/alerts_hub.css",
  "/alerts_hub.js",
  "/p2.html",
  "/p2.css",
  "/p2.js",
  "/campaigns.html",
  "/manifest.webmanifest",
  "/assets/icon-192.png",
  "/assets/icon-512.png"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(APP_SHELL)).catch(() => {})
  );
  self.skipWaiting();
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    )
  );
  self.clients.claim();
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.pathname.startsWith("/v1/")) {
    event.respondWith(
      fetch(req).catch(() => new Response(
        JSON.stringify({ error: "OFFLINE", detail: "No connection. Live data is unavailable." }),
        { status: 503, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } }
      ))
    );
    return;
  }
  event.respondWith(
    fetch(req)
      .then((res) => {
        if (res && res.status === 200 && url.origin === self.location.origin) {
          const clone = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, clone)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(req).then((cached) => cached || caches.match("/")))
  );
});

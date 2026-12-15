// Offline: keeps the app's files on the phone. Bump VERSION when files change so phones pick up the update.
const VERSION = "ff-web-3.2.0";
const FILES = [
  "./", "index.html", "manifest.webmanifest", "css/app.css",
  "js/app.js", "js/ui.js", "js/data.js", "js/music.js", "js/sinhala.js", "js/audio.js", "js/lang-si.js",
  "js/songs.js", "js/setlists.js", "js/tuner.js", "js/fretboard.js", "js/practice.js",
  "js/listen.js", "js/listen-core.js", "js/analyze-worker.js", "js/scan-core.js", "js/cloud.js",
  "fonts/bricolage_bold.ttf", "fonts/bricolage_extrabold.ttf", "fonts/atkinson_regular.ttf", "fonts/atkinson_bold.ttf",
  "icons/icon-180.png", "icons/icon-192.png", "icons/icon-512.png", "icons/maskable-512.png",
];
self.addEventListener("install", (e) => { e.waitUntil(caches.open(VERSION).then((c) => c.addAll(FILES)).then(() => self.skipWaiting())); });
self.addEventListener("activate", (e) => {
  e.waitUntil(caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== VERSION).map((k) => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener("fetch", (e) => {
  if (e.request.method !== "GET" || new URL(e.request.url).origin !== location.origin) return;
  // network first, so updates arrive when online; the saved copy when offline
  e.respondWith(fetch(e.request).then((r) => {
    const copy = r.clone();
    if (r.ok) caches.open(VERSION).then((c) => c.put(e.request, copy));
    return r;
  }).catch(() => caches.match(e.request, { ignoreSearch: true }).then((m) => m || caches.match("index.html"))));
});

/*
 * Topt Studio WebServer site shell cache.
 * Bump CACHE_NAME when the HTML app shell changes so returning visitors
 * receive the new version after the service worker updates.
 */
const CACHE_PREFIX = "toptstudio-webserver-shell-";
const CACHE_NAME = `${CACHE_PREFIX}v1`;
const APP_SHELL_URL = new URL("./", self.registration.scope).href;
const APP_SHELL_PATH = new URL(APP_SHELL_URL).pathname;
const INDEX_PATH = new URL("index.html", APP_SHELL_URL).pathname;

self.addEventListener("install", (event) => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE_NAME);
    const response = await fetch(new Request(APP_SHELL_URL, { cache: "reload" }));

    if (!response.ok) {
      throw new Error(`Unable to cache the app shell: HTTP ${response.status}`);
    }

    await cache.put(APP_SHELL_URL, response);
    await self.skipWaiting();
  })());
});

self.addEventListener("activate", (event) => {
  event.waitUntil((async () => {
    const cacheNames = await caches.keys();
    const oldShellCaches = cacheNames.filter(
      (name) => name.startsWith(CACHE_PREFIX) && name !== CACHE_NAME
    );

    await Promise.all(oldShellCaches.map((name) => caches.delete(name)));
    await self.clients.claim();
  })());
});

self.addEventListener("fetch", (event) => {
  const request = event.request;

  // Only serve the static app shell from Cache Storage. Do not intercept
  // uploads, downloads, API calls, authenticated data, or third-party URLs.
  if (request.method !== "GET" || request.mode !== "navigate") return;

  const requestUrl = new URL(request.url);
  if (
    requestUrl.origin !== self.location.origin ||
    requestUrl.search !== "" ||
    (requestUrl.pathname !== APP_SHELL_PATH && requestUrl.pathname !== INDEX_PATH)
  ) {
    // Preserve dynamic/query-driven routes such as download and app actions.
    return;
  }

  event.respondWith((async () => {
    const cache = await caches.open(CACHE_NAME);
    const cachedShell = await cache.match(APP_SHELL_URL);

    // Cache-first avoids another HTML request on repeat launches.
    if (cachedShell) return cachedShell;

    // A first visit must be online so the shell can be cached.
    try {
      const response = await fetch(request);
      if (response.ok) await cache.put(APP_SHELL_URL, response.clone());
      return response;
    } catch {
      return new Response(
        "This site has not been cached yet. Connect once, open the site, and then it will be available offline.",
        {
          status: 503,
          headers: { "Content-Type": "text/plain; charset=utf-8" }
        }
      );
    }
  })());
});

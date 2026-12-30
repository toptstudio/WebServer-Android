const SHELL_CACHE_PREFIX = "toptstudio-webserver-shell-";
const SHELL_CACHE_NAME = `${SHELL_CACHE_PREFIX}v3`;
const ASSET_CACHE_PREFIX = "toptstudio-webserver-assets-";
const ASSET_CACHE_NAME = `${ASSET_CACHE_PREFIX}v4`;
const APP_SHELL_URL = new URL("./", self.registration.scope).href;
const APP_SHELL_PATH = new URL(APP_SHELL_URL).pathname;
const INDEX_PATH = new URL("index.html", APP_SHELL_URL).pathname;
const GOOGLE_FONTS_CSS_URL =
  "https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600&family=JetBrains+Mono:wght@400;500&family=Newsreader:ital,opsz,wght@0,6..72,300..500;1,6..72,400&display=swap";

const APP_ASSET_URLS = new Set([
  new URL("assets/css/app.css", APP_SHELL_URL).href,
  new URL("assets/js/app.js", APP_SHELL_URL).href,
  new URL("assets/js/site-runtime.js", APP_SHELL_URL).href,
]);

async function cacheRequiredAsset(cache, url) {
  const request = new Request(url, { cache: "reload" });
  const response = await fetch(request);

  if (!response.ok) {
    throw new Error(`Unable to cache app asset: HTTP ${response.status} (${url})`);
  }

  await cache.put(request, response);
}

async function cacheExternalAsset(cache, url, mode) {
  try {
    const request = new Request(url, { mode, cache: "reload" });
    const response = await fetch(request);

    if (response.ok || response.type === "opaque") {
      await cache.put(request, response);
    }
  } catch {
    // External font caching is optional; the site has system-font fallbacks.
  }
}

function isApprovedStaticAsset(request, url) {
  if (request.method !== "GET" || url.protocol !== "https:") {
    return false;
  }

  if (url.origin === self.location.origin) {
    return (
      APP_ASSET_URLS.has(url.href) &&
      (request.destination === "style" || request.destination === "script")
    );
  }

  return (
    (request.destination === "style" && url.href === GOOGLE_FONTS_CSS_URL) ||
    (request.destination === "font" && url.hostname === "fonts.gstatic.com")
  );
}

self.addEventListener("install", (event) => {
  event.waitUntil(
    (async () => {
      const shellCache = await caches.open(SHELL_CACHE_NAME);
      const shellResponse = await fetch(
        new Request(APP_SHELL_URL, { cache: "reload" })
      );

      if (!shellResponse.ok) {
        throw new Error(`Unable to cache the app shell: HTTP ${shellResponse.status}`);
      }

      await shellCache.put(APP_SHELL_URL, shellResponse);

      const assetCache = await caches.open(ASSET_CACHE_NAME);
      await Promise.all([
        ...Array.from(APP_ASSET_URLS, (url) => cacheRequiredAsset(assetCache, url)),
        cacheExternalAsset(assetCache, GOOGLE_FONTS_CSS_URL, "cors"),
      ]);

      await self.skipWaiting();
    })()
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    (async () => {
      const cacheNames = await caches.keys();
      const currentCaches = new Set([SHELL_CACHE_NAME, ASSET_CACHE_NAME]);
      const obsoleteCaches = cacheNames.filter(
        (name) =>
          (name.startsWith(SHELL_CACHE_PREFIX) ||
            name.startsWith(ASSET_CACHE_PREFIX)) &&
          !currentCaches.has(name)
      );

      await Promise.all(obsoleteCaches.map((name) => caches.delete(name)));
      await self.clients.claim();
    })()
  );
});

self.addEventListener("fetch", (event) => {
  const request = event.request;

  if (request.method !== "GET") {
    return;
  }

  if (request.destination === "image") {
    event.respondWith(fetch(new Request(request, { cache: "no-store" })));
    return;
  }

  const url = new URL(request.url);

  if (request.mode !== "navigate") {
    if (!isApprovedStaticAsset(request, url)) {
      return;
    }

    event.respondWith(
      (async () => {
        const assetCache = await caches.open(ASSET_CACHE_NAME);

        try {
          const networkRequest =
            url.origin === self.location.origin
              ? new Request(request, { cache: "no-cache" })
              : request;
          const response = await fetch(networkRequest);

          if (response.ok || response.type === "opaque") {
            await assetCache.put(request, response.clone());
            return response;
          }

          return (await assetCache.match(request)) || response;
        } catch {
          return (await assetCache.match(request)) || Response.error();
        }
      })()
    );

    return;
  }

  if (
    url.origin !== self.location.origin ||
    url.search !== "" ||
    (url.pathname !== APP_SHELL_PATH && url.pathname !== INDEX_PATH)
  ) {
    return;
  }

  event.respondWith(
    (async () => {
      const shellCache = await caches.open(SHELL_CACHE_NAME);

      try {
        const response = await fetch(new Request(request, { cache: "no-cache" }));

        if (response.ok) {
          await shellCache.put(APP_SHELL_URL, response.clone());
          return response;
        }

        return (await shellCache.match(APP_SHELL_URL)) || response;
      } catch {
        return (
          (await shellCache.match(APP_SHELL_URL)) ||
          new Response(
            "This site has not been cached yet. Connect once, open the site, and then it will be available offline.",
            {
              status: 503,
              headers: { "Content-Type": "text/plain; charset=utf-8" },
            }
          )
        );
      }
    })()
  );
});

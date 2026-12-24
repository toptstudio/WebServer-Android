/*
 * Topt Studio WebServer site shell and static-asset cache.
 *
 * The HTML shell and approved static assets are cache-first for repeat visits.
 * Query-string navigations, app actions, downloads, uploads and API requests
 * are never intercepted.
 */
const SHELL_CACHE_PREFIX = "toptstudio-webserver-shell-";
const SHELL_CACHE_NAME = `${SHELL_CACHE_PREFIX}v2`;
const ASSET_CACHE_PREFIX = "toptstudio-webserver-assets-";
const ASSET_CACHE_NAME = `${ASSET_CACHE_PREFIX}v1`;

const APP_SHELL_URL = new URL("./", self.registration.scope).href;
const APP_SHELL_PATH = new URL(APP_SHELL_URL).pathname;
const INDEX_PATH = new URL("index.html", APP_SHELL_URL).pathname;

const BRAND_ICON_URL =
  "https://raw.githubusercontent.com/toptstudio/WebServer-Android/Offline-Mode/res/mipmap-xxxhdpi/ic_launcher.png";
const GOOGLE_FONTS_CSS_URL =
  "https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600&family=JetBrains+Mono:wght@400;500&family=Newsreader:ital,opsz,wght@0,6..72,300..500;1,6..72,400&display=swap";
const HERO_IMAGE_URL =
  "https://material-image.website.xin/5327380653223963/WSG20261223212231000001/553ee920-c7fc-4bba-bae2-b04502d30f5c.webp";

async function cacheExternalAsset(cache, url, mode) {
  try {
    const request = new Request(url, { mode, cache: "reload" });
    const response = await fetch(request);

    // Opaque responses are expected for the cross-origin image assets.
    if (response.ok || response.type === "opaque") {
      await cache.put(request, response);
    }
  } catch {
    // Third-party assets are best-effort; they must not prevent SW install.
  }
}

function isApprovedStaticAsset(request, url) {
  if (request.method !== "GET" || url.protocol !== "https:") return false;

  if (url.href === BRAND_ICON_URL) return true;

  if (
    request.destination === "style" &&
    url.href === GOOGLE_FONTS_CSS_URL
  ) {
    return true;
  }

  if (
    request.destination === "font" &&
    url.hostname === "fonts.gstatic.com"
  ) {
    return true;
  }

  return (
    request.destination === "image" &&
    url.href === HERO_IMAGE_URL
  );
}

self.addEventListener("install", (event) => {
  event.waitUntil((async () => {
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
      cacheExternalAsset(assetCache, BRAND_ICON_URL, "no-cors"),
      cacheExternalAsset(assetCache, GOOGLE_FONTS_CSS_URL, "cors"),
      cacheExternalAsset(assetCache, HERO_IMAGE_URL, "no-cors")
    ]);

    await self.skipWaiting();
  })());
});

self.addEventListener("activate", (event) => {
  event.waitUntil((async () => {
    const cacheNames = await caches.keys();
    const keep = new Set([SHELL_CACHE_NAME, ASSET_CACHE_NAME]);
    const obsoleteCaches = cacheNames.filter((name) =>
      (name.startsWith(SHELL_CACHE_PREFIX) ||
        name.startsWith(ASSET_CACHE_PREFIX)) &&
      !keep.has(name)
    );

    await Promise.all(obsoleteCaches.map((name) => caches.delete(name)));
    await self.clients.claim();
  })());
});

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;

  const requestUrl = new URL(request.url);

  // Cache only the exact static root navigations, without query parameters.
  // Downloads and application actions commonly use query strings.
  if (request.mode === "navigate") {
    if (
      requestUrl.origin !== self.location.origin ||
      requestUrl.search !== "" ||
      (requestUrl.pathname !== APP_SHELL_PATH &&
        requestUrl.pathname !== INDEX_PATH)
    ) {
      return;
    }

    event.respondWith((async () => {
      const cache = await caches.open(SHELL_CACHE_NAME);
      const cachedShell = await cache.match(APP_SHELL_URL);
      if (cachedShell) return cachedShell;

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

    return;
  }

  // Keep only a small allowlist of static, public assets for offline rendering.
  // Never cache arbitrary third-party requests or private application data.
  if (!isApprovedStaticAsset(request, requestUrl)) return;

  event.respondWith((async () => {
    const cache = await caches.open(ASSET_CACHE_NAME);
    const cachedAsset = await cache.match(request);
    if (cachedAsset) return cachedAsset;

    try {
      const response = await fetch(request);
      if (response.ok || response.type === "opaque") {
        await cache.put(request, response.clone());
      }
      return response;
    } catch {
      return Response.error();
    }
  })());
});

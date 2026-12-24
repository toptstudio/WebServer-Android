import {
  SITE, NAV_LINKS, MOBILE_TABS, PRODUCT_FACTS, EDITIONS, HIGHLIGHTS,
  FEED_FILTERS, FEED_POSTS, INSTALL_STEPS, INSTALL_NOTE, SERVER_STEPS,
  NETWORK_MODES, NETWORK_NOTE, SECURE_POINTS, PERMISSIONS, PRIVACY_NOTE,
  SCREENSHOTS, screenshotUrl, RELEASE_HIGHLIGHTS, ROADMAP, USE_CASES,
  CAPABILITY_GROUPS, TROUBLESHOOTING, FAQ_CATEGORIES, FAQS,
  COMPARISON_CHECKED, COMPARISON_COLUMNS, COMPARISON_ROWS, COMPARISON_NOTE
} from './siteData.js';

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];
const HERO_IMAGE_DARK = 'https://material-image.website.xin/5327380653223963/WSG20261223212231000001/1cd7e814-8200-45a5-9bf4-d5b3cbf2c4d8.webp';
const HERO_IMAGE_LIGHT = 'https://material-image.website.xin/5327380653223963/WSG20261223212231000001/950ca513-d0f5-467d-84ee-4caf581e1294.webp';
function getThemeMode() {
  return document.documentElement.dataset.theme === 'light' ? 'light' : 'dark';
}
function getHeroImage(mode = getThemeMode()) {
  return mode === 'light' ? HERO_IMAGE_LIGHT : HERO_IMAGE_DARK;
}
function getEditionCover(edition, mode = getThemeMode()) {
  const fallback = edition.id === 'offline' ? 'assets/offline-mode-cover.webp' : 'assets/online-mode-cover.webp';
  const dark = edition.coverUrl || fallback;
  return mode === 'light' ? (edition.coverUrlLight || dark) : dark;
}
function syncThemeImages() {
  const mode = getThemeMode();
  $$('[data-theme-image]').forEach((img) => {
    const next = mode === 'light' ? img.dataset.themeLightSrc : img.dataset.themeDarkSrc;
    if (next && img.getAttribute('src') !== next) img.setAttribute('src', next);
  });
}
const offlineEdition = EDITIONS.find((item) => item.id === 'offline') || EDITIONS[0];
const onlineEdition = EDITIONS.find((item) => item.id === 'online') || EDITIONS[1];

const ICON_PATHS = {
  download: '<path d="M12 15V3"/><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m7 10 5 5 5-5"/>',
  terminal: '<path d="M12 19h8"/><path d="m4 17 6-6-6-6"/>',
  radar: '<path d="M19.07 4.93A10 10 0 0 0 6.99 3.34"/><path d="M4 6h.01"/><path d="M2.29 9.62A10 10 0 1 0 21.31 8.35"/><path d="M16.24 7.76A6 6 0 1 0 8.23 16.67"/><path d="M12 18h.01"/><path d="M17.99 11.66A6 6 0 0 1 15.77 16.67"/><circle cx="12" cy="12" r="2"/><path d="m13.41 10.59 5.66-5.66"/>',
  wifi: '<path d="M12 20h.01"/><path d="M2 8.82a15 15 0 0 1 20 0"/><path d="M5 12.859a10 10 0 0 1 14 0"/><path d="M8.5 16.429a5 5 0 0 1 7 0"/>',
  shield: '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
  key: '<path d="M2.586 17.414A2 2 0 0 0 2 18.828V21a1 1 0 0 0 1 1h3a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h1a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h.172a2 2 0 0 0 1.414-.586l.814-.814a6.5 6.5 0 1 0-4-4z"/><circle cx="16.5" cy="7.5" r=".5" fill="currentColor"/>',
  wrench: '<path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.106-3.105c.32-.322.863-.22.983.218a6 6 0 0 1-8.259 7.057l-7.91 7.91a1 1 0 0 1-2.999-3l7.91-7.91a6 6 0 0 1 7.057-8.259c.438.12.54.662.219.984z"/>',
  scale: '<path d="M12 3v18"/><path d="m19 8 3 8a5 5 0 0 1-6 0zV7"/><path d="M3 7h1a17 17 0 0 0 8-2 17 17 0 0 0 8 2h1"/><path d="m5 8 3 8a5 5 0 0 1-6 0zV7"/><path d="M7 21h10"/>',
  rss: '<path d="M4 11a9 9 0 0 1 9 9"/><path d="M4 4a16 16 0 0 1 16 16"/><circle cx="5" cy="19" r="1"/>',
  server: '<rect width="20" height="8" x="2" y="2" rx="2" ry="2"/><rect width="20" height="8" x="2" y="14" rx="2" ry="2"/><line x1="6" x2="6.01" y1="6" y2="6"/><line x1="6" x2="6.01" y1="18" y2="18"/>',
  help: '<circle cx="12" cy="12" r="10"/><path d="M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3"/><path d="M12 17h.01"/>',
  external: '<path d="M7 7h10v10"/><path d="M7 17 17 7"/>',
  arrowUpRight: '<path d="M7 7h10v10"/><path d="M7 17 17 7"/>',
  arrowRight: '<path d="M5 12h14"/><path d="m12 5 7 7-7 7"/>',
  copy: '<rect width="14" height="14" x="8" y="8" rx="2" ry="2"/><path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"/>',
  pin: '<path d="M12 17v5"/><path d="M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  search: '<path d="m21 21-4.34-4.34"/><circle cx="11" cy="11" r="8"/>',
  close: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
  plus: '<path d="M5 12h14"/><path d="M12 5v14"/>',
  chevronDown: '<path d="m6 9 6 6 6-6"/>',
  chevronLeft: '<path d="m15 18-6-6 6-6"/>',
  chevronRight: '<path d="m9 18 6-6-6-6"/>',
  mail: '<path d="m22 7-8.991 5.727a2 2 0 0 1-2.009 0L2 7"/><rect x="2" y="4" width="20" height="16" rx="2"/>',
};
function icon(name, classes = 'h-4 w-4') {
  return `<svg xmlns="http://www.w3.org/2000/svg" aria-hidden="true" class="${classes}" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${ICON_PATHS[name] || ICON_PATHS.arrowRight}</svg>`;
}

function esc(value) {
  return String(value ?? '').replace(/[&<>"']/g, (char) => ({ '&':'&amp;', '<':'&lt;', '>':'&gt;', '"':'&quot;', "'":'&#39;' })[char]);
}
function externalLink(href, label) {
  return `<a href="${esc(href)}" target="_blank" rel="noreferrer" class="inline-flex items-center gap-1 text-xray-dim transition-colors hover:text-xray-mint focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">${esc(label)}${icon('arrowUpRight','h-3.5 w-3.5')}</a>`;
}

let activeFilter = 'All';
let networkMode = 'wifi';
const doneSteps = new Set();
const openFixes = new Set();
let helpQuery = '';
let faqCategory = 'All';
let activeScreenshot = null;
let toastTimer = null;
let scrollFrame = 0;

function renderHeader() {
  return `<header class="relative z-40 border-b border-xray-soft/[0.07] bg-xray-dark/90 md:sticky md:top-0 md:z-50 md:bg-xray-dark/85 md:backdrop-blur-xl">
    <div class="mx-auto flex h-14 max-w-[1220px] items-center justify-between gap-2 px-4 sm:px-5 md:h-16 md:gap-3 md:px-10">
      <a href="#top" class="flex min-w-0 shrink-0 items-center gap-2 rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint md:gap-2.5">
        <img src="${esc(SITE.iconUrl)}" alt="" width="32" height="32" loading="eager" decoding="async" class="h-7 w-7 rounded-[4px] bg-xray-dark object-contain ring-1 ring-inset ring-xray-mint/30 md:h-8 md:w-8">
        <span class="font-mono text-[14px] font-semibold tracking-tight text-xray-bone md:text-[15px]">ToptStudio</span>
      </a>
      <nav aria-label="Page sections" class="hidden items-center gap-1 md:flex">
        ${NAV_LINKS.map((link) => `<a href="${esc(link.href)}" data-nav-section="${esc(link.href.slice(1))}" class="whitespace-nowrap rounded-full px-3.5 py-2 text-[13px] transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint text-xray-dim hover:text-xray-bone">${esc(link.label)}</a>`).join('')}
      </nav>
      <a href="#download" class="inline-flex h-8 shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full bg-xray-mint px-3 font-mono text-[11.5px] font-semibold text-xray-accent-ink transition-colors hover:bg-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-bone focus-visible:ring-offset-2 focus-visible:ring-offset-xray-dark md:h-9 md:px-4 md:text-[12.5px]">Get the APK ${icon('download','h-3.5 w-3.5')}</a>
    </div>
  </header>`;
}
function renderMobileTabs() {
  return `<nav aria-label="Quick sections" class="fixed inset-x-0 bottom-0 z-50 border-t border-xray-soft/[0.08] bg-xray-dark/95 pb-[env(safe-area-inset-bottom)] md:hidden"><div class="grid grid-cols-5">${MOBILE_TABS.map((tab) => `<a href="${esc(tab.href)}" data-nav-section="${esc(tab.href.slice(1))}" class="flex min-h-[48px] flex-col items-center justify-center gap-0.5 px-1 text-[10px] leading-none transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-xray-mint text-xray-dim hover:text-xray-bone">${icon(tab.icon,'h-4 w-4')}<span>${esc(tab.label)}</span></a>`).join('')}</div></nav>`;
}

function renderHero() {
  return `<section class="relative overflow-x-clip border-b border-xray-soft/[0.07]">
    <div aria-hidden="true" class="pointer-events-none absolute inset-0 overflow-hidden">
      <div class="xray-grid absolute inset-0 opacity-[0.22]"></div><div class="xray-scanlines absolute inset-0 opacity-70"></div>
      <div class="absolute -left-24 top-4 h-[520px] w-[520px] rounded-full" style="background:radial-gradient(circle,rgb(var(--xray-mint)/0.12),transparent 64%)"></div>
      <div class="absolute -right-24 bottom-0 h-[460px] w-[460px] rounded-full" style="background:radial-gradient(circle,rgb(var(--xray-green)/0.10),transparent 66%)"></div>
    </div>
    <div class="relative mx-auto grid max-w-[1220px] items-center gap-6 px-5 pb-10 pt-5 sm:gap-8 sm:pb-14 sm:pt-7 md:px-10 md:pb-20 md:pt-10 lg:grid-cols-[1.04fr_0.96fr]">
      <div class="relative z-10">
        <div class="flex items-center gap-3">
          <span class="relative inline-flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-[5px] bg-xray-dark ring-1 ring-inset ring-xray-mint/30">
            <img src="${esc(SITE.iconUrl)}" alt="" width="56" height="56" loading="eager" decoding="async" class="h-full w-full object-contain"><span aria-hidden="true" class="xray-scanlines absolute inset-0 opacity-60"></span>
          </span>
          <div class="min-w-0"><p class="font-mono text-[13.5px] font-semibold text-xray-bone">WebServer-Android</p><p class="mt-0.5 flex flex-wrap items-center gap-x-2 text-[12px] text-xray-dim"><span>by ToptStudio</span><span aria-hidden="true">/</span><span class="text-xray-mint">Open source, MIT</span></p></div>
        </div>
        <h1 class="mt-6 max-w-[620px] text-balance font-mono text-[36px] font-semibold leading-[1.08] tracking-[-0.03em] text-xray-bone sm:mt-7 sm:text-[52px] lg:text-[70px]">Your phone is the web server.</h1>
        <p class="mt-4 max-w-[500px] text-pretty text-[14px] leading-relaxed text-xray-dim sm:mt-5 sm:text-[15px] md:text-[16px]">WebServer-Android turns an Android phone into an HTTP/HTTPS file server, media streamer and static host. Under 0.5 MB, no account, no ads.</p>
        <div class="mt-6 flex flex-wrap gap-2.5 sm:mt-7 sm:gap-3">
          <a href="#download" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full bg-xray-mint px-4 font-mono text-[12.5px] font-semibold text-xray-accent-ink transition-colors hover:bg-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-bone focus-visible:ring-offset-2 focus-visible:ring-offset-xray-dark sm:h-11 sm:px-5 sm:text-[13px]">Get the APK ${icon('download','h-4 w-4')}</a>
          <a href="#install" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full border border-xray-mint/30 bg-xray-soft/[0.03] px-4 font-mono text-[12.5px] text-xray-bone transition-colors hover:border-xray-mint/70 hover:text-xray-mint active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint sm:h-11 sm:px-5 sm:text-[13px]">Read install steps ${icon('terminal','h-4 w-4')}</a>
        </div>
        <dl class="mt-7 grid max-w-[600px] grid-cols-2 gap-x-4 gap-y-3 border-t border-xray-soft/[0.08] pt-4 sm:mt-9 sm:grid-cols-5 sm:gap-x-5 sm:gap-y-4 sm:pt-5">
          ${PRODUCT_FACTS.map((fact) => `<div class="min-w-0"><dt class="font-mono text-[10.5px] text-xray-dim">${esc(fact.label)}</dt><dd class="mt-1 font-mono text-[13px] tabular-nums text-xray-bone">${esc(fact.value)}</dd></div>`).join('')}
        </dl>
      </div>
      <div id="hero-visual" class="relative mx-auto flex aspect-square w-full max-w-[540px] cursor-crosshair items-center justify-center p-2" aria-label="X-ray style Android phone server illustration">
        <div aria-hidden="true" class="xray-ring pointer-events-none absolute inset-[7%] rounded-full opacity-60"></div>
        <div aria-hidden="true" class="pointer-events-none absolute inset-[15%] rounded-full border border-xray-mint/15"></div>
        <div aria-hidden="true" class="pointer-events-none absolute inset-[24%] rounded-full border border-dashed border-xray-mint/20"></div>
        <div id="hero-glow" aria-hidden="true" class="pointer-events-none absolute inset-0 transition-opacity duration-300" style="opacity:.25;background:radial-gradient(240px circle at 50% 50%,rgb(var(--xray-mint)/.2),rgb(var(--xray-green)/.08) 38%,transparent 70%);-webkit-mask-image:radial-gradient(circle at 50% 50%,black 34%,transparent 66%);mask-image:radial-gradient(circle at 50% 50%,black 34%,transparent 66%);mix-blend-mode:screen"></div>
        <div id="hero-artwork" class="relative w-full transition-transform duration-150 ease-out will-change-transform" style="transform:perspective(1050px) rotateX(0deg) rotateY(0deg) scale3d(1,1,1)">
          <img id="hero-image" data-theme-image="hero" data-theme-dark-src="${HERO_IMAGE_DARK}" data-theme-light-src="${HERO_IMAGE_LIGHT}" src="${getHeroImage()}" alt="X-ray style cover of an upright Android smartphone revealing PC server racks and circuit traces inside" width="1024" height="1024" loading="eager" fetchpriority="high" decoding="async" class="aspect-square w-full select-none object-contain" style="filter:none;-webkit-mask-image:radial-gradient(closest-side,#000 72%,rgba(0,0,0,.88) 85%,transparent 100%);mask-image:radial-gradient(closest-side,#000 72%,rgba(0,0,0,.88) 85%,transparent 100%)">
          <div aria-hidden="true" class="xray-sweep pointer-events-none absolute inset-x-[16%] top-0 h-[2px] bg-gradient-to-r from-transparent via-xray-mint/70 to-transparent"></div>
        </div>
        <span aria-hidden="true" class="absolute left-1 top-1 font-mono text-[10px] text-xray-mint/60">MIN SDK 21</span><span aria-hidden="true" class="absolute right-1 top-1 font-mono text-[10px] text-xray-mint/60">HTTP/1.1</span><span aria-hidden="true" class="absolute bottom-1 left-1 font-mono text-[10px] text-xray-mint/60">mDNS / 9999</span><span aria-hidden="true" class="absolute bottom-1 right-1 font-mono text-[10px] text-xray-mint/60">TARGET SDK 36</span>
      </div>
    </div>
  </section>`;
}
function renderTrust() {
  return `<section class="border-b border-xray-soft/[0.07] py-8 md:py-16"><div class="mx-auto max-w-[1120px] px-5 md:px-10"><p id="trust-reading" aria-label="No account. No cloud. No tracking. Your files stay on the local network unless you open a tunnel." class="font-mono text-[20px] font-medium leading-snug tracking-tight text-xray-bone sm:text-[26px] md:text-[34px]"><span aria-hidden="true"><span data-read-phrase>No account.</span> <span data-read-phrase>No cloud.</span> <span data-read-phrase>No tracking.</span> <span data-read-phrase>Your files stay on the local network unless you open a tunnel.</span></span></p></div></section>`;
}
function renderEditions() {
  return `<section id="download" class="py-10 sm:py-14 md:py-24"><div class="mx-auto max-w-[1220px] px-5 md:px-10">
    <div class="max-w-2xl"><h2 class="text-balance font-mono text-[26px] font-semibold leading-tight tracking-tight text-xray-bone sm:text-[32px] md:text-[44px]">Pick your build.</h2><p class="mt-3 text-pretty text-[14px] leading-relaxed text-xray-dim sm:mt-4 sm:text-[15px]">Both editions serve files from the phone. Offline stays on the local network; Online adds an optional tunnel for remote access.</p></div>
    <div class="mt-6 grid gap-5 sm:mt-8 md:grid-cols-2">
      ${EDITIONS.map((edition) => `<article data-spotlight class="v4-spotlight xray-panel xray-edge group flex flex-col overflow-hidden rounded-2xl border border-xray-line/70">
        <div class="scroll-image-reveal aspect-[16/9] overflow-hidden"><img data-theme-image="edition" data-theme-dark-src="${esc(getEditionCover(edition, 'dark'))}" data-theme-light-src="${esc(getEditionCover(edition, 'light'))}" src="${esc(getEditionCover(edition))}" alt="${esc(edition.mediaAlt)}" loading="lazy" decoding="async" class="h-full w-full object-cover"></div>
        <div class="flex flex-1 flex-col p-5 sm:p-6 md:p-7">
          <div class="flex flex-wrap items-center justify-between gap-2"><h3 class="font-mono text-xl font-semibold text-xray-bone sm:text-2xl">${esc(edition.name)}</h3><span class="rounded-md border border-xray-mint/30 bg-xray-mint/10 px-3 py-1 font-mono text-[11px] text-xray-mint">${esc(edition.version)}</span></div>
          <p class="mt-1 font-mono text-[12px] text-xray-mint">${esc(edition.tagline)}</p><p class="mt-3 text-[14px] leading-relaxed text-xray-dim">${esc(edition.description)}</p><p class="mt-3 text-[13px] leading-relaxed text-xray-dim/90">${esc(edition.fit)}</p>
          <div class="mt-5 flex flex-wrap gap-2 font-mono text-[11px] text-xray-dim"><span class="rounded-md border border-xray-soft/10 px-2.5 py-1">Android 5.0+</span><span class="rounded-md border border-xray-soft/10 px-2.5 py-1">Under 0.5 MB</span><span class="rounded-md border border-xray-soft/10 px-2.5 py-1">MIT License</span></div>
          <div class="mt-auto flex flex-wrap gap-2 pt-6"><a href="${esc(edition.downloadUrl)}" target="_blank" rel="noreferrer" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full bg-xray-mint px-4 font-mono text-[12px] font-semibold text-xray-accent-ink transition-colors hover:bg-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-bone focus-visible:ring-offset-2 focus-visible:ring-offset-xray-dark sm:h-11 sm:px-5 sm:text-[12.5px]">${esc(edition.downloadLabel)} ${icon('download','h-4 w-4')}</a><button type="button" data-copy="${esc(edition.downloadUrl)}" data-copy-message="${esc(edition.name)} APK link copied" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full border border-xray-soft/[0.12] px-4 font-mono text-[12px] text-xray-dim transition-colors hover:border-xray-mint/50 hover:text-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint sm:h-11 sm:text-[12.5px]">${icon('copy','h-3.5 w-3.5')}Copy link</button></div>
        </div></article>`).join('')}
    </div><p class="mt-4 max-w-3xl text-[12.5px] leading-relaxed text-xray-dim">Each download button opens that edition's APK file on the official GitHub Releases page. No account or payment is needed.</p>
  </div></section>`;
}
function renderHighlights() {
  const highlightIcons = {download:'download',terminal:'terminal',radar:'radar',wifi:'wifi',shield:'shield',key:'key',wrench:'wrench',scale:'scale'};
  return `<section aria-label="Quick shortcuts" class="pt-6 md:pt-14"><div class="mx-auto max-w-[1220px] px-5 md:px-10"><div class="no-scrollbar flex gap-5 overflow-x-auto overflow-y-hidden px-1 py-1 md:flex-wrap md:overflow-visible">${HIGHLIGHTS.map((item) => `<a href="#${esc(item.target)}" class="group flex w-[84px] shrink-0 flex-col items-center gap-2 text-center focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint focus-visible:ring-offset-2 focus-visible:ring-offset-xray-dark"><span class="relative flex h-[72px] w-[72px] items-center justify-center rounded-2xl border border-xray-mint/25 p-[4px] transition-colors group-hover:border-xray-mint/70"><span aria-hidden="true" class="xray-ring absolute inset-0 rounded-full opacity-50 transition-opacity group-hover:opacity-100"></span><span class="relative flex h-full w-full items-center justify-center rounded-2xl border border-xray-mint/15 bg-xray-panel">${icon(highlightIcons[item.icon] || 'arrowRight','h-5 w-5 text-xray-mint')}</span></span><span class="text-[11px] leading-tight text-xray-dim transition-colors group-hover:text-xray-bone">${esc(item.label)}</span></a>`).join('')}</div></div></section>`;
}

function renderComparison() {
  const tone = (value) => value.startsWith('Not') ? 'text-xray-dim' : (value === 'Yes' || value.startsWith('Yes,') || value.startsWith('Free')) ? 'text-xray-mint' : 'text-xray-bone';
  return `<section id="compare" class="border-t border-xray-soft/[0.07] py-10 sm:py-14 md:py-24"><div class="mx-auto max-w-[1220px] px-5 md:px-10">
    <div class="max-w-2xl"><h2 class="text-balance font-mono text-[26px] font-semibold leading-tight tracking-tight text-xray-bone sm:text-[32px] md:text-[44px]">How it compares.</h2><p class="mt-3 text-pretty text-[14px] leading-relaxed text-xray-dim sm:mt-4 sm:text-[15px]">A side-by-side of what each official listing states, checked on ${esc(COMPARISON_CHECKED)}.</p></div>
    <div class="xray-panel xray-edge mt-6 overflow-hidden rounded-2xl border border-xray-line/70 sm:mt-8"><div role="region" aria-label="Scrollable comparison table" tabindex="0" class="no-scrollbar overflow-x-auto overflow-y-hidden rounded-2xl py-1 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-xray-mint"><table class="w-full min-w-[880px] border-collapse text-left"><caption class="sr-only">Feature comparison of WebServer-Android, KSWEB, AWebServer and Localhost Lite</caption>
      <thead><tr class="border-b border-xray-soft/[0.09]"><th scope="col" class="sticky left-0 z-10 w-[180px] bg-xray-panel px-3 py-3.5 text-left align-bottom font-mono text-[11px] font-normal text-xray-dim sm:px-4 sm:py-4 md:px-5">Feature</th>${COMPARISON_COLUMNS.map((col)=>{const own=col.id==='toptstudio';return `<th scope="col" class="px-3 py-3.5 text-left align-bottom sm:px-4 sm:py-4 md:px-5 ${own?'bg-xray-mint/[0.05]':''}"><span class="block font-mono text-[13px] ${own?'text-xray-mint':'text-xray-bone'}">${esc(col.name)}</span><span class="mt-1 block text-[11px] font-normal leading-snug text-xray-dim">${esc(col.developer)}</span></th>`}).join('')}</tr></thead>
      <tbody>${COMPARISON_ROWS.map((row)=>`<tr class="border-t border-xray-soft/[0.06]"><th scope="row" class="sticky left-0 z-10 bg-xray-panel px-3 py-3 text-left align-top text-[12.5px] font-medium leading-relaxed text-xray-bone sm:px-4 sm:py-3.5 sm:text-[13px] md:px-5">${esc(row.feature)}</th>${COMPARISON_COLUMNS.map((col)=>{const value=row.values[col.id];const own=col.id==='toptstudio';return `<td class="px-3 py-3 align-top text-[12px] leading-relaxed sm:px-4 sm:py-3.5 sm:text-[12.5px] md:px-5 ${own?'bg-xray-mint/[0.04]':''} ${tone(value)}">${esc(value)}</td>`}).join('')}</tr>`).join('')}</tbody>
    </table></div></div>
    <div class="mt-4 flex flex-col gap-3 md:flex-row md:items-start md:justify-between"><p class="max-w-2xl text-[12px] leading-relaxed text-xray-dim">${esc(COMPARISON_NOTE)}</p><ul class="flex flex-wrap gap-x-5 gap-y-2 text-[12px]">${COMPARISON_COLUMNS.map(col=>`<li>${externalLink(col.sourceUrl,col.sourceLabel)}</li>`).join('')}</ul></div>
  </div></section>`;
}

function renderInstallBody() {
  const doneCount = INSTALL_STEPS.filter((step) => doneSteps.has(step.id)).length;
  const percent = Math.round((doneCount / INSTALL_STEPS.length) * 100);
  return `<div><ol class="space-y-2.5">${INSTALL_STEPS.map((step,index)=>{const done=doneSteps.has(step.id);return `<li data-step="${esc(step.id)}" class="rounded-xl border px-4 py-3 transition-colors ${done?'border-xray-mint/35 bg-xray-mint/[0.06]':'border-xray-soft/[0.08] bg-xray-dark/30'}"><label class="flex cursor-pointer items-start gap-3"><input type="checkbox" ${done?'checked':''} data-install-step="${esc(step.id)}" aria-label="${esc(step.title)}" class="mt-1 h-4 w-4 shrink-0 accent-xray-mint"><span class="min-w-0"><span class="flex flex-wrap items-baseline gap-x-2"><span class="font-mono text-[10.5px] text-xray-mint">${String(index+1).padStart(2,'0')}</span><span class="text-[14.5px] font-medium leading-snug ${done?'text-xray-dim line-through decoration-xray-mint/40':'text-xray-bone'}">${esc(step.title)}</span></span><span class="mt-1 block text-[13px] leading-relaxed text-xray-dim">${esc(step.detail)}</span></span></label></li>`}).join('')}</ol>
    <div class="mt-4 flex flex-wrap items-center justify-between gap-3"><p class="font-mono text-[11px] tabular-nums text-xray-dim" id="install-progress-text">${doneCount} of ${INSTALL_STEPS.length} steps checked</p><div class="h-1.5 w-32 overflow-hidden rounded-sm bg-xray-soft/10"><div id="install-progress-fill" class="h-full rounded-sm bg-xray-mint transition-[width] duration-300" style="width:${percent}%"></div></div></div>
    <p id="install-complete" class="mt-3 rounded-xl border border-xray-mint/30 bg-xray-mint/[0.08] px-4 py-3 text-[13px] text-xray-bone" ${doneCount===INSTALL_STEPS.length?'':'hidden'}>All six steps checked. Open the setup post to start the server.</p><p class="mt-4 text-[12.5px] leading-relaxed text-xray-dim">${esc(INSTALL_NOTE)}</p></div>`;
}
function renderServerBody() {
  const current = NETWORK_MODES.find((item)=>item.id===networkMode) || NETWORK_MODES[0];
  return `<div><ol class="space-y-3">${SERVER_STEPS.map((step,index)=>`<li class="flex gap-3"><span class="mt-0.5 inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-lg border border-xray-mint/30 bg-xray-mint/[0.08] font-mono text-[10.5px] text-xray-mint">${index+1}</span><span class="min-w-0"><span class="block text-[14px] font-medium leading-snug text-xray-bone">${esc(step.title)}</span><span class="mt-0.5 block text-[13px] leading-relaxed text-xray-dim">${esc(step.detail)}</span></span></li>`).join('')}</ol>
    <div id="network-modes" class="mt-6 rounded-xl border border-xray-soft/[0.08] bg-xray-dark/30 p-4 md:p-5"><div class="flex flex-wrap items-center justify-between gap-3"><h4 class="font-mono text-[14px] text-xray-bone">Which network are you on?</h4><div class="flex flex-wrap gap-2" role="group" aria-label="Network mode">${NETWORK_MODES.map((mode)=>`<button type="button" data-network-mode="${mode.id}" aria-pressed="${mode.id===networkMode}" class="min-h-[40px] whitespace-nowrap rounded-full border px-4 py-2 font-mono text-[11.5px] transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint ${mode.id===networkMode?'border-xray-mint bg-xray-mint font-semibold text-xray-accent-ink':'border-xray-soft/[0.12] text-xray-dim hover:border-xray-mint/40 hover:text-xray-bone'}">${esc(mode.label)}</button>`).join('')}</div></div>
    <p id="network-detail" class="mt-3 text-[13px] leading-relaxed text-xray-dim">${esc(current.detail)}</p><div class="mt-3 flex flex-wrap items-center gap-2"><code id="network-hint" class="min-w-0 break-all rounded-lg border border-xray-mint/25 bg-xray-mint/[0.06] px-3 py-2 font-mono text-[12px] text-xray-mint">${esc(current.hint)}</code><button type="button" data-copy="${esc(current.hint)}" data-copy-message="Address copied" class="inline-flex h-9 items-center gap-1.5 whitespace-nowrap rounded-full border border-xray-soft/[0.12] px-3.5 font-mono text-[11.5px] text-xray-dim transition-colors hover:border-xray-mint/45 hover:text-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">${icon('copy','h-3.5 w-3.5')}Copy address</button></div><p class="mt-3 text-[12px] leading-relaxed text-xray-dim">${esc(NETWORK_NOTE)}</p></div></div>`;
}
function renderSecureBody() {
  return `<ul class="space-y-3">${SECURE_POINTS.map((point)=>`<li class="rounded-xl border border-xray-soft/[0.08] bg-xray-dark/30 px-4 py-3.5"><p class="flex items-center gap-2 text-[14px] font-medium text-xray-bone">${icon('check','h-4 w-4 shrink-0 text-xray-mint')}${esc(point.title)}</p><p class="mt-1.5 pl-6 text-[13px] leading-relaxed text-xray-dim">${esc(point.detail)}</p></li>`).join('')}</ul>`;
}
function renderPermissionsBody() {
  return `<div><div class="no-scrollbar overflow-x-auto overflow-y-hidden rounded-xl border border-xray-soft/[0.08] bg-xray-dark/25 py-1"><table class="w-full min-w-[640px] text-left text-[13px]"><caption class="sr-only">Android permissions requested by WebServer-Android and why each one is used</caption><thead><tr class="border-b border-xray-soft/[0.08] font-mono text-[11px] text-xray-dim"><th scope="col" class="px-4 py-3 font-normal">Permission</th><th scope="col" class="px-4 py-3 font-normal">When</th><th scope="col" class="px-4 py-3 font-normal">Why</th></tr></thead><tbody>${PERMISSIONS.map((row)=>`<tr class="border-b border-xray-soft/[0.06] last:border-b-0"><td class="px-4 py-3 align-top font-mono text-[11.5px] leading-relaxed text-xray-mint">${esc(row.permission)}</td><td class="whitespace-nowrap px-4 py-3 align-top text-[12px] text-xray-bone">${esc(row.status)}</td><td class="px-4 py-3 align-top leading-relaxed text-xray-dim">${esc(row.reason)}</td></tr>`).join('')}</tbody></table></div><p class="mt-4 text-[12.5px] leading-relaxed text-xray-dim">${esc(PRIVACY_NOTE)}</p></div>`;
}
function renderScreenshotsBody() {
  return `<div><ul class="no-scrollbar flex gap-3 overflow-x-auto overflow-y-hidden py-1 pb-2 md:grid md:grid-cols-3 md:gap-3 md:overflow-visible md:pb-0">${SCREENSHOTS.map((shot,index)=>`<li class="w-[148px] shrink-0 md:w-auto"><button type="button" data-open-shot="${index}" class="group relative block w-full overflow-hidden rounded-xl border border-xray-soft/10 bg-xray-dark text-left transition-colors hover:border-xray-mint/45 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint" aria-label="Open screenshot: ${esc(shot.caption)}"><img src="${esc(screenshotUrl(shot.file))}" alt="${esc(shot.alt)}" loading="lazy" decoding="async" class="aspect-[9/16] w-full object-cover object-top transition-transform duration-500 ease-out group-hover:scale-[1.03]"><span class="pointer-events-none absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/85 to-transparent px-2.5 pb-2 pt-6 text-[10.5px] leading-tight text-white/90">${esc(shot.caption)}</span></button></li>`).join('')}</ul></div>`;
}
function renderReleaseBody() {
  return `<div class="grid gap-5 md:grid-cols-[1.15fr_0.85fr]"><div><h4 class="font-mono text-[14px] text-xray-bone">Version 1.0.0 highlights</h4><ul class="mt-3 space-y-2.5 text-[13px] leading-relaxed text-xray-dim">${RELEASE_HIGHLIGHTS.map((item)=>`<li class="flex gap-2.5"><span aria-hidden="true" class="mt-[7px] h-1 w-1 shrink-0 rounded-full bg-xray-mint"></span><span>${esc(item)}</span></li>`).join('')}</ul></div><div class="rounded-xl border border-xray-soft/[0.08] bg-xray-dark/30 p-4"><h4 class="font-mono text-[14px] text-xray-bone">On the roadmap</h4><p class="mt-1 text-[11.5px] text-xray-dim">Planned, not shipped.</p><ul class="mt-3 space-y-2 text-[13px] text-xray-dim">${ROADMAP.map((item)=>`<li class="flex items-center gap-2">${icon('arrowRight','h-3.5 w-3.5 shrink-0 text-xray-mint')}${esc(item)}</li>`).join('')}</ul></div></div>`;
}
function renderUseCasesBody() {
  return `<ul class="grid gap-3 sm:grid-cols-2">${USE_CASES.map((item,index)=>`<li class="rounded-xl border border-xray-soft/[0.08] bg-xray-dark/30 p-4"><span class="font-mono text-[10.5px] text-xray-mint">${String(index+1).padStart(2,'0')}</span><p class="mt-1 text-[14px] font-medium text-xray-bone">${esc(item.audience)}</p><p class="mt-1 text-[13px] leading-relaxed text-xray-dim">${esc(item.text)}</p></li>`).join('')}</ul>`;
}
function renderCapabilitiesBody() {
  return `<div class="grid gap-3 sm:grid-cols-2">${CAPABILITY_GROUPS.map((group)=>`<div class="rounded-xl border border-xray-soft/[0.08] bg-xray-dark/30 p-4"><h4 class="font-mono text-[13px] text-xray-bone">${esc(group.title)}</h4><ul class="mt-2 space-y-1.5 text-[12.5px] leading-relaxed text-xray-dim">${group.items.map((item)=>`<li class="flex gap-2"><span aria-hidden="true" class="mt-[7px] h-1 w-1 shrink-0 rounded-full bg-xray-mint"></span><span>${esc(item)}</span></li>`).join('')}</ul></div>`).join('')}</div>`;
}
function renderPostBody(post) {
  switch(post.kind) {
    case 'install': return renderInstallBody();
    case 'server': return renderServerBody();
    case 'secure': return renderSecureBody();
    case 'permissions': return renderPermissionsBody();
    case 'screenshots': return renderScreenshotsBody();
    case 'release': return renderReleaseBody();
    case 'usecases': return renderUseCasesBody();
    case 'capabilities': return renderCapabilitiesBody();
    default: return '';
  }
}
function renderPost(post) {
  return `<article id="${esc(post.id)}" class="xray-panel xray-edge overflow-hidden rounded-2xl border border-xray-soft/[0.09]"><header class="flex flex-wrap items-center gap-3 border-b border-xray-soft/[0.06] px-4 py-3.5 sm:px-5 sm:py-4 md:px-6"><img src="${esc(SITE.iconUrl)}" alt="" width="36" height="36" loading="lazy" decoding="async" class="h-9 w-9 rounded-[5px] bg-xray-dark object-contain ring-1 ring-inset ring-xray-mint/30"><div class="min-w-0"><p class="flex flex-wrap items-center gap-x-2 text-[13.5px] text-xray-bone"><span class="font-semibold">ToptStudio</span><span class="text-xray-dim">${esc(SITE.handle)}</span></p><p class="mt-0.5 text-[11px] text-xray-dim">${esc(post.meta)}</p></div><div class="ml-auto flex items-center gap-2">${post.pinned?`<span class="inline-flex items-center gap-1 rounded-md border border-xray-mint/35 bg-xray-mint/10 px-2.5 py-1 font-mono text-[10px] text-xray-mint">${icon('pin','h-3 w-3')}Pinned</span>`:''}<span class="rounded-md border border-xray-soft/10 px-2.5 py-1 font-mono text-[10px] text-xray-dim">${esc(post.tags[0])}</span></div></header>
    <div class="px-4 py-4 sm:px-5 sm:py-5 md:px-6 md:py-6"><h3 class="text-balance font-mono text-[18px] font-semibold leading-snug tracking-tight text-xray-bone sm:text-[20px] md:text-[24px]">${esc(post.title)}</h3><p class="mt-2.5 max-w-2xl text-[14px] leading-relaxed text-xray-dim">${esc(post.body)}</p><div class="mt-5">${renderPostBody(post)}</div></div>
    <footer class="flex flex-wrap items-center gap-2 border-t border-xray-soft/[0.06] px-4 py-2.5 sm:px-5 sm:py-3 md:px-6"><button type="button" data-copy-post="${esc(post.id)}" class="inline-flex h-9 items-center gap-2 whitespace-nowrap rounded-full border border-xray-soft/[0.12] px-3.5 font-mono text-[11.5px] text-xray-dim transition-colors hover:border-xray-mint/45 hover:text-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">${icon('copy','h-3.5 w-3.5')}Copy link</button><a href="#download" class="inline-flex h-9 items-center gap-1.5 whitespace-nowrap rounded-full px-3 font-mono text-[11.5px] text-xray-mint transition-colors hover:text-xray-bone focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">Get the APK ${icon('arrowRight','h-3.5 w-3.5')}</a></footer></article>`;
}
function renderFeed() {
  const posts = activeFilter === 'All' ? FEED_POSTS : FEED_POSTS.filter((post)=>post.tags.includes(activeFilter));
  return `<section id="feed" class="py-10 sm:py-14 md:py-20"><div class="mx-auto max-w-[1220px] px-5 md:px-10"><div class="max-w-2xl"><h2 class="text-balance font-mono text-[26px] font-semibold leading-tight tracking-tight text-xray-bone sm:text-[32px] md:text-[44px]">The ToptStudio feed.</h2><p class="mt-3 text-pretty text-[14px] leading-relaxed text-xray-dim sm:mt-4 sm:text-[15px]">Install notes, setup posts and release details. Filter by topic, or start with the pinned install guide.</p></div>
    <div class="mt-6 grid gap-8 sm:mt-8 lg:grid-cols-[minmax(0,1fr)_300px]"><div class="min-w-0"><div data-feed-tabs class="feed-tabs no-scrollbar sticky top-0 z-30 flex gap-1 overflow-x-auto overflow-y-hidden bg-xray-dark/85 py-2 backdrop-blur-lg sm:py-3 md:top-16 md:flex-wrap md:overflow-visible"><span data-feed-pill class="feed-pill" aria-hidden="true"></span>${FEED_FILTERS.map((item)=>{const active=activeFilter===item;return `<button type="button" data-feed-filter="${esc(item)}" aria-pressed="${active}" aria-label="Filter feed: ${esc(item)}" class="relative isolate inline-flex min-h-[40px] shrink-0 items-center justify-center whitespace-nowrap rounded-full px-3 py-2 font-mono text-[11.5px] transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint sm:px-3.5 sm:text-[12px] ${active?'text-xray-accent-ink':'text-xray-dim hover:text-xray-bone'}"><span class="relative">${esc(item)}</span></button>`}).join('')}</div>
    <div id="feed-post-list" class="space-y-5">${posts.map(renderPost).join('')}</div></div>
    <aside class="hidden lg:block"><div class="sticky top-24 space-y-4"><div class="xray-panel xray-edge rounded-2xl border border-xray-soft/[0.09] p-5"><div class="flex items-center gap-3"><img src="${esc(SITE.iconUrl)}" alt="" width="40" height="40" loading="lazy" decoding="async" class="h-10 w-10 rounded-[5px] bg-xray-dark object-contain ring-1 ring-inset ring-xray-mint/30"><div class="min-w-0"><p class="font-mono text-[13px] font-semibold text-xray-bone">WebServer-Android</p><p class="text-[11.5px] text-xray-dim">by ToptStudio</p></div></div><p class="mt-3 text-[12.5px] leading-relaxed text-xray-dim">A pocket HTTP/HTTPS server for local files, media and static sites.</p><dl class="mt-4 grid grid-cols-2 gap-x-3 gap-y-3 border-t border-xray-soft/[0.07] pt-4">${PRODUCT_FACTS.slice(0,4).map((fact)=>`<div class="min-w-0"><dt class="font-mono text-[10px] text-xray-dim">${esc(fact.label)}</dt><dd class="mt-0.5 font-mono text-[12px] text-xray-bone">${esc(fact.value)}</dd></div>`).join('')}</dl><a href="#download" class="mt-5 inline-flex h-10 w-full items-center justify-center gap-2 whitespace-nowrap rounded-full bg-xray-mint font-mono text-[12.5px] font-semibold text-xray-accent-ink transition-colors hover:bg-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-bone focus-visible:ring-offset-2 focus-visible:ring-offset-xray-dark">Get the APK ${icon('download','h-3.5 w-3.5')}</a></div>
    <div class="rounded-2xl border border-xray-soft/[0.09] p-5"><p class="font-mono text-[12px] text-xray-bone">Project links</p><ul class="mt-3 space-y-2.5 text-[12.5px]"><li>${externalLink(SITE.repoUrl,'Source on GitHub')}</li><li>${externalLink(SITE.releasesUrl,'All releases')}</li><li>${externalLink(SITE.issuesUrl,'Report an issue')}</li></ul></div></div></aside></div>
  </div></section>`;
}

function renderFixes() {
  const term=helpQuery.trim().toLowerCase();
  const filtered = !term ? TROUBLESHOOTING : TROUBLESHOOTING.filter((item)=>`${item.title} ${item.checks.join(' ')}`.toLowerCase().includes(term));
  if (!filtered.length) return '<p class="mt-5 text-[14px] text-xray-dim">No fixes match that search. Clear it to see all five cards.</p>';
  return `<div class="mt-5 grid gap-4 md:grid-cols-2">${filtered.map((item)=>{const open=openFixes.has(item.id);const contentId=`fix-content-${item.id}`;return `<article class="xray-panel xray-edge rounded-2xl border border-xray-line/70"><button type="button" data-toggle-fix="${esc(item.id)}" aria-expanded="${open}" aria-controls="${contentId}" aria-label="${esc(item.title)}: ${open?'hide checks':'show checks'}" class="flex w-full items-start justify-between gap-3 rounded-2xl p-4 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-xray-mint sm:gap-4 sm:p-5"><span class="text-[15px] font-medium leading-snug text-xray-bone">${esc(item.title)}</span>${icon('chevronDown',`mt-0.5 h-4 w-4 shrink-0 text-xray-mint transition-transform duration-200 ${open?'rotate-180':''}`)}</button>${open?`<ul id="${contentId}" class="space-y-2 border-t border-xray-soft/[0.06] px-4 pb-4 pt-3.5 text-[13px] leading-relaxed text-xray-dim sm:px-5 sm:pb-5 sm:pt-4 sm:text-[13.5px]">${item.checks.map((check)=>`<li class="flex gap-2.5"><span aria-hidden="true" class="mt-[7px] h-1 w-1 shrink-0 rounded-full bg-xray-mint"></span><span>${esc(check)}</span></li>`).join('')}</ul>`:''}</article>`}).join('')}</div>`;
}
function renderFaqs() {
  const term=helpQuery.trim().toLowerCase();
  const filtered=FAQS.filter((item)=> (faqCategory==='All'||item.category===faqCategory) && (!term||`${item.question} ${item.answer}`.toLowerCase().includes(term)));
  return {html:filtered.map((item)=>`<details class="group px-4 sm:px-5 md:px-6"><summary class="flex cursor-pointer list-none items-start justify-between gap-4 py-4 [&::-webkit-details-marker]:hidden"><span class="flex min-w-0 flex-wrap items-baseline gap-x-2.5 gap-y-1"><span class="font-mono text-[10.5px] text-xray-mint">${esc(item.category)}</span><span class="text-[14.5px] font-medium leading-snug text-xray-bone">${esc(item.question)}</span></span>${icon('plus','mt-0.5 h-4 w-4 shrink-0 text-xray-mint transition-transform duration-200 group-open:rotate-45')}</summary><p class="max-w-3xl pb-5 text-[13.5px] leading-relaxed text-xray-dim">${esc(item.answer)}</p></details>`).join(''),count:filtered.length};
}
function renderHelp() {
  const faq=renderFaqs();
  return `<section id="fix" class="border-t border-xray-soft/[0.07] py-10 sm:py-14 md:py-24"><div class="mx-auto max-w-[1120px] px-5 md:px-10">
    <div class="max-w-2xl"><h2 class="text-balance font-mono text-[26px] font-semibold leading-tight tracking-tight text-xray-bone sm:text-[32px] md:text-[44px]">Fixes and answers.</h2><p class="mt-3 text-pretty text-[14px] leading-relaxed text-xray-dim sm:mt-4 sm:text-[15px]">Start with the search, or open a card for the checks. The same search covers the troubleshooting notes and the FAQ.</p></div>
    <div class="mt-6 max-w-2xl sm:mt-8"><label for="help-search" class="mb-2 block font-mono text-[12px] text-xray-dim">Search fixes and questions</label><div class="relative">${icon('search','pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-xray-dim')}<input id="help-search" type="search" value="${esc(helpQuery)}" placeholder="Try IP, port, upload or HTTPS" class="h-11 w-full rounded-xl border border-xray-soft/[0.12] bg-xray-panel pl-10 pr-11 text-[14px] text-xray-bone placeholder:text-xray-dim/75 focus-visible:border-xray-mint/60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint/40 sm:h-12">${helpQuery?`<button type="button" data-clear-help-search aria-label="Clear search" class="absolute right-2 top-1/2 inline-flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-lg text-xray-dim transition-colors hover:text-xray-bone focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">${icon('close','h-4 w-4')}</button>`:''}</div></div>
    <div id="troubleshooting" class="mt-9 sm:mt-12"><h3 class="font-mono text-xl font-semibold text-xray-bone">Common fixes</h3><div id="fix-grid">${renderFixes()}</div></div>
    <div id="faq" class="mt-12 sm:mt-16"><div class="flex flex-col gap-5 md:flex-row md:items-end md:justify-between"><div><h3 class="font-mono text-xl font-semibold text-xray-bone">Questions people ask</h3><p class="mt-2 text-[14px] text-xray-dim">Editions, installation, networking, files and privacy.</p></div><div class="flex flex-wrap gap-2" role="group" aria-label="Filter questions by topic">${['All',...FAQ_CATEGORIES].map((cat)=>`<button type="button" data-faq-category="${esc(cat)}" aria-pressed="${faqCategory===cat}" class="whitespace-nowrap rounded-full border px-3.5 py-1.5 text-[12px] transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint ${faqCategory===cat?'border-xray-mint bg-xray-mint font-medium text-xray-accent-ink':'border-xray-soft/[0.12] text-xray-dim hover:border-xray-mint/40 hover:text-xray-bone'}">${esc(cat)}</button>`).join('')}</div></div>
    <p class="sr-only" aria-live="polite">${faq.count} questions shown</p><div id="faq-list" class="mt-6 divide-y divide-xray-soft/[0.07] rounded-2xl border border-xray-soft/[0.09] bg-xray-panel">${faq.html}</div><p id="faq-empty" class="mt-5 text-[14px] text-xray-dim" ${faq.count?'hidden':''}>No questions match that search. Try a shorter term or clear the search.</p></div>
    <div class="mt-10 flex flex-col gap-5 rounded-2xl border border-xray-line/70 xray-panel p-5 sm:mt-14 sm:p-6 md:flex-row md:items-center md:justify-between"><div><h3 class="font-mono text-lg font-semibold text-xray-bone">Still stuck?</h3><p class="mt-1.5 max-w-xl text-[13.5px] leading-relaxed text-xray-dim">Open an issue on GitHub or send an email with the phone model, Android version and the error you saw.</p></div><div class="flex flex-wrap gap-3"><a href="${esc(SITE.issuesUrl)}" target="_blank" rel="noreferrer" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full border border-xray-mint/35 px-4 font-mono text-[12.5px] text-xray-bone transition-colors hover:border-xray-mint hover:text-xray-mint active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">Open an issue ${icon('arrowUpRight','h-3.5 w-3.5')}</a><a href="mailto:${esc(SITE.contactEmail)}" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full border border-xray-soft/[0.12] px-4 font-mono text-[12.5px] text-xray-dim transition-colors hover:border-xray-mint/40 hover:text-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">${icon('mail','h-3.5 w-3.5')}${esc(SITE.contactEmail)}</a></div></div>
  </div></section>`;
}
function renderClosingCta() {
  return `<section class="border-t border-xray-soft/[0.07] py-10 sm:py-14 md:py-24"><div class="mx-auto max-w-[1120px] px-5 md:px-10"><div class="xray-panel xray-edge relative overflow-hidden rounded-3xl border border-xray-mint/20 p-5 sm:p-7 md:p-12"><div aria-hidden="true" class="xray-grid pointer-events-none absolute inset-0 opacity-[0.18]"></div><div class="relative max-w-2xl"><h2 class="text-balance font-mono text-[28px] font-semibold leading-[1.08] tracking-tight text-xray-bone sm:text-[36px] md:text-[50px]">Take the server with you.</h2><p class="mt-3 text-pretty text-[14px] leading-relaxed text-xray-dim sm:mt-4 sm:text-[15px]">Free, MIT licensed, under 0.5 MB. Pick Offline for local sharing or Online when you need a tunnel.</p><div class="mt-6 flex flex-wrap gap-2.5 sm:mt-7 sm:gap-3"><a href="${esc(offlineEdition?.downloadUrl || SITE.releasesUrl)}" target="_blank" rel="noreferrer" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full bg-xray-mint px-4 font-mono text-[12px] font-semibold text-xray-accent-ink transition-colors hover:bg-xray-bone active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-bone focus-visible:ring-offset-2 focus-visible:ring-offset-xray-dark sm:h-11 sm:px-5 sm:text-[12.5px]">Get the Offline APK ${icon('download','h-4 w-4')}</a><a href="${esc(onlineEdition?.downloadUrl || SITE.releasesUrl)}" target="_blank" rel="noreferrer" class="inline-flex h-10 items-center gap-2 whitespace-nowrap rounded-full border border-xray-mint/35 px-4 font-mono text-[12px] text-xray-bone transition-colors hover:border-xray-mint hover:text-xray-mint active:scale-[0.96] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint sm:h-11 sm:px-5 sm:text-[12.5px]">Get the Online APK ${icon('download','h-4 w-4')}</a></div><p class="mt-3 text-[12px] text-xray-dim">Download buttons open the APK files on GitHub Releases.</p></div></div><div class="mt-6 flex justify-end"><a href="#top" class="inline-flex items-center gap-1.5 font-mono text-[12px] text-xray-dim transition-colors hover:text-xray-bone focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">Back to top ${icon('arrowUpRight','h-3.5 w-3.5')}</a></div></div></section>`;
}
function renderFooter() {
  const links=[{label:'GitHub',href:SITE.repoUrl},{label:'Releases',href:SITE.releasesUrl},{label:'Issues',href:SITE.issuesUrl},{label:SITE.contactEmail,href:`mailto:${SITE.contactEmail}`}];
  return `<footer class="border-t border-xray-soft/[0.07] bg-xray-dark"><div class="mx-auto max-w-[1220px] px-5 py-10 md:px-10"><div class="flex flex-col gap-6 md:flex-row md:items-start md:justify-between"><div class="max-w-md"><div class="flex items-center gap-2.5"><img src="${esc(SITE.iconUrl)}" alt="" width="24" height="24" loading="lazy" decoding="async" class="h-6 w-6 rounded-[4px] bg-xray-dark object-contain ring-1 ring-inset ring-xray-mint/30"><span class="font-mono text-sm font-semibold text-xray-bone">ToptStudio</span></div><p class="mt-3 text-[13px] leading-relaxed text-xray-dim">WebServer-Android is free and open source under the MIT License. No ads, no tracking. Traffic stays on the local network unless you enable the tunnel in the Online edition.</p></div><div class="flex flex-col gap-3 md:items-end"><ul class="flex flex-wrap gap-x-5 gap-y-2 text-[13px]">${links.map((link)=>`<li><a href="${esc(link.href)}" ${link.href.startsWith('http')?'target="_blank" rel="noreferrer"':''} class="inline-flex items-center gap-1 text-xray-dim transition-colors hover:text-xray-bone focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">${esc(link.label)}${link.href.startsWith('http')?icon('arrowUpRight','h-3.5 w-3.5'):''}</a></li>`).join('')}</ul><p class="font-mono text-[11px] text-xray-dim">© 2026 ToptStudio · MIT License</p></div></div></div></div></footer>`;
}
function renderGalleryDialog() {
  if (activeScreenshot === null) return '';
  const shot=SCREENSHOTS[activeScreenshot];
  return `<div role="dialog" aria-modal="true" aria-label="Screenshot viewer: ${esc(shot.caption)}" class="fixed inset-0 z-[70] flex items-center justify-center bg-xray-dark/95 p-4 md:p-8"><button type="button" data-gallery-backdrop aria-label="Close screenshot viewer" class="absolute inset-0 cursor-default"></button><button type="button" data-gallery-close aria-label="Close screenshot viewer" class="absolute right-4 top-4 z-10 inline-flex h-10 w-10 items-center justify-center rounded-full border border-xray-soft/15 bg-xray-dark/70 text-xray-bone transition-colors hover:border-xray-mint/60 hover:text-xray-mint focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint md:right-8 md:top-8">${icon('close','h-5 w-5')}</button><button type="button" data-gallery-prev aria-label="Previous screenshot" class="absolute left-3 top-1/2 z-10 inline-flex h-10 w-10 -translate-y-1/2 items-center justify-center rounded-full border border-xray-soft/15 bg-xray-dark/70 text-xray-bone transition-colors hover:border-xray-mint/60 hover:text-xray-mint focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint md:left-8">${icon('chevronLeft','h-5 w-5')}</button><figure class="relative z-10 flex max-h-full w-full max-w-[520px] flex-col items-center gap-3"><img src="${esc(screenshotUrl(shot.file))}" alt="${esc(shot.alt)}" loading="eager" decoding="async" class="max-h-[74vh] w-auto max-w-full rounded-xl border border-xray-soft/10 object-contain"><figcaption class="text-center font-mono text-[11px] text-xray-dim">${esc(shot.caption)} · ${String(activeScreenshot+1).padStart(2,'0')} / ${String(SCREENSHOTS.length).padStart(2,'0')}</figcaption></figure><button type="button" data-gallery-next aria-label="Next screenshot" class="absolute right-3 top-1/2 z-10 inline-flex h-10 w-10 -translate-y-1/2 items-center justify-center rounded-full border border-xray-soft/15 bg-xray-dark/70 text-xray-bone transition-colors hover:border-xray-mint/60 hover:text-xray-mint focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint md:right-8">${icon('chevronRight','h-5 w-5')}</button></div>`;
}
function renderApp() {
  const app=$('#app');
  app.innerHTML = `<div class="flex min-h-[100dvh] flex-col bg-xray-dark pb-[calc(3rem+env(safe-area-inset-bottom))] md:pb-0">${renderHeader()}<div class="flex-1"><main id="top" class="bg-xray-dark">${renderHero()}${renderTrust()}${renderEditions()}${renderHighlights()}${renderComparison()}${renderFeed()}${renderHelp()}${renderClosingCta()}</main></div>${renderFooter()}${renderMobileTabs()}</div><div id="toast" role="status" aria-live="polite" class="fixed bottom-[calc(4rem+env(safe-area-inset-bottom))] left-1/2 z-[80] -translate-x-1/2 rounded-xl border border-xray-mint/35 bg-xray-dark/95 px-4 py-2 font-mono text-[12px] text-xray-bone shadow-lg transition-opacity duration-200 pointer-events-none opacity-0 md:bottom-8"></div><div id="gallery-root">${renderGalleryDialog()}</div>`;
}

function showToast(message) {
  const node=$('#toast'); if(!node) return;
  node.textContent=message; node.classList.remove('opacity-0'); node.classList.add('opacity-100');
  if(toastTimer) clearTimeout(toastTimer);
  toastTimer=setTimeout(()=>{node.classList.add('opacity-0');node.classList.remove('opacity-100');},1900);
}
async function copyText(text,message='Copied') {
  try {
    if(!navigator.clipboard?.writeText) throw new Error('Clipboard unavailable');
    await navigator.clipboard.writeText(text); showToast(message);
  } catch { showToast('Copy is not available in this browser. Select the text instead.'); }
}
function applyActiveNav() {
  const items=$$('[data-nav-section]');
  const probe=window.innerHeight*.38;
  let current='';
  for(const item of document.querySelectorAll('main section[id], #install, #server-setup, #fix, #faq')) {
    if(item.getBoundingClientRect().top<=probe) current=item.id;
  }
  for(const item of items) {
    const active=item.dataset.navSection===current;
    item.setAttribute('aria-current',active?'location':'false');
    item.classList.toggle('bg-xray-soft/[0.07]',active && item.closest('header'));
    item.classList.toggle('text-xray-bone',active && item.closest('header'));
    if(item.closest('nav[aria-label="Quick sections"]')) {
      item.classList.toggle('bg-xray-mint/[0.08]',active);
      item.classList.toggle('text-xray-mint',active);
    }
  }
}
function positionFeedPill() {
  const nav = $('[data-feed-tabs]');
  const pill = $('[data-feed-pill]', nav || document);
  const active = nav?.querySelector('[data-feed-filter][aria-pressed="true"]');
  if (!nav || !pill || !active) return;
  const navRect = nav.getBoundingClientRect();
  const activeRect = active.getBoundingClientRect();
  const x = activeRect.left - navRect.left + nav.scrollLeft;
  const y = activeRect.top - navRect.top + nav.scrollTop;
  pill.style.width = `${activeRect.width}px`;
  pill.style.height = `${activeRect.height}px`;
  pill.style.transform = `translate3d(${x}px, ${y}px, 0)`;
}
function setupFeedTabIndicator() {
  positionFeedPill();
  window.addEventListener('resize', positionFeedPill, { passive: true });
  window.addEventListener('orientationchange', () => requestAnimationFrame(positionFeedPill), { passive: true });
}
function renderFeedList() {
  const el=$('#feed-post-list');
  if(!el) return;
  const posts=activeFilter==='All'?FEED_POSTS:FEED_POSTS.filter((post)=>post.tags.includes(activeFilter));
  el.innerHTML=posts.map(renderPost).join('');
  $$('#feed [data-feed-filter]').forEach((btn)=>{
    const active=btn.dataset.feedFilter===activeFilter;
    btn.setAttribute('aria-pressed',String(active));
    btn.classList.toggle('text-xray-accent-ink',active);
    btn.classList.toggle('text-xray-dim',!active);
    btn.classList.toggle('hover:text-xray-bone',!active);
  });
  positionFeedPill();
}
function renderHelpResults() {
  const fixes=$('#fix-grid'); if(fixes) fixes.innerHTML=renderFixes();
  const faq=renderFaqs(); const faqList=$('#faq-list'); if(faqList) faqList.innerHTML=faq.html;
  const empty=$('#faq-empty'); if(empty) empty.hidden=faq.count>0;
  const live=$('#faq .sr-only[aria-live]'); if(live) live.textContent=`${faq.count} questions shown`;
  $$('#faq [data-faq-category]').forEach(btn=>{
    const active=btn.dataset.faqCategory===faqCategory;
    btn.setAttribute('aria-pressed',String(active));
    btn.classList.toggle('border-xray-mint',active);btn.classList.toggle('bg-xray-mint',active);btn.classList.toggle('font-medium',active);btn.classList.toggle('text-xray-accent-ink',active);
    btn.classList.toggle('border-xray-soft/[0.12]',!active);btn.classList.toggle('text-xray-dim',!active);btn.classList.toggle('hover:border-xray-mint/40',!active);btn.classList.toggle('hover:text-xray-bone',!active);
  });
}
function updateInstallProgress() {
  const count=INSTALL_STEPS.filter((step)=>doneSteps.has(step.id)).length;
  const pct=Math.round(count/INSTALL_STEPS.length*100);
  const text=$('#install-progress-text'); if(text) text.textContent=`${count} of ${INSTALL_STEPS.length} steps checked`;
  const fill=$('#install-progress-fill'); if(fill) fill.style.width=`${pct}%`;
  const done=$('#install-complete'); if(done) done.hidden=count!==INSTALL_STEPS.length;
  $$('[data-install-step]').forEach(input=>{
    const checked=input.checked;
    const row=input.closest('li'); if(!row) return;
    row.classList.toggle('border-xray-mint/35',checked);row.classList.toggle('bg-xray-mint/[0.06]',checked);row.classList.toggle('border-xray-soft/[0.08]',!checked);row.classList.toggle('bg-xray-dark/30',!checked);
    const label=$('span span:nth-child(2)',row);
    if(label){label.classList.toggle('text-xray-dim',checked);label.classList.toggle('line-through',checked);label.classList.toggle('decoration-xray-mint/40',checked);label.classList.toggle('text-xray-bone',!checked);}
  });
}
function updateNetworkMode(mode) {
  networkMode=mode;
  const data=NETWORK_MODES.find((item)=>item.id===mode)||NETWORK_MODES[0];
  const detail=$('#network-detail'),hint=$('#network-hint');
  if(detail) detail.textContent=data.detail; if(hint) hint.textContent=data.hint;
  const copyButton=$('#network-modes [data-copy]'); if(copyButton) copyButton.dataset.copy=data.hint;
  $$('[data-network-mode]').forEach(btn=>{
    const active=btn.dataset.networkMode===mode; btn.setAttribute('aria-pressed',String(active));
    btn.classList.toggle('border-xray-mint',active);btn.classList.toggle('bg-xray-mint',active);btn.classList.toggle('font-semibold',active);btn.classList.toggle('text-xray-accent-ink',active);
    btn.classList.toggle('border-xray-soft/[0.12]',!active);btn.classList.toggle('text-xray-dim',!active);btn.classList.toggle('hover:border-xray-mint/40',!active);btn.classList.toggle('hover:text-xray-bone',!active);
  });
}
function openScreenshot(index) {
  activeScreenshot=(index+SCREENSHOTS.length)%SCREENSHOTS.length;
  $('#gallery-root').innerHTML=renderGalleryDialog();
  document.body.style.overflow='hidden';
  $('[data-gallery-close]')?.focus();
}
function closeScreenshot() {
  activeScreenshot=null; $('#gallery-root').innerHTML=''; document.body.style.overflow='';
}
function stepScreenshot(dir) {
  if(activeScreenshot===null) return;
  openScreenshot(activeScreenshot+dir);
}

// Interaction delegation mirrors the original React component states.
document.addEventListener('click',(event)=>{
  const target=event.target;
  const copyBtn=target.closest('[data-copy]');
  if(copyBtn){event.preventDefault();copyText(copyBtn.dataset.copy,copyBtn.dataset.copyMessage||'Copied');return;}
  const copyPost=target.closest('[data-copy-post]');
  if(copyPost){event.preventDefault();const base=`${location.origin}${location.pathname}`;copyText(`${base}#${copyPost.dataset.copyPost}`,'Post link copied');return;}
  const feed=target.closest('[data-feed-filter]');
  if(feed){activeFilter=feed.dataset.feedFilter;renderFeedList();return;}
  const network=target.closest('[data-network-mode]');
  if(network){updateNetworkMode(network.dataset.networkMode);return;}
  const fix=target.closest('[data-toggle-fix]');
  if(fix){const id=fix.dataset.toggleFix;openFixes.has(id)?openFixes.delete(id):openFixes.add(id);renderHelpResults();return;}
  const category=target.closest('[data-faq-category]');
  if(category){faqCategory=category.dataset.faqCategory;renderHelpResults();return;}
  if(target.closest('[data-clear-help-search]')){helpQuery='';const input=$('#help-search');if(input)input.value='';renderHelpResults();const clear=$('[data-clear-help-search]');clear?.remove();return;}
  const shot=target.closest('[data-open-shot]');
  if(shot){openScreenshot(Number(shot.dataset.openShot));return;}
  if(target.closest('[data-gallery-close]')||target.closest('[data-gallery-backdrop]')){closeScreenshot();return;}
  if(target.closest('[data-gallery-prev]')){stepScreenshot(-1);return;}
  if(target.closest('[data-gallery-next]')){stepScreenshot(1);return;}
});
document.addEventListener('change',(event)=>{
  const input=event.target.closest('[data-install-step]');
  if(input){input.checked?doneSteps.add(input.dataset.installStep):doneSteps.delete(input.dataset.installStep);updateInstallProgress();}
});
document.addEventListener('input',(event)=>{
  if(event.target.id==='help-search'){
    const input=event.target;const pos=input.selectionStart;
    helpQuery=input.value;renderHelpResults();
    const clear=$('[data-clear-help-search]');
    if(helpQuery&&!clear){input.insertAdjacentHTML('afterend',`<button type="button" data-clear-help-search aria-label="Clear search" class="absolute right-2 top-1/2 inline-flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-lg text-xray-dim transition-colors hover:text-xray-bone focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-xray-mint">${icon('close','h-4 w-4')}</button>`);}
    if(!helpQuery) $('[data-clear-help-search]')?.remove();
    input.focus();input.setSelectionRange(pos,pos);
  }
});
window.addEventListener('keydown',(event)=>{
  if(activeScreenshot!==null){if(event.key==='Escape')closeScreenshot();if(event.key==='ArrowLeft')stepScreenshot(-1);if(event.key==='ArrowRight')stepScreenshot(1);}
});
window.addEventListener('hashchange',()=>{
  if(activeFilter!=='All'){activeFilter='All';renderFeedList();}
  const id=decodeURIComponent(location.hash.slice(1));if(id)requestAnimationFrame(()=>document.getElementById(id)?.scrollIntoView({block:'start'}));
});

function setupHeroPointer() {
  const visual=$('#hero-visual'), art=$('#hero-artwork'), glow=$('#hero-glow'), image=$('#hero-image');
  if(!visual||!art) return;
  visual.addEventListener('pointermove',(event)=>{
    const rect=visual.getBoundingClientRect();if(!rect.width||!rect.height)return;
    const x=(event.clientX-rect.left)/rect.width*2-1;const y=(event.clientY-rect.top)/rect.height*2-1;
    art.style.transform=`perspective(1050px) rotateX(${(-y*14).toFixed(2)}deg) rotateY(${(x*16).toFixed(2)}deg) scale3d(1.045,1.045,1)`;
    if(glow){glow.style.opacity='.85';glow.style.background=`radial-gradient(240px circle at ${(x*50+50).toFixed(1)}% ${(y*50+50).toFixed(1)}%,rgb(var(--xray-mint)/.2),rgb(var(--xray-green)/.08) 38%,transparent 70%)`;}
    if(image) image.style.filter='brightness(1.12) contrast(1.05)';
  });
  visual.addEventListener('pointerleave',()=>{art.style.transform='perspective(1050px) rotateX(0deg) rotateY(0deg) scale3d(1,1,1)';if(glow)glow.style.opacity='.25';if(image)image.style.filter='none';});
}
function setupSpotlights() {
  $$('[data-spotlight]').forEach(card=>card.addEventListener('pointermove',(event)=>{
    const rect=card.getBoundingClientRect();card.style.setProperty('--mx',`${event.clientX-rect.left}px`);card.style.setProperty('--my',`${event.clientY-rect.top}px`);
  }));
}
function setupScrollEffects() {
  const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const imageReveals = $$('.scroll-image-reveal');
  if (!reduced && 'IntersectionObserver' in window) {
    const revealObserver = new IntersectionObserver((entries) => entries.forEach((entry) => {
      if (entry.isIntersecting) {
        entry.target.classList.add('is-visible');
        revealObserver.unobserve(entry.target);
      }
    }), { threshold: 0.12 });
    imageReveals.forEach((el) => revealObserver.observe(el));
  } else {
    imageReveals.forEach((el) => el.classList.add('is-visible'));
  }

  const reading = $('#trust-reading');
  const phrases = $$('#trust-reading [data-read-phrase]');
  if (phrases.length) {
    if (reduced || !reading) {
      phrases.forEach((phrase) => { phrase.style.opacity = '1'; });
    } else {
      let frame = 0;
      const update = () => {
        frame = 0;
        const rect = reading.getBoundingClientRect();
        const start = window.scrollY + rect.top - window.innerHeight * 0.88;
        const end = window.scrollY + rect.bottom - window.innerHeight * 0.45;
        const progress = Math.max(0, Math.min(1, (window.scrollY - start) / Math.max(1, end - start)));
        const count = phrases.length;
        phrases.forEach((phrase, index) => {
          const phraseStart = index / count;
          const phraseEnd = (index + 1) / count;
          const local = Math.max(0, Math.min(1, (progress - phraseStart) / (phraseEnd - phraseStart)));
          phrase.style.opacity = String(0.24 + 0.76 * local);
        });
      };
      const schedule = () => {
        if (!frame) frame = requestAnimationFrame(update);
      };
      window.addEventListener('scroll', schedule, { passive: true });
      window.addEventListener('resize', schedule, { passive: true });
      update();
    }
  }

  const updateNav = () => {
    if (scrollFrame) return;
    scrollFrame = requestAnimationFrame(() => { scrollFrame = 0; applyActiveNav(); });
  };
  window.addEventListener('scroll', updateNav, { passive: true });
  window.addEventListener('resize', updateNav);
  updateNav();
}

function setupMediaSkeletonRuntime() {
  const states = new WeakMap();
  const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  const cleanup = (img, state) => {
    if (state.resizeObserver) state.resizeObserver.disconnect();
    if (state.timer) clearTimeout(state.timer);
    if (state.overlay?.isConnected) state.overlay.remove();
    if (img.dataset.lkMediaState) delete img.dataset.lkMediaState;
    states.delete(img);
  };

  const manage = (img) => {
    if (!(img instanceof HTMLImageElement)) return;
    const src = (img.getAttribute('src') || '').trim();
    const width = Number(img.getAttribute('width'));
    const height = Number(img.getAttribute('height'));
    if (!src || /^(data:|blob:|javascript:)/i.test(src) || /\.svg(?:[?#]|$)/i.test(src) ||
        (width > 0 && width <= 44 && height > 0 && height <= 44) ||
        img.hasAttribute('data-no-skeleton')) return;

    const old = states.get(img);
    if (old?.src === src) return;
    if (old) cleanup(img, old);

    const host = img.parentElement;
    if (!host) return;
    if (img.complete && img.naturalWidth > 0) return;

    const hostStyle = getComputedStyle(host);
    if (hostStyle.position === 'static') host.setAttribute('data-lk-media-host', '');
    const overlay = document.createElement('div');
    overlay.className = 'lk-media-skeleton';
    overlay.setAttribute('aria-hidden', 'true');
    overlay.dataset.mediaSkeleton = getThemeMode() === 'dark' ? 'shimmer-dark' : 'shimmer-light';
    img.insertAdjacentElement('afterend', overlay);
    img.dataset.lkMediaState = 'loading';

    const state = { src, overlay, resizeObserver: null, timer: null, finished: false };
    states.set(img, state);

    const syncGeometry = () => {
      if (!img.isConnected || !overlay.isConnected) return;
      const imageRect = img.getBoundingClientRect();
      const hostRect = host.getBoundingClientRect();
      const soleChild = host.children.length === 2 && host.children[1] === overlay;
      if (soleChild) {
        overlay.style.top = '0';
        overlay.style.left = '0';
        overlay.style.right = '0';
        overlay.style.bottom = '0';
        overlay.style.width = '';
        overlay.style.height = '';
      } else {
        overlay.style.top = `${imageRect.top - hostRect.top + host.scrollTop - host.clientTop}px`;
        overlay.style.left = `${imageRect.left - hostRect.left + host.scrollLeft - host.clientLeft}px`;
        overlay.style.right = 'auto';
        overlay.style.bottom = 'auto';
        overlay.style.width = `${imageRect.width}px`;
        overlay.style.height = `${imageRect.height}px`;
      }
      overlay.style.borderRadius = getComputedStyle(img).borderRadius || '0px';
    };
    syncGeometry();
    if ('ResizeObserver' in window) {
      state.resizeObserver = new ResizeObserver(syncGeometry);
      state.resizeObserver.observe(img);
      state.resizeObserver.observe(host);
    }

    const finish = () => {
      if (state.finished || states.get(img) !== state) return;
      state.finished = true;
      delete img.dataset.lkMediaState;
      if (!reduced) {
        img.dataset.lkMediaState = 'loaded';
        overlay.classList.add('is-fading');
      } else {
        overlay.remove();
      }
      state.timer = window.setTimeout(() => {
        if (state.resizeObserver) state.resizeObserver.disconnect();
        overlay.remove();
        if (img.dataset.lkMediaState === 'loaded') delete img.dataset.lkMediaState;
        states.delete(img);
      }, reduced ? 0 : 380);
    };
    img.addEventListener('load', finish, { once: true });
    img.addEventListener('error', finish, { once: true });
    if (img.complete && img.naturalWidth > 0) finish();
    else if (img.complete) state.timer = window.setTimeout(finish, 1400);
  };

  const scan = (node) => {
    if (node instanceof HTMLImageElement) { manage(node); return; }
    if (node?.querySelectorAll) node.querySelectorAll('img').forEach(manage);
  };
  scan(document);
  const observer = new MutationObserver((mutations) => {
    for (const mutation of mutations) {
      if (mutation.type === 'attributes' && mutation.target instanceof HTMLImageElement) {
        manage(mutation.target);
      }
      if (mutation.type === 'childList') mutation.addedNodes.forEach(scan);
    }
  });
  observer.observe(document.documentElement, { subtree: true, childList: true, attributes: true, attributeFilter: ['src'] });
}

// The original React theme hook follows the explicit URL override, then the OS preference.
function setupTheme() {
  const forcedTheme = document.documentElement.dataset.theme;
  const media = window.matchMedia('(prefers-color-scheme: light)');
  const update = () => {
    if (forcedTheme !== 'light' && forcedTheme !== 'dark') {
      document.documentElement.dataset.theme = media.matches ? 'light' : 'dark';
    }
    syncThemeImages();
  };
  const themeObserver = new MutationObserver(syncThemeImages);
  themeObserver.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
  media.addEventListener?.('change', update);
  update();
}

setupTheme();
renderApp();
syncThemeImages();
setupMediaSkeletonRuntime();
setupFeedTabIndicator();
setupHeroPointer();
setupSpotlights();
setupScrollEffects();
updateInstallProgress();
updateNetworkMode('wifi');
applyActiveNav();

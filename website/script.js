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
const esc = value => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));
const icon = (name, cls = '') => {
  const paths = {
    download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m7 10 5 5 5-5M12 15V3"/>',
    terminal: '<path d="m4 17 6-6-6-6M12 19h8"/>',
    wifi: '<path d="M5 12.55a11 11 0 0 1 14.08 0M1.42 9a16 16 0 0 1 21.16 0M8.53 16.11a6 6 0 0 1 6.95 0M12 20h.01"/>',
    radar: '<path d="M12 12 20.5 3.5M12 12V2M12 12h10M12 12l7 7"/><circle cx="12" cy="12" r="10"/><circle cx="12" cy="12" r="3"/>',
    shield: '<path d="M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11Z"/><path d="m9 12 2 2 4-4"/>',
    key: '<circle cx="7.5" cy="15.5" r="5.5"/><path d="m21 2-9.6 9.6M15.5 7.5l3 3L22 7"/>',
    wrench: '<path d="M14.7 6.3a5 5 0 0 0-6.4 6.4L2 19l3 3 6.3-6.3a5 5 0 0 0 6.4-6.4L14 13l-3-3z"/>',
    scale: '<path d="m16 16 3-8 3 8a5 5 0 0 1-6 0ZM2 16l3-8 3 8a5 5 0 0 1-6 0ZM12 3v18M5 8h14M8 21h8"/>',
    arrow: '<path d="M5 12h14M12 5l7 7-7 7"/>',
    external: '<path d="M14 3h7v7M10 14 21 3M19 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h6"/>',
    copy: '<rect x="8" y="8" width="13" height="13" rx="2"/><path d="M16 8V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h3"/>',
    pin: '<path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/>',
    check: '<path d="m5 12 4 4L19 6"/>',
    rss: '<path d="M5 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z"/><path d="M4 4a16 16 0 0 1 16 16M4 10a10 10 0 0 1 10 10"/>',
    server: '<rect x="3" y="3" width="18" height="8" rx="2"/><rect x="3" y="13" width="18" height="8" rx="2"/><path d="M7 7h.01M7 17h.01"/>',
    help: '<circle cx="12" cy="12" r="10"/><path d="M9.1 9a3 3 0 0 1 5.8 1c0 2-3 3-3 3M12 17h.01"/>',
    plus: '<path d="M12 5v14M5 12h14"/>'
  };
  return `<svg class="${cls}" viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || paths.arrow}</svg>`;
};
const image = (url, alt, extra = '') => `<img src="${esc(url)}" alt="${esc(alt)}" ${extra.includes('loading=') ? '' : 'loading="lazy"'} decoding="async" ${extra}>`;
const external = (href, label) => `<a href="${esc(href)}" target="_blank" rel="noreferrer">${esc(label)} ${icon('external')}</a>`;

const site = $('#site');
site.innerHTML = `
  <header class="site-header">
    <div class="nav-inner">
      <a href="#top" class="brand">${image(SITE.iconUrl, '', 'loading="eager"')}<span>ToptStudio</span></a>
      <nav class="nav-links" aria-label="Page sections">${NAV_LINKS.map(link => `<a href="${link.href}">${esc(link.label)}</a>`).join('')}</nav>
      <a class="btn primary small" href="#download">Get the APK ${icon('download')}</a>
    </div>
  </header>
  <main id="top">
    <section class="hero">
      <div class="hero-inner">
        <div>
          <div class="product-brand">${image(SITE.iconUrl, 'WebServer-Android app icon', 'loading="eager"')}<div><strong>WebServer-Android</strong><span>by ToptStudio <b aria-hidden="true">/</b> <em>Open source, MIT</em></span></div></div>
          <h1>Your phone is the web server.</h1>
          <p class="hero-copy">WebServer-Android turns an Android phone into an HTTP/HTTPS file server, media streamer and static host. Under 0.5 MB, no account, no ads.</p>
          <div class="hero-actions"><a class="btn primary" href="#download">Get the APK ${icon('download')}</a><a class="btn" href="#install">Read install steps ${icon('terminal')}</a></div>
          <dl class="facts">${PRODUCT_FACTS.map(f => `<div><dt>${esc(f.label)}</dt><dd>${esc(f.value)}</dd></div>`).join('')}</dl>
        </div>
        <div class="hero-visual" id="hero-visual" aria-label="X-ray style Android phone server illustration">
          <span class="ring-glow"></span><span class="ring"></span><span class="ring dashed"></span>
          <span class="hero-tag tl">MIN SDK 21</span><span class="hero-tag tr">HTTP/1.1</span><span class="hero-tag bl">mDNS / 9999</span><span class="hero-tag br">TARGET SDK 36</span>
          ${image('assets/hero-server-phone.avif', 'Blue transparent circuit smartphone', 'id="hero-image" loading="eager"')}
          <span class="sweep"></span>
        </div>
      </div>
    </section>
    <section class="trust"><div class="wrap"><p>No account. <span>No cloud.</span> No tracking. Your files stay on the local network unless you open a tunnel.</p></div></section>
    <section id="download" class="section no-border"><div class="wide">
      <div class="section-head"><h2>Pick your build.</h2><p>Both editions serve files from the phone. Offline stays on the local network; Online adds an optional tunnel for remote access.</p></div>
      <div class="editions">${EDITIONS.map(edition => `<article class="card panel edge spotlight">
        <div class="edition-cover">${image(edition.coverUrl, edition.mediaAlt, `onerror="this.onerror=null;this.src='assets/${edition.id === 'offline' ? 'offline-mode-cover' : 'online-mode-cover'}.webp'"`)}</div>
        <div class="edition-content"><div class="edition-title"><h3>${esc(edition.name)}</h3><span class="version">${esc(edition.version)}</span></div>
          <p class="tagline">${esc(edition.tagline)}</p><p>${esc(edition.description)}</p><p>${esc(edition.fit)}</p>
          <div class="pills"><span class="pill">Android 5.0+</span><span class="pill">Under 0.5 MB</span><span class="pill">MIT License</span></div>
          <div class="edition-actions"><a class="btn primary" href="${esc(edition.downloadUrl)}" target="_blank" rel="noreferrer">${esc(edition.downloadLabel)} ${icon('download')}</a><button class="btn copy-btn" data-copy="${esc(edition.downloadUrl)}" data-message="${esc(edition.name)} APK link copied">${icon('copy')} Copy link</button></div>
        </div></article>`).join('')}</div>
      <p class="note">Each download button opens that edition's APK file on the official GitHub Releases page. No account or payment is needed.</p>
    </div></section>
    <section class="shortcuts-section"><div class="wide"><div class="shortcuts">${HIGHLIGHTS.map(item => `<a class="shortcut" href="#${esc(item.target)}"><span class="shortcut-icon">${icon(item.icon)}</span><span>${esc(item.label)}</span></a>`).join('')}</div></div></section>
    ${renderComparison()}
    ${renderFeed()}
    ${renderHelp()}
    <section class="section"><div class="wrap"><div class="cta panel edge"><div class="cta-content"><h2>Take the server with you.</h2><p>Free, MIT licensed, under 0.5 MB. Pick Offline for local sharing or Online when you need a tunnel.</p><div class="hero-actions"><a class="btn primary" href="${esc(EDITIONS[0].downloadUrl)}" target="_blank" rel="noreferrer">Get the Offline APK ${icon('download')}</a><a class="btn" href="${esc(EDITIONS[1].downloadUrl)}" target="_blank" rel="noreferrer">Get the Online APK ${icon('download')}</a></div><p class="note">Download buttons open the APK files on GitHub Releases.</p></div></div><div style="display:flex;justify-content:flex-end;margin-top:22px"><a class="muted mono" style="font-size:12px" href="#top">Back to top ${icon('external')}</a></div></div></section>
  </main>
  ${renderFooter()}
  <div class="mobile-tabs"><nav aria-label="Quick sections">${MOBILE_TABS.map(tab => `<a href="${tab.href}" data-section="${tab.href.slice(1)}">${icon(tab.icon)}<span>${esc(tab.label)}</span></a>`).join('')}</nav></div>
`;

function renderComparison() {
  return `<section id="compare" class="section"><div class="wide">
    <div class="section-head"><h2>How it compares.</h2><p>A side-by-side of what each official listing states, checked on ${esc(COMPARISON_CHECKED)}.</p></div>
    <div class="table-scroll"><table class="compare-table"><thead><tr><th>Feature</th>${COMPARISON_COLUMNS.map(c => `<th class="${c.id === 'toptstudio' ? 'own' : ''}">${esc(c.name)}<small>${esc(c.developer)}</small></th>`).join('')}</tr></thead>
      <tbody>${COMPARISON_ROWS.map(row => `<tr><th>${esc(row.feature)}</th>${COMPARISON_COLUMNS.map(c => {const v = row.values[c.id]; const tone = v.startsWith('Not') ? 'negative' : (v === 'Yes' || v.startsWith('Yes,') || v.startsWith('Free') ? 'positive' : ''); return `<td class="${c.id === 'toptstudio' ? 'own ' : ''}${tone}">${esc(v)}</td>`;}).join('')}</tr>`).join('')}</tbody></table></div>
    <div style="display:flex;justify-content:space-between;align-items:start;gap:18px;flex-wrap:wrap;margin-top:16px"><p class="note" style="max-width:600px;margin:0">${esc(COMPARISON_NOTE)}</p><div class="source-links">${COMPARISON_COLUMNS.map(c => external(c.sourceUrl, c.sourceLabel)).join('')}</div></div>
  </div></section>`;
}

function renderFeed() {
  return `<section id="feed" class="section"><div class="wide">
    <div class="section-head"><h2>The ToptStudio feed.</h2><p>Install notes, setup posts and release details. Filter by topic, or start with the pinned install guide.</p></div>
    <div class="feed-layout"><div>
      <div class="filter-bar" role="group" aria-label="Filter feed">${FEED_FILTERS.map((f,i) => `<button class="filter-btn ${i === 0 ? 'active' : ''}" data-filter="${esc(f)}" aria-pressed="${i === 0}">${esc(f)}</button>`).join('')}</div>
      <div id="post-list" class="post-list">${FEED_POSTS.map(renderPost).join('')}</div>
    </div>
    <aside class="feed-aside"><div class="aside-card card panel edge">${image(SITE.iconUrl, 'WebServer-Android', 'style="width:40px;height:40px;border-radius:5px;float:left;margin-right:11px"')}<strong class="mono">WebServer-Android</strong><div class="muted" style="font-size:11px;margin-top:4px">by ToptStudio</div><div style="clear:both"></div><p>A pocket HTTP/HTTPS server for local files, media and static sites.</p><dl class="facts" style="grid-template-columns:repeat(2,1fr);margin-top:14px;padding-top:14px">${PRODUCT_FACTS.slice(0,4).map(f=>`<div><dt>${esc(f.label)}</dt><dd>${esc(f.value)}</dd></div>`).join('')}</dl><a class="btn primary" style="width:100%;margin-top:16px" href="#download">Get the APK ${icon('download')}</a></div>
      <div class="aside-card card"><strong class="mono" style="font-size:12px">Project links</strong><ul><li>${external(SITE.repoUrl,'Source on GitHub')}</li><li>${external(SITE.releasesUrl,'All releases')}</li><li>${external(SITE.issuesUrl,'Report an issue')}</li></ul></div></aside>
    </div>
  </div></section>`;
}

function renderPost(post) {
  return `<article class="card panel edge post-card" id="${esc(post.id)}" data-tags="${post.tags.join('|')}">
    <header class="post-head">${image(SITE.iconUrl, 'ToptStudio icon')}<div><div class="account"><strong>ToptStudio</strong> <span class="muted">${esc(SITE.handle)}</span></div><div class="meta">${esc(post.meta)}</div></div><div class="post-badges">${post.pinned ? `<span class="badge pinned">${icon('pin')} Pinned</span>` : ''}<span class="badge">${esc(post.tags[0])}</span></div></header>
    <div class="post-content"><h3>${esc(post.title)}</h3><p>${esc(post.body)}</p><div class="post-body">${renderPostBody(post.kind)}</div></div>
    <footer class="post-foot"><button class="btn small copy-btn" data-post-link="${esc(post.id)}">${icon('copy')} Copy link</button><a class="btn small" href="#download">Get the APK ${icon('arrow')}</a></footer>
  </article>`;
}

function renderPostBody(kind) {
  if (kind === 'install') return `<ol class="step-list">${INSTALL_STEPS.map((s,i)=>`<li class="step-item" data-step="${esc(s.id)}"><input type="checkbox" aria-label="${esc(s.title)}"><span><strong><span class="step-num">${String(i+1).padStart(2,'0')}</span>${esc(s.title)}</strong><small>${esc(s.detail)}</small></span></li>`).join('')}</ol><div class="progress-row"><span id="install-progress-text">0 of ${INSTALL_STEPS.length} steps checked</span><span class="progress-track"><span id="install-progress-fill" class="progress-fill"></span></span></div><p id="install-complete" class="note" hidden>All six steps checked. Open the setup post to start the server.</p><p class="note">${esc(INSTALL_NOTE)}</p>`;
  if (kind === 'server') return `<ol class="bullet-list">${SERVER_STEPS.map((s,i)=>`<li style="display:flex;gap:12px;align-items:start"><span class="badge pinned">${i+1}</span><span><strong style="font-size:13px;font-weight:500">${esc(s.title)}</strong><span class="muted" style="display:block;font-size:12px;line-height:1.65;margin-top:4px">${esc(s.detail)}</span></span></li>`).join('')}</ol><div class="network-box" id="network-modes"><div class="network-top"><h4>Which network are you on?</h4><div class="network-options" role="group" aria-label="Network mode">${NETWORK_MODES.map((m,i)=>`<button data-network="${m.id}" class="${i===0?'active':''}" aria-pressed="${i===0}">${esc(m.label)}</button>`).join('')}</div></div><p id="network-detail">${esc(NETWORK_MODES[0].detail)}</p><div class="network-hint"><code id="network-hint">${esc(NETWORK_MODES[0].hint)}</code><button class="btn small copy-btn" id="copy-network" data-copy="${esc(NETWORK_MODES[0].hint)}" data-message="Address copied">${icon('copy')} Copy address</button></div><p>${esc(NETWORK_NOTE)}</p></div>`;
  if (kind === 'secure') return SECURE_POINTS.map(p=>`<div class="info-row"><strong>${icon('check')} ${esc(p.title)}</strong><p>${esc(p.detail)}</p></div>`).join('');
  if (kind === 'permissions') return `<div class="table-scroll"><table class="permissions-table"><thead><tr><th>Permission</th><th>When</th><th>Why</th></tr></thead><tbody>${PERMISSIONS.map(p=>`<tr><td>${esc(p.permission)}</td><td>${esc(p.status)}</td><td>${esc(p.reason)}</td></tr>`).join('')}</tbody></table></div><p class="note">${esc(PRIVACY_NOTE)}</p>`;
  if (kind === 'screenshots') return `<div class="gallery">${SCREENSHOTS.map((s,i)=>`<button class="gallery-button" data-shot="${i}" aria-label="Open screenshot: ${esc(s.caption)}">${image(screenshotUrl(s.file),s.alt)}<span>${esc(s.caption)}</span></button>`).join('')}</div>`;
  if (kind === 'release') return `<div class="grid-two"><div><h4 class="mono" style="font-size:13px;font-weight:500">Version 1.0.0 highlights</h4><ul class="bullet-list">${RELEASE_HIGHLIGHTS.map(x=>`<li class="muted" style="font-size:12px;line-height:1.65">• ${esc(x)}</li>`).join('')}</ul></div><div class="mini-card"><strong class="mono">On the roadmap</strong><p>Planned, not shipped.</p><ul class="bullet-list" style="margin-top:10px">${ROADMAP.map(x=>`<li class="muted" style="font-size:12px">${icon('arrow')} ${esc(x)}</li>`).join('')}</ul></div></div>`;
  if (kind === 'usecases') return `<div class="grid-two">${USE_CASES.map((x,i)=>`<div class="mini-card"><span class="step-num">${String(i+1).padStart(2,'0')}</span><strong>${esc(x.audience)}</strong><p>${esc(x.text)}</p></div>`).join('')}</div>`;
  if (kind === 'capabilities') return `<div class="grid-two">${CAPABILITY_GROUPS.map(g=>`<div class="mini-card"><strong class="mono">${esc(g.title)}</strong><ul class="bullet-list" style="margin-top:9px">${g.items.map(x=>`<li class="muted" style="font-size:12px;line-height:1.65">• ${esc(x)}</li>`).join('')}</ul></div>`).join('')}</div>`;
  return '';
}

function renderHelp() {
  return `<section id="fix" class="section"><div class="wrap">
    <div class="section-head"><h2>Fixes and answers.</h2><p>Start with the search, or open a card for the checks. The same search covers the troubleshooting notes and the FAQ.</p></div>
    <div class="search-box"><label for="help-search">Search fixes and questions</label><input type="search" id="help-search" placeholder="Try IP, port, upload or HTTPS" autocomplete="off"></div>
    <div id="troubleshooting"><h3 class="mono" style="font-size:20px;margin:0 0 18px">Common fixes</h3><div id="fix-grid" class="fix-grid">${renderFixes(TROUBLESHOOTING)}</div></div>
    <div id="faq" style="margin-top:54px"><div style="display:flex;justify-content:space-between;align-items:end;gap:18px;flex-wrap:wrap"><div><h3 class="mono" style="font-size:20px;margin:0">Questions people ask</h3><p class="muted" style="font-size:13px;margin:8px 0 0">Editions, installation, networking, files and privacy.</p></div><div class="category-list" role="group" aria-label="Filter questions by topic">${['All',...FAQ_CATEGORIES].map((c,i)=>`<button class="category-btn ${i===0?'active':''}" data-category="${esc(c)}" aria-pressed="${i===0}">${esc(c)}</button>`).join('')}</div></div>
      <div class="faq-list" id="faq-list">${renderFaqs(FAQS)}</div><p id="faq-empty" class="note" hidden>No questions match that search. Try a shorter term or clear the search.</p>
    </div>
    <div class="help-cta card panel edge"><div><h3 class="mono" style="font-size:18px;margin:0">Still stuck?</h3><p>Open an issue on GitHub or send an email with the phone model, Android version and the error you saw.</p></div><div class="hero-actions" style="margin:0"><a class="btn" href="${esc(SITE.issuesUrl)}" target="_blank" rel="noreferrer">Open an issue ${icon('external')}</a><a class="btn" href="mailto:${esc(SITE.contactEmail)}">${icon('help')} ${esc(SITE.contactEmail)}</a></div></div>
  </div></section>`;
}
function renderFixes(items) {
  if (!items.length) return '<p class="muted" style="font-size:13px">No fixes match that search. Clear it to see all five cards.</p>';
  return items.map(item=>`<article class="fix-card card panel edge" data-fix="${esc(item.id)}"><button type="button" aria-expanded="false"><span>${esc(item.title)}</span><span>⌄</span></button><ul class="fix-checks" hidden>${item.checks.map(c=>`<li>${esc(c)}</li>`).join('')}</ul></article>`).join('');
}
function renderFaqs(items) {
  return items.map(item=>`<details><summary><span><span class="faq-category">${esc(item.category)}</span><span class="faq-question">${esc(item.question)}</span></span><span class="faq-plus">＋</span></summary><p class="faq-answer">${esc(item.answer)}</p></details>`).join('');
}
function renderFooter() {
  return `<footer class="footer"><div class="wide footer-inner"><div class="footer-copy"><div class="brand">${image(SITE.iconUrl,'','style="width:24px;height:24px"')}<span>ToptStudio</span></div><p>WebServer-Android is free and open source under the MIT License. No ads, no tracking. Traffic stays on the local network unless you enable the tunnel in the Online edition.</p></div><div><div class="footer-links"><a href="${esc(SITE.repoUrl)}" target="_blank" rel="noreferrer">GitHub ↗</a><a href="${esc(SITE.releasesUrl)}" target="_blank" rel="noreferrer">Releases ↗</a><a href="${esc(SITE.issuesUrl)}" target="_blank" rel="noreferrer">Issues ↗</a><a href="mailto:${esc(SITE.contactEmail)}">${esc(SITE.contactEmail)}</a></div><div class="copyright">© 2026 ToptStudio · MIT License</div></div></div></footer>`;
}

// Copy-to-clipboard and the compact toast notification.
let toastTimer;
function toast(message) {
  const el = $('#toast');
  el.textContent = message;
  el.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 1900);
}
async function copyText(text, message = 'Copied') {
  try {
    if (!navigator.clipboard?.writeText) throw new Error('Clipboard not available');
    await navigator.clipboard.writeText(text);
    toast(message);
  } catch {
    toast('Copy is not available here. Select the text instead.');
  }
}

document.addEventListener('click', event => {
  const copyButton = event.target.closest('[data-copy], [data-post-link]');
  if (copyButton) {
    event.preventDefault();
    if (copyButton.dataset.postLink) {
      const base = `${location.origin}${location.pathname}`;
      copyText(`${base}#${copyButton.dataset.postLink}`, 'Post link copied');
    } else {
      copyText(copyButton.dataset.copy, copyButton.dataset.message || 'Copied');
    }
  }
});

// Feed category filtering.
let currentFeedFilter = 'All';
function applyFeedFilter(filter) {
  currentFeedFilter = filter;
  $$('.filter-btn').forEach(button => {
    const active = button.dataset.filter === filter;
    button.classList.toggle('active', active);
    button.setAttribute('aria-pressed', String(active));
  });
  $$('.post-card').forEach(card => {
    const tags = (card.dataset.tags || '').split('|');
    card.hidden = filter !== 'All' && !tags.includes(filter);
  });
}
document.addEventListener('click', event => {
  const button = event.target.closest('[data-filter]');
  if (button) applyFeedFilter(button.dataset.filter);
});

// Interactive six-step install checklist.
function updateInstallProgress() {
  const items = $$('.step-item');
  const done = items.filter(item => $('input', item)?.checked).length;
  const percent = Math.round(done / items.length * 100);
  const text = $('#install-progress-text');
  const fill = $('#install-progress-fill');
  const complete = $('#install-complete');
  if (text) text.textContent = `${done} of ${items.length} steps checked`;
  if (fill) fill.style.width = `${percent}%`;
  if (complete) complete.hidden = done !== items.length;
  items.forEach(item => item.classList.toggle('done', $('input', item).checked));
}
document.addEventListener('change', event => {
  if (event.target.matches('.step-item input')) updateInstallProgress();
});

// Network-mode selector.
document.addEventListener('click', event => {
  const button = event.target.closest('[data-network]');
  if (!button) return;
  const mode = NETWORK_MODES.find(item => item.id === button.dataset.network);
  if (!mode) return;
  $$('[data-network]').forEach(el => {
    const active = el === button;
    el.classList.toggle('active', active);
    el.setAttribute('aria-pressed', String(active));
  });
  $('#network-detail').textContent = mode.detail;
  $('#network-hint').textContent = mode.hint;
  const copyButton = $('#copy-network');
  copyButton.dataset.copy = mode.hint;
});

// Help search combines troubleshooting and FAQ matching.
let faqCategory = 'All';
function updateHelp() {
  const term = ($('#help-search')?.value || '').trim().toLowerCase();
  const fixes = TROUBLESHOOTING.filter(item => !term || `${item.title} ${item.checks.join(' ')}`.toLowerCase().includes(term));
  const faqs = FAQS.filter(item => (faqCategory === 'All' || item.category === faqCategory) && (!term || `${item.question} ${item.answer}`.toLowerCase().includes(term)));
  $('#fix-grid').innerHTML = renderFixes(fixes);
  $('#faq-list').innerHTML = renderFaqs(faqs);
  $('#faq-empty').hidden = faqs.length !== 0;
}
$('#help-search')?.addEventListener('input', updateHelp);
document.addEventListener('click', event => {
  const categoryButton = event.target.closest('[data-category]');
  if (categoryButton) {
    faqCategory = categoryButton.dataset.category;
    $$('[data-category]').forEach(button => {
      const active = button === categoryButton;
      button.classList.toggle('active', active);
      button.setAttribute('aria-pressed', String(active));
    });
    updateHelp();
  }
  const fixButton = event.target.closest('.fix-card > button');
  if (fixButton) {
    const card = fixButton.closest('.fix-card');
    const list = $('.fix-checks', card);
    const open = list.hidden;
    list.hidden = !open;
    card.classList.toggle('open', open);
    fixButton.setAttribute('aria-expanded', String(open));
  }
});

// Screenshot lightbox with keyboard navigation.
let activeShot = null;
const lightbox = $('#lightbox');
function showShot(index) {
  activeShot = (index + SCREENSHOTS.length) % SCREENSHOTS.length;
  const shot = SCREENSHOTS[activeShot];
  lightbox.hidden = false;
  document.body.style.overflow = 'hidden';
  lightbox.innerHTML = `<button class="close" aria-label="Close screenshot viewer">×</button><button class="prev" aria-label="Previous screenshot">‹</button><figure>${image(screenshotUrl(shot.file), shot.alt, 'loading="eager"')}<figcaption>${esc(shot.caption)} · ${String(activeShot+1).padStart(2,'0')} / ${String(SCREENSHOTS.length).padStart(2,'0')}</figcaption></figure><button class="next" aria-label="Next screenshot">›</button>`;
  $('.close', lightbox).focus();
}
function closeShot() { lightbox.hidden = true; document.body.style.overflow = ''; activeShot = null; }
document.addEventListener('click', event => {
  const shotButton = event.target.closest('[data-shot]');
  if (shotButton) showShot(Number(shotButton.dataset.shot));
  if (event.target.closest('.lightbox .close')) closeShot();
  if (event.target.closest('.lightbox .prev') && activeShot !== null) showShot(activeShot - 1);
  if (event.target.closest('.lightbox .next') && activeShot !== null) showShot(activeShot + 1);
  if (event.target === lightbox) closeShot();
});
window.addEventListener('keydown', event => {
  if (activeShot === null) return;
  if (event.key === 'Escape') closeShot();
  if (event.key === 'ArrowRight') showShot(activeShot + 1);
  if (event.key === 'ArrowLeft') showShot(activeShot - 1);
});

// Subtle tilt effect on the hero artwork.
const heroVisual = $('#hero-visual');
const heroImage = $('#hero-image');
if (heroVisual && heroImage && matchMedia('(pointer:fine)').matches) {
  heroVisual.addEventListener('pointermove', event => {
    const rect = heroVisual.getBoundingClientRect();
    const x = ((event.clientX - rect.left) / rect.width) * 2 - 1;
    const y = ((event.clientY - rect.top) / rect.height) * 2 - 1;
    heroImage.style.transform = `rotateX(${-y * 9}deg) rotateY(${x * 11}deg) scale(1.035)`;
    heroImage.style.filter = 'brightness(1.1) contrast(1.04)';
  });
  heroVisual.addEventListener('pointerleave', () => {
    heroImage.style.transform = '';
    heroImage.style.filter = '';
  });
}

// Highlight current section in desktop and mobile navigation.
const sectionIds = [...new Set([...NAV_LINKS, ...MOBILE_TABS].map(item => item.href.slice(1)))];
const sections = sectionIds.map(id => document.getElementById(id)).filter(Boolean);
let scrollFrame = 0;
function updateActiveNav() {
  scrollFrame = 0;
  const probe = innerHeight * .38;
  let current = '';
  sections.forEach(section => { if (section.getBoundingClientRect().top <= probe) current = section.id; });
  $$('.nav-links a, .mobile-tabs a').forEach(link => {
    const active = link.getAttribute('href') === `#${current}`;
    if (active) link.setAttribute('aria-current', 'location'); else link.removeAttribute('aria-current');
  });
}
window.addEventListener('scroll', () => {
  if (!scrollFrame) scrollFrame = requestAnimationFrame(updateActiveNav);
}, {passive:true});
window.addEventListener('resize', updateActiveNav);
window.addEventListener('hashchange', () => {
  applyFeedFilter('All');
  const id = decodeURIComponent(location.hash.slice(1));
  setTimeout(() => document.getElementById(id)?.scrollIntoView({block:'start'}), 40);
});
updateActiveNav();

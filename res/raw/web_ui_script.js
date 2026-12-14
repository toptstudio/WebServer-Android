(function() {
    'use strict';

    /* ---------- tiny helpers ---------- */
    function $(sel, el){ return (el||document).querySelector(sel); }
    function $$(sel, el){ return Array.prototype.slice.call((el||document).querySelectorAll(sel)); }
    function escapeHtml(text){ var d=document.createElement('div'); d.appendChild(document.createTextNode(text)); return d.innerHTML; }
    function fmtBytes(n){
      if(!n || n===0) return '0 B';
      var u=['B','KB','MB','GB','TB'], i=Math.floor(Math.log(n)/Math.log(1024));
      if(i<0) i=0; if(i>u.length-1) i=u.length-1;
      return (n/Math.pow(1024,i)).toFixed(i===0?0:1)+' '+u[i];
    }
    function fmtDate(ts){
      if(!ts) return '\u2014';
      try{ return new Date(ts).toLocaleDateString(undefined,{month:'short',day:'numeric',year:'numeric'}); }
      catch(e){ return '\u2014'; }
    }
    function extOf(name){ return name.indexOf('.')!==-1 ? name.split('.').pop().toLowerCase() : ''; }
    function uid(){ return Math.random().toString(36).slice(2,10); }

    // localStorage can be unavailable in private/restricted browser contexts.
    // Keep the file manager usable even when the browser blocks persistence.
    function storageGet(key, fallback){
      try {
        var value = window.localStorage.getItem(key);
        return value === null ? fallback : value;
      } catch(e) { return fallback; }
    }
    function storageSet(key, value){
      try { window.localStorage.setItem(key, value); return true; }
      catch(e) { return false; }
    }
    function storageRemove(key){
      try { window.localStorage.removeItem(key); return true; }
      catch(e) { return false; }
    }

    var TYPE = {
      image:['jpg','jpeg','png','gif','webp','bmp','tiff','tif','svg','ico','heic','heif','avif'],
      video:['mp4','mkv','avi','mov','webm','m4v','3gp','3gpp','wmv','flv','mpg','mpeg'],
      audio:['mp3','flac','ogg','oga','wav','aac','opus','m4a','wma','aiff','mid','midi'],
      pdf:['pdf'],
      text:['txt','md','markdown','log','json','csv','tsv','xml','html','htm','css','js','mjs','ts','jsx','tsx','java','kt','py','c','h','cpp','cc','hpp','sh','bash','bat','ps1','ini','conf','cfg','yaml','yml','properties','gradle','srt','vtt','sql','rs','go','php','rb','swift','toml','env','mf','sf'],
      doc:['doc','docx','xls','xlsx','ppt','pptx','odt','ods','odp','rtf'],
      apk:['apk','aab','apks','apkm','xapk'],
      deb:['deb'],
      zip:['zip','jar','rar','7z','tar','gz','bz2','xz']
    };
    function kindOf(name, isDir){
      if(isDir) return 'folder';
      var ext = extOf(name);
      for(var k in TYPE){ if(TYPE[k].indexOf(ext)!==-1) return k; }
      return 'file';
    }
    var ICONS = {
      folder: '<path d="M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"/>',
      parent: '<path d="m12 19-7-7 7-7"/><path d="M19 12H5"/>',
      image: '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.1-3.1a2 2 0 0 0-2.8 0L6 21"/>',
      video: '<path d="m22 8-6 4 6 4V8Z"/><rect x="2" y="6" width="14" height="12" rx="2"/>',
      audio: '<path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/>',
      pdf: '<path d="M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z"/><path d="M14 2v5a1 1 0 0 0 1 1h5"/><path d="M9 15h1"/><path d="M9 11h6"/>',
      text: '<path d="M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z"/><path d="M14 2v5a1 1 0 0 0 1 1h5"/><path d="M9 15h6"/><path d="M12 18v-6"/>',
      doc: '<path d="M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z"/><path d="M14 2v5a1 1 0 0 0 1 1h5"/><path d="M8 13h8"/><path d="M8 17h5"/>',
      apk: '<rect x="5" y="2" width="14" height="20" rx="2"/><path d="M12 18h.01"/>',
      deb: '<path d="M4 7h16v13H4z"/><path d="M7 7V4h10v3M8 12h8M8 16h5"/>',
      zip: '<path d="M4 22V4a2 2 0 0 1 2-2h9l5 5v15a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2Z"/><path d="M10 2v2M10 6v2M10 10v2M10 14v2"/>',
      file: '<path d="M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z"/><path d="M14 2v5a1 1 0 0 0 1 1h5"/>'
    };
    function iconSvg(kind, cls, size){
      var sizeAttr = size ? (' width="'+size+'" height="'+size+'"') : '';
      return '<svg'+sizeAttr+' class="'+(cls||'icon')+'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">'+(ICONS[kind]||ICONS.file)+'</svg>';
    }

    /* =========================================================
       STATE (hydrated from server-rendered values, no extra
       network round-trip needed for the very first paint)
       ========================================================= */
    var navigationRequestId = 0;
    var activeNavigationXhr = null;
    var activeLoadMoreXhr = null;
    var loadMorePending = false;

    var state = {
      cwd: currentFolder,
      items: (typeof initialItems!=='undefined' && initialItems) ? initialItems : [],
      view: storageGet('ws_view', 'grid') === 'list' ? 'list' : 'grid',
      sort: 'name',
      sortDesc: false,
      query: '',
      selected: null,
      secure: (typeof initialAuthenticated!=='undefined') ? initialAuthenticated : false,
      authRequired: (typeof initialAuthRequired!=='undefined') ? initialAuthRequired : false,
      authExpiresInSeconds: (typeof initialAuthExpiresInSeconds!=='undefined') ? initialAuthExpiresInSeconds : 0,
      parentExists: (typeof initialParentExists!=='undefined') ? initialParentExists : false,
      truncated: (typeof initialTruncated!=='undefined') ? initialTruncated : false,
      total: (typeof initialTotal!=='undefined') ? initialTotal : 0,
      offset: (typeof initialOffset!=='undefined') ? initialOffset : 0,
      limit: (typeof initialLimit!=='undefined') ? initialLimit : 500,
      startedAt: Date.now()
    };

    /* real upload engine state (kept from the original resumable/chunked/dedup implementation) */
    var pendingFiles = [];
    var currentFileIndex = 0;
    var currentUploadFile = null;
    var uploadToken = null;
    var neededChunks = null;
    var chunksMode = false;
    var CONCURRENCY = 4;
    var totalChunksCount = 0;
    var completedCount = 0;
    var overwriteFlag = false;
    var processingItems = {};
    var activeXHRs = [];
    var uploadTargetFolder = null; /* folder locked at the moment upload starts */
    var currentRenameName = null, currentNewName = null;

    /* rich thumbnail cache: absolute item URL -> dataURL/objectURL string, or null */
    var richThumbCache = new Map();
    var richObserver = null;

    /* =========================================================
       STARRED (new, real feature: kept client-side in
       localStorage since the server has no favorites concept -
       stores enough of each item's own data to render the
       Starred view without a network round-trip)
       ========================================================= */
    function starKey(){ return 'ws_starred'; }
    function getStarred(){
      try{ return JSON.parse(storageGet(starKey(), '{}') || '{}'); }catch(e){ return {}; }
    }
    function setStarred(map){ storageSet(starKey(), JSON.stringify(map)); }
    function isStarred(path){ return !!getStarred()[path]; }
    function toggleStarred(path, item){
      var map = getStarred();
      if(map[path]) delete map[path];
      else map[path] = { name:item.name, isDirectory:!!item.isDirectory, size:item.size||0, lastModified:item.lastModified||0, path: path };
      setStarred(map);
      return !!map[path];
    }

    /* =========================================================
       CONNECTION / SESSION
       ========================================================= */
    function tickSession(){
      var s = Math.floor((Date.now()-state.startedAt)/1000);
      var m = String(Math.floor(s/60)).padStart(2,'0');
      var ss = String(s%60).padStart(2,'0');
    }
    setInterval(tickSession, 1000);
    tickSession();

    function setBusy(isBusy){
      var dot = $('#connDot'); if(dot) dot.classList.toggle('busy', !!isBusy);
    }

    /* =========================================================
       BREADCRUMBS
       ========================================================= */
    function normalizePath(path){
      var rel = path || '/';
      var q = rel.indexOf('?');
      if(q !== -1) rel = rel.slice(0, q);
      rel = rel.replace(/\/+/g, '/');
      if(rel.charAt(0) !== '/') rel = '/' + rel;
      if(rel.length > 1 && rel.endsWith('/')) rel = rel.slice(0, -1);
      return rel;
    }
    function relFromServer(path){
      var rel = normalizePath(path);
      if(rel.charAt(0)==='/') rel = rel.slice(1);
      if(rel.endsWith('/')) rel = rel.slice(0,-1);
      return rel;
    }
    function renderCrumbs(){
      var crumbs = $('#breadcrumbNav');
      if(!crumbs) return;
      crumbs.innerHTML = '';
      var rel = relFromServer(state.cwd);
      var parts = rel.length ? rel.split('/').filter(Boolean) : [];
      var rootBtn = document.createElement('button');
      rootBtn.className = 'breadcrumb-item' + (parts.length===0 ? ' active' : '');
      rootBtn.textContent = 'Web Server';
      rootBtn.onclick = function(){ navigate('/'); };
      crumbs.appendChild(rootBtn);
      var acc = '';
      parts.forEach(function(p, i){
        acc += '/' + p;
        var sep = document.createElement('span');
        sep.innerHTML = '<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="breadcrumb-sep"><path d="m9 18 6-6-6-6"/></svg>';
        crumbs.appendChild(sep);
        var b = document.createElement('button');
        b.className = 'breadcrumb-item' + (i===parts.length-1 ? ' active' : '');
        b.textContent = p;
        var target = acc;
        b.onclick = function(){ navigate(target); };
        crumbs.appendChild(b);
      });
      var title = parts.length ? parts[parts.length-1] : 'Web Server';
      document.title = title;
      document.querySelectorAll('.nav-item').forEach(function(n){ n.classList.remove('active'); });
      var mine = $('#sidebarMyDrive'); if(mine) mine.classList.add('active');
    }

    /* =========================================================
       DIRECTORY LOADING (unchanged wire format: GET ?json=1)
       ========================================================= */
    function navigate(path, pushHistory, onSuccess){
      if(!path) return;
      closePreview();
      var requestId = ++navigationRequestId;
      if(activeNavigationXhr){
        try { activeNavigationXhr.abort(); } catch(ignoreAbort) {}
        activeNavigationXhr = null;
      }
      if(activeLoadMoreXhr){
        try { activeLoadMoreXhr.abort(); } catch(ignoreMoreAbort) {}
        activeLoadMoreXhr = null;
      }
      loadMorePending = false;

      var url = path;
      if(url.indexOf('/')!==0) url = '/' + url;
      setBusy(true);
      var xhr = new XMLHttpRequest();
      xhr.withCredentials = true;
      activeNavigationXhr = xhr;
      xhr.open('GET', url + '?json=1&_=' + Date.now(), true);
      xhr.timeout = 30000;
      xhr.setRequestHeader('Accept', 'application/json');
      xhr.onload = function(){
        if(requestId !== navigationRequestId) return;
        if(activeNavigationXhr === xhr) activeNavigationXhr = null;
        setBusy(false);
        if(xhr.status === 200){
          try{
            var data = JSON.parse(xhr.responseText);
            if(data.status === 'ok'){
              state.cwd = url.endsWith('/') ? url : url + '/';
              if(pushHistory !== false){
                try { history.pushState({ folder: state.cwd }, '', state.cwd); } catch(historyError) {}
              }
              currentFolder = state.cwd;
              state.items = data.items || [];
              state.secure = !!data.authenticated;
              state.authRequired = !!data.authRequired;
              state.authExpiresInSeconds = Number(data.authExpiresInSeconds || 0);
              state.parentExists = !!data.parentExists;
              state.truncated = !!data.truncated;
              state.total = data.total || state.items.length;
              state.offset = data.offset || 0;
              state.limit = data.limit || 500;
              state.selected = null;
              if(typeof data.freeSpace === 'number' && typeof data.totalSpace === 'number') updateStorageUI(data.freeSpace, data.totalSpace);
              renderCrumbs();
              updateModeUI();
              renderFiles();
              closePanel();
              if(typeof onSuccess === 'function') onSuccess(data);
            } else {
              toast('Could not load that folder', 'error');
            }
          }catch(e){ toast('Invalid response from server', 'error'); }
        } else if(xhr.status === 401){
          toast('Sign-in required to browse this folder', 'error');
        } else {
          toast('HTTP ' + xhr.status, 'error');
        }
      };
      xhr.onerror = function(){
        if(requestId !== navigationRequestId) return;
        if(activeNavigationXhr === xhr) activeNavigationXhr = null;
        setBusy(false);
        toast('Network error', 'error');
      };
      xhr.ontimeout = function(){
        if(requestId !== navigationRequestId) return;
        if(activeNavigationXhr === xhr) activeNavigationXhr = null;
        setBusy(false);
        toast('The server took too long to respond', 'error');
      };
      xhr.send();
    }
    window.addEventListener('popstate', function(e){
      if(e.state && e.state.folder) navigate(e.state.folder, false);
    });

    function loadMore(){
      if(loadMorePending || !state.truncated) return;
      var requestedFolder = state.cwd;
      var requestId = navigationRequestId;
      var requestedOffset = state.offset + state.items.length;
      var xhr = new XMLHttpRequest();
      xhr.withCredentials = true;
      activeLoadMoreXhr = xhr;
      loadMorePending = true;
      xhr.open('GET', requestedFolder + '?json=1&offset=' + requestedOffset + '&limit=500', true);
      xhr.timeout = 30000;
      xhr.setRequestHeader('Accept', 'application/json');
      xhr.onload = function(){
        if(activeLoadMoreXhr !== xhr || requestId !== navigationRequestId || state.cwd !== requestedFolder) return;
        activeLoadMoreXhr = null;
        loadMorePending = false;
        if(xhr.status === 200){
          try{
            var data = JSON.parse(xhr.responseText);
            if(data.status === 'ok'){
              var nextItems = data.items || [];
              state.items = state.items.concat(nextItems);
              state.truncated = !!data.truncated && nextItems.length > 0;
              state.total = typeof data.total === 'number' ? data.total : state.total;
              renderFiles();
              if(!nextItems.length && data.truncated) toast('No additional items were returned', 'error');
            } else {
              renderFiles();
              toast('Could not load more items', 'error');
            }
          }catch(e){ renderFiles(); toast('Error loading more items', 'error'); }
        } else if(xhr.status === 401){
          renderFiles();
          toast('Sign-in required to load more items', 'error');
        } else {
          renderFiles();
          toast('HTTP ' + xhr.status + ' while loading more items', 'error');
        }
      };
      xhr.onerror = function(){
        if(activeLoadMoreXhr !== xhr || requestId !== navigationRequestId) return;
        activeLoadMoreXhr = null;
        loadMorePending = false;
        renderFiles();
        toast('Network error while loading more items', 'error');
      };
      xhr.ontimeout = function(){
        if(activeLoadMoreXhr !== xhr || requestId !== navigationRequestId) return;
        activeLoadMoreXhr = null;
        loadMorePending = false;
        renderFiles();
        toast('Loading more items timed out', 'error');
      };
      xhr.send();
      renderFiles();
    }

    /* =========================================================
       SORT / FILTER
       ========================================================= */
    function getSortedFiltered(){
      var items = state.items.slice();
      if(state.query.trim()){
        var q = state.query.toLowerCase();
        items = items.filter(function(i){ return i.name.toLowerCase().indexOf(q)!==-1; });
      }
      var dirs = items.filter(function(i){ return i.isDirectory; });
      var files = items.filter(function(i){ return !i.isDirectory; });
      var cmp = {
        'name': function(a,b){ return a.name.localeCompare(b.name); },
        'modified': function(a,b){ return (a.lastModified||0)-(b.lastModified||0); },
        'size': function(a,b){ return (a.size||0)-(b.size||0); }
      }[state.sort] || function(a,b){ return a.name.localeCompare(b.name); };
      var dir = state.sortDesc ? -1 : 1;
      var signedCmp = function(a,b){ return cmp(a,b) * dir; };
      dirs.sort(signedCmp);
      files.sort(signedCmp);
      return dirs.concat(files);
    }

    function itemUrl(name){
      var base = state.cwd.endsWith('/') ? state.cwd : state.cwd + '/';
      return base + encodeURIComponent(name);
    }
    function itemPath(name){ return normalizePath(itemUrl(name)); }

    function parentPath(){
      var noTrail = state.cwd.endsWith('/') ? state.cwd.slice(0,-1) : state.cwd;
      var lastSlash = noTrail.lastIndexOf('/');
      return lastSlash > 0 ? noTrail.substring(0, lastSlash) : '/';
    }

    /* RENDER */
    function infoButtonSvg(){
      return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="h-4 w-4"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/></svg>';
    }
    function starButtonSvg(filled){
      return '<svg viewBox="0 0 24 24" fill="'+(filled?'currentColor':'none')+'" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="h-4 w-4"><path d="M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z"/></svg>';
    }
    function downloadButtonSvg(){
      return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="h-4 w-4"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>';
    }
    function renderFiles(){
      var area = $('#contentArea');
      if(!area) return;
      area.innerHTML = '';
      area.className = 'flex-1 scroll-y-only';

      if(state.viewingStarred) { renderStarredView(area); return; }

      var items = getSortedFiltered();

      if(items.length === 0 && state.parentExists === false && !state.query){
        area.innerHTML = emptyStateHtml('This folder is empty', 'Drop files here or create a new folder to get started.');
        return;
      }
      if(items.length === 0){
        area.innerHTML = state.query
          ? emptyStateHtml('No matches', 'Nothing in this folder matches \u201c'+escapeHtml(state.query)+'\u201d.')
          : emptyStateHtml('This folder is empty', 'Drop files here or create a new folder to get started.');
        return;
      }

      var isGrid = state.view === 'grid';
      var wrap = document.createElement('div');
      wrap.className = isGrid ? 'grid-view' : 'list-view';

      if(!isGrid){
        // List rows now show only the item name and the info button.
      }

      if(relFromServer(state.cwd).length){
        var up = document.createElement('div');
        up.className = 'item-card';
        up.tabIndex = 0;
        up.setAttribute('role', 'button');
        up.setAttribute('aria-label', 'Go to parent folder');
        up.innerHTML = '<div class="item-info"><div class="icon">'+iconSvg('parent')+'</div><div class="name">.. Parent folder</div></div>';
        up.addEventListener('click', function(){ navigate(parentPath()); });
        up.addEventListener('keydown', function(e){ if(e.key==='Enter' || e.key===' '){ e.preventDefault(); navigate(parentPath()); } });
        wrap.appendChild(up);
      }

      items.forEach(function(item){
        var kind = kindOf(item.name, item.isDirectory);
        var el = document.createElement('div');
        el.className = 'item-card ' + (item.isDirectory ? 'folder' : 'file');
        el.tabIndex = 0;
        el.setAttribute('role', 'button');

        if(isGrid){
          el.innerHTML =
            '<div class="item-info">' +
              '<div class="preview-area" data-thumb-slot>'+iconSvg(kind, '', 48)+'</div>' +
              '<div class="info-bar">' +
                '<span class="icon">'+iconSvg(kind, '', 20)+'</span>' +
                '<span class="name">'+escapeHtml(item.name)+'</span>' +
                '<button class="info-btn" data-info title="Details">'+infoButtonSvg()+'</button>' +
              '</div>' +
            '</div>';
        } else {
          el.innerHTML =
            '<div class="item-info"><div class="icon" data-thumb-slot>'+iconSvg(kind, '', 24)+'</div><div class="name">'+escapeHtml(item.name)+'</div></div>' +
            '<div class="item-actions"><button class="info-btn" data-info title="Details">'+infoButtonSvg()+'</button></div>';
        }
        var slot = el.querySelector('[data-thumb-slot]');
        if(!item.isDirectory && slot) enhanceThumb(slot, item, kind, isGrid);
        bindItemEvents(el, item);
        wrap.appendChild(el);
      });

      area.appendChild(wrap);

      if(state.truncated){
        var moreWrap = document.createElement('div');
        moreWrap.style.textAlign = 'center';
        moreWrap.style.padding = '12px';
        var moreBtn = document.createElement('button');
        moreBtn.className = 'new-btn';
        moreBtn.style.margin = '0 auto';
        moreBtn.disabled = loadMorePending;
        moreBtn.setAttribute('aria-live', 'polite');
        moreBtn.innerHTML = '<span>' + (loadMorePending ? 'Loading…' : 'Load more') + '</span>';
        moreBtn.onclick = loadMore;
        moreWrap.appendChild(moreBtn);
        area.appendChild(moreWrap);
      }
    }
    function emptyStateHtml(title, sub){
      return '<div class="flex items-center justify-center h-full"><div class="empty-state">' +
        '<div class="empty-icon"><svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2"/></svg></div>' +
        '<p class="title">'+escapeHtml(title)+'</p><p class="sub">'+escapeHtml(sub)+'</p>' +
      '</div></div>';
    }

    /* =========================================================
       RICH THUMBNAILS (Drive-style) - ported verbatim from the
       original implementation: images shown directly; video gets
       a real frame grabbed client-side; apk/aab/apks/apkm/xapk get
       a best-effort real launcher-icon pulled via HTTP Range
       requests (central directory + one icon entry) using only
       native browser APIs. Never blocks the listing.
       ========================================================= */
    function enhanceThumb(slot, item, kind, isGrid){
      if(kind === 'image'){
        var img = document.createElement('img');
        img.loading = 'lazy';
        img.alt = '';
        img.onerror = function(){ slot.innerHTML = iconSvg('image'); };
        img.src = itemUrl(item.name);
        slot.innerHTML = '';
        slot.appendChild(img);
        return;
      }
      if(kind === 'video' || kind === 'apk'){
        observeRichThumb(slot, item, kind, isGrid);
      }
    }

    function getRichObserver(){
      if(richObserver) return richObserver;
      if(typeof IntersectionObserver === 'undefined') return null;
      richObserver = new IntersectionObserver(function(entries){
        entries.forEach(function(entry){
          if(!entry.isIntersecting) return;
          richObserver.unobserve(entry.target);
          var resolve = entry.target._resolveRichThumb;
          if(resolve) resolve();
        });
      }, {rootMargin:'200px'});
      return richObserver;
    }

    function observeRichThumb(slot, item, kind, isGrid){
      var url = itemUrl(item.name);
      slot._resolveRichThumb = function(){
        if(richThumbCache.has(url)){
          applyResolvedThumb(slot, richThumbCache.get(url), kind, isGrid);
          return;
        }
        var extractor = kind === 'video' ? extractVideoThumb : extractApkIcon;
        extractor(item, url, function(src){
          richThumbCache.set(url, src);
          applyResolvedThumb(slot, src, kind, isGrid);
        });
      };
      var obs = getRichObserver();
      if(obs) obs.observe(slot);
      else slot._resolveRichThumb();
    }

    function applyResolvedThumb(slot, src, kind, isGrid){
      if(!src || !slot.isConnected) return;
      var img = document.createElement('img');
      img.alt = '';
      img.onerror = function(){ slot.innerHTML = iconSvg(kind, kind==='folder'?'folder':''); };
      img.src = src;
      slot.innerHTML = '';
      slot.appendChild(img);
    }

    function extractVideoThumb(item, url, cb){
      var done = false;
      function finish(v){ if(done) return; done = true; clearTimeout(timer); cleanup(); cb(v); }
      var vid = document.createElement('video');
      vid.preload = 'metadata';
      vid.muted = true;
      vid.playsInline = true;
      vid.style.cssText = 'position:fixed;width:1px;height:1px;opacity:0;pointer-events:none;top:-9999px;left:-9999px;';
      function cleanup(){
        try{ vid.removeAttribute('src'); vid.load(); }catch(e){}
        try{ if(vid.parentNode) vid.parentNode.removeChild(vid); }catch(e){}
      }
      var timer = setTimeout(function(){ finish(null); }, 8000);
      vid.addEventListener('loadedmetadata', function(){
        var t = (vid.duration && isFinite(vid.duration)) ? Math.min(1, vid.duration/3) : 0.3;
        try{ vid.currentTime = t; }catch(e){ grabFrame(); }
      });
      vid.addEventListener('seeked', grabFrame);
      vid.addEventListener('error', function(){ finish(null); });
      function grabFrame(){
        if(done) return;
        try{
          var w = vid.videoWidth, h = vid.videoHeight;
          if(!w || !h){ finish(null); return; }
          var scale = Math.min(1, 220/w);
          var canvas = document.createElement('canvas');
          canvas.width = Math.max(1, Math.round(w*scale));
          canvas.height = Math.max(1, Math.round(h*scale));
          canvas.getContext('2d').drawImage(vid, 0, 0, canvas.width, canvas.height);
          finish(canvas.toDataURL('image/jpeg', 0.72));
        }catch(e){ finish(null); }
      }
      document.body.appendChild(vid);
      vid.src = url;
    }

    function fetchRangeBuffer(url, start, end){
      return fetch(url, {credentials:'same-origin', headers:{Range:'bytes='+start+'-'+end}}).then(function(r){
        if(!r.ok) throw new Error('range fetch failed: ' + r.status);
        return r.arrayBuffer();
      });
    }

    function findZipEOCD(buf){
      var view = new DataView(buf);
      for(var i = buf.byteLength - 22; i >= 0; i--){
        if(view.getUint32(i, true) === 0x06054b50){
          return { cdOffset: view.getUint32(i+16, true), cdSize: view.getUint32(i+12, true) };
        }
      }
      return null;
    }

    function parseZipCentralDirectory(buf){
      var view = new DataView(buf);
      var entries = [];
      var pos = 0;
      while(pos + 46 <= buf.byteLength){
        if(view.getUint32(pos, true) !== 0x02014b50) break;
        var method = view.getUint16(pos+10, true);
        var compSize = view.getUint32(pos+20, true);
        var uncompSize = view.getUint32(pos+24, true);
        var nameLen = view.getUint16(pos+28, true);
        var extraLen = view.getUint16(pos+30, true);
        var commentLen = view.getUint16(pos+32, true);
        var localHeaderOffset = view.getUint32(pos+42, true);
        var nameBytes = new Uint8Array(buf, pos+46, nameLen);
        var name = (typeof TextDecoder !== 'undefined') ? new TextDecoder('utf-8').decode(nameBytes) : String.fromCharCode.apply(null, nameBytes);
        entries.push({name:name, method:method, compSize:compSize, uncompSize:uncompSize, localHeaderOffset:localHeaderOffset});
        pos += 46 + nameLen + extraLen + commentLen;
      }
      return entries;
    }

    function pickApkIconEntry(entries){
      var densityOrder = ['xxxhdpi','xxhdpi','xhdpi','hdpi','mdpi','ldpi'];
      var preferredNames = ['ic_launcher.png','ic_launcher.webp','ic_launcher_round.png','ic_launcher_round.webp'];
      for(var d=0; d<densityOrder.length; d++){
        for(var n=0; n<preferredNames.length; n++){
          for(var i=0;i<entries.length;i++){
            var e = entries[i];
            if(e.name.indexOf('res/mipmap-'+densityOrder[d]) === 0 && e.name.toLowerCase().indexOf(preferredNames[n]) !== -1) return e;
          }
        }
      }
      for(var j=0;j<entries.length;j++){
        if(/res\/mipmap[^\/]*\/.*ic_launcher.*\.(png|webp)$/i.test(entries[j].name)) return entries[j];
      }
      for(var k=0;k<entries.length;k++){
        if(/res\/drawable[^\/]*\/.*ic_launcher.*\.(png|webp)$/i.test(entries[k].name)) return entries[k];
      }
      for(var m=0;m<entries.length;m++){
        if(/res\/(mipmap|drawable)[^\/]*\/.*ic_launcher_foreground.*\.(png|webp)$/i.test(entries[m].name)) return entries[m];
      }
      return null;
    }

    function fetchZipEntryBytes(url, entry){
      return fetchRangeBuffer(url, entry.localHeaderOffset, entry.localHeaderOffset + 30 + 512).then(function(buf){
        var view = new DataView(buf);
        if(view.getUint32(0, true) !== 0x04034b50) throw new Error('bad local header');
        var nameLen = view.getUint16(26, true);
        var extraLen = view.getUint16(28, true);
        var dataStart = entry.localHeaderOffset + 30 + nameLen + extraLen;
        var dataEnd = dataStart + entry.compSize - 1;
        return fetchRangeBuffer(url, dataStart, dataEnd);
      }).then(function(compBuf){
        if(entry.method === 0) return compBuf;
        if(entry.method === 8){
          if(typeof DecompressionStream === 'undefined') throw new Error('inflate unsupported');
          var stream = new Blob([compBuf]).stream().pipeThrough(new DecompressionStream('deflate-raw'));
          return new Response(stream).arrayBuffer();
        }
        throw new Error('unsupported compression method ' + entry.method);
      });
    }

    function extractApkIcon(item, url, cb){
      var settled = false;
      function finish(v){ if(settled) return; settled = true; clearTimeout(timer); cb(v); }
      var timer = setTimeout(function(){ finish(null); }, 9000);
      var pick = null;

      var size = item.size || 0;
      if(!size || typeof DecompressionStream === 'undefined'){ finish(null); return; }

      var tail = Math.min(size, 65558);
      var startTail = size - tail;
      fetchRangeBuffer(url, startTail, size - 1).then(function(tailBuf){
        var eocd = findZipEOCD(tailBuf);
        if(!eocd) throw new Error('not a zip / no EOCD');
        var cdStartAbs = eocd.cdOffset, cdEndAbs = eocd.cdOffset + eocd.cdSize - 1;
        if(cdStartAbs >= startTail){
          return tailBuf.slice(cdStartAbs - startTail, cdEndAbs - startTail + 1);
        }
        return fetchRangeBuffer(url, cdStartAbs, cdEndAbs);
      }).then(function(cdBuf){
        var entries = parseZipCentralDirectory(cdBuf);
        pick = pickApkIconEntry(entries);
        if(!pick) throw new Error('no icon entry found');
        return fetchZipEntryBytes(url, pick);
      }).then(function(pngBuf){
        var mime = /\.webp$/i.test(pick.name) ? 'image/webp' : 'image/png';
        var blob = new Blob([pngBuf], {type: mime});
        finish(URL.createObjectURL(blob));
      }).catch(function(){ finish(null); });
    }

    /* =========================================================
       ITEM EVENTS / SELECTION
       ========================================================= */
    function bindItemEvents(el, item){
      el.setAttribute('aria-label', (item.isDirectory ? 'Open folder: ' : 'Open file: ') + item.name);
      el.addEventListener('click', function(e){
        if(e.target.closest('[data-info]')){ e.stopPropagation(); openPanel(item); return; }
        if(item.isDirectory){ navigate(itemUrl(item.name)); return; }
        selectItem(el, item);
        openItem(item);
      });
      el.addEventListener('contextmenu', function(e){ e.preventDefault(); openPanel(item); });
      el.addEventListener('keydown', function(e){
        if(e.target !== el && e.target.closest('button, a, input, select, textarea')) return;
        if(e.key === 'Enter' || e.key === ' '){ e.preventDefault(); openItem(item); }
      });
    }
    function selectItem(el, item){
      $$('.item-card.selected').forEach(function(n){ n.classList.remove('selected'); });
      el.classList.add('selected');
      state.selected = item;
    }
    function openItem(item){
      if(item.isDirectory) navigate(itemUrl(item.name));
      else openPreview(item);
    }

    /* =========================================================
       DETAILS PANEL (the mockup's single interaction model for
       every action - info-btn on a card opens this instead of a
       right-click menu; Star lives here as a real action since
       grid/list cards themselves only carry the info button)
       ========================================================= */
    var panelItem = null;
    function openPanel(item){
      panelItem = item;
      var path = itemPath(item.name);
      var starred = isStarred(path);
      var canWrite = state.authRequired && !hostHtmlEnabled;
      $('#panelTitle').textContent = item.isDirectory ? 'Folder details' : 'File details';
      var extText = extOf(item.name) ? (' · .' + escapeHtml(extOf(item.name))) : '';
      var sizeHtml = '<div class="field"><label>Size</label><div class="value">' + fmtBytes(item.size || 0) + '</div></div>';
      var html =
        '<div class="field"><label>Name</label><div class="value">'+escapeHtml(item.name)+'</div></div>' +
        '<div class="field"><label>Type</label><div class="value">'+(item.isDirectory ? 'Folder' : 'File'+extText)+'</div></div>' +
        (item.isDirectory ? '<div class="field"><label>Size</label><div class="value" id="panelFolderSize">Calculating...</div></div>' : sizeHtml) +
        '<div class="field"><label>Modified</label><div class="value">'+fmtDate(item.lastModified)+'</div></div>';
      $('#panelBody').innerHTML = html;
      if(item.isDirectory){
        fetch(itemUrl(item.name) + '?info=1&_=' + Date.now(), {credentials:'same-origin'}).then(function(r){ return r.json(); }).then(function(info){
          if(info && info.status === 'ok' && panelItem === item){
            var sizeEl = $('#panelFolderSize');
            if(sizeEl) sizeEl.textContent = fmtBytes(info.size || 0);
          }
        }).catch(function(){});
      }

      var actions = '<button class="btn-secondary" id="panelOpenBtn">'+(item.isDirectory?'Open':'Preview')+'</button>';
      if(!item.isDirectory && kindOf(item.name,false) === 'text') actions += '<button class="btn-secondary" id="panelEditBtn" '+(canWrite?'':'disabled')+'>Edit</button>';
      actions += '<button class="btn-secondary" id="panelDownloadBtn">'+(item.isDirectory?'Download ZIP':'Download')+'</button>';
      actions += '<button class="btn-secondary'+(starred?' starred':'')+'" id="panelStarBtn">'+(starred?'★ Starred':'☆ Star')+'</button>';
      actions += '<button class="btn-secondary" id="panelRenameBtn" '+(canWrite?'':'disabled')+'>Rename</button>';
      actions += '<button class="btn-danger" id="panelDeleteBtn" '+(canWrite?'':'disabled')+'>Delete</button>';
      $('#panelActions').innerHTML = actions;

      var openBtn = $('#panelOpenBtn'); if(openBtn) openBtn.onclick = function(){ closePanel(); openItem(item); };
      var editBtn = $('#panelEditBtn'); if(editBtn) editBtn.onclick = function(){ if(!requireSecure(function(){ closePanel(); openPreview(item, true); })) return; closePanel(); openPreview(item, true); };
      var dlBtn = $('#panelDownloadBtn'); if(dlBtn) dlBtn.onclick = function(){ downloadItem(item.name, item.isDirectory); };
      var starBtn = $('#panelStarBtn'); if(starBtn) starBtn.onclick = function(){
        var now = toggleStarred(path, item);
        starBtn.classList.toggle('starred', now);
        starBtn.innerHTML = now ? '★ Starred' : '☆ Star';
        toast(now ? 'Added to Starred' : 'Removed from Starred');
      };
      var renBtn = $('#panelRenameBtn'); if(renBtn) renBtn.onclick = function(){ if(!requireSecure(function(){ closePanel(); openRenameModal(item.name); })) return; closePanel(); openRenameModal(item.name); };
      var delBtn = $('#panelDeleteBtn'); if(delBtn) delBtn.onclick = function(){ if(!requireSecure(function(){ closePanel(); openDeleteModal(item.name, item.isDirectory); })) return; closePanel(); openDeleteModal(item.name, item.isDirectory); };

      $('#detailsPanel').classList.add('open');
      $('#panelOverlay').classList.add('open');
    }
    function closePanel(){
      var dp = $('#detailsPanel'); if(dp) dp.classList.remove('open');
      var po = $('#panelOverlay'); if(po) po.classList.remove('open');
      panelItem = null;
    }
    /* =========================================================
       WRITE GUARD / DOWNLOAD / RAW ACTION SENDER (unchanged)
       ========================================================= */
    var pendingSecureAction = null;
    var pendingSecureCancel = null;
    function requireSecure(afterUnlock){
      if(hostHtmlEnabled){ toast('This server is in read-only Host HTML mode', 'error'); return false; }
      if(!state.authRequired){ toast('Set a Secure Mode username and password in the WebServer app to enable changes', 'error'); return false; }
      if(!state.secure){
        pendingSecureAction = typeof afterUnlock === 'function' ? afterUnlock : null;
        pendingSecureCancel = null;
        openAuthInfo(true);
        return false;
      }
      return true;
    }
    function isItemBusy(name){
      if(processingItems[name]){ toast('An operation is already in progress on "'+name+'"', 'error'); return true; }
      return false;
    }
    function downloadItem(name, isDir){
      if(isItemBusy(name)) return;
      processingItems[name] = true;
      var url = state.cwd + '?download=' + (isDir ? 'zip' : 'file') + '&path=' + encodeURIComponent(name);
      var link = document.createElement('a');
      link.href = url;
      link.rel = 'noopener';
      link.style.display = 'none';
      document.body.appendChild(link);
      link.click();
      setTimeout(function(){
        if(link && link.parentNode) link.parentNode.removeChild(link);
        delete processingItems[name];
      }, 1000);
    }
    function sendAction(p){
      return new Promise(function(resolve, reject){
        function runAction(){
          fetch(state.cwd, { method:'POST', credentials:'same-origin', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:p })
            .then(function(r){
              if(r.status === 401){
                state.secure = false; state.authExpiresInSeconds = 0; updateModeUI();
                pendingSecureAction = runAction;
                pendingSecureCancel = function(){ reject(new Error('Authentication cancelled')); };
                openAuthInfo(true);
                return null;
              }
              return r.json().then(resolve);
            }).catch(reject);
        }
        if(!hostHtmlEnabled && state.authRequired && !state.secure){
          pendingSecureAction = runAction;
          pendingSecureCancel = function(){ reject(new Error('Authentication cancelled')); };
          openAuthInfo(true);
        } else runAction();
      });
    }

    /* =========================================================
       DELETE / RENAME (modals replace native confirm()/prompt())
       ========================================================= */
    function openDeleteModal(name, isDir){
      $('#deleteModalTitle').textContent = 'Delete "' + name + '"?';
      $('#deleteModalSub').textContent = isDir
        ? 'This removes the folder and everything inside it from the device.'
        : 'This removes the file from the device.';
      $('#deleteModal').classList.remove('hidden');
      $('#deleteModalConfirm').onclick = function(){
        $('#deleteModal').classList.add('hidden');
        deleteItem(name);
      };
    }
    function deleteItem(name){
      if(isItemBusy(name)) return;
      processingItems[name] = true;
      sendAction('action=delete&name=' + encodeURIComponent(name)).then(function(j){
        delete processingItems[name];
        if(j.status === 'ok'){ toast('Deleted "'+name+'"'); navigate(state.cwd); }
        else toast(j.message || 'Delete failed', 'error');
      }).catch(function(e){ delete processingItems[name]; toast('Delete request failed', 'error'); });
    }
    function openRenameModal(name){
      $('#renameInput').value = name;
      $('#renameModal').classList.remove('hidden');
      $('#renameInput').focus();
      $('#renameModalSave').onclick = function(){
        var nn = $('#renameInput').value.trim();
        if(!nn || nn === name) { $('#renameModal').classList.add('hidden'); return; }
        $('#renameModal').classList.add('hidden');
        renameItem(name, nn);
      };
    }
    function renameItem(name, nn){
      if(isItemBusy(name)) return;
      processingItems[name] = true;
      currentRenameName = name; currentNewName = nn;
      sendAction('action=rename&name=' + encodeURIComponent(name) + '&newname=' + encodeURIComponent(nn)).then(function(j){
        delete processingItems[name];
        if(j.status === 'ok'){ toast('Renamed to "'+nn+'"'); navigate(state.cwd); }
        else if(j.status === 'duplicate'){ openDuplicateModal('rename', nn); }
        else toast(j.message || 'Rename failed', 'error');
      }).catch(function(e){ delete processingItems[name]; toast('Rename request failed', 'error'); });
    }

    /* =========================================================
       "+ NEW" DROPDOWN: folder / text file / upload / chunked
       ========================================================= */
    function bindNewDropdown(){
      var newBtn = $('#newBtn'), newDropdown = $('#newDropdown');
      if(newBtn) newBtn.addEventListener('click', function(e){ e.stopPropagation(); newDropdown.classList.toggle('hidden'); });
      document.addEventListener('click', function(e){
        if(newDropdown && !newBtn.contains(e.target) && !newDropdown.contains(e.target)) newDropdown.classList.add('hidden');
      });
      $$('.dropdown-item', newDropdown).forEach(function(item){
        item.addEventListener('click', function(){
          var action = this.dataset.action;
          newDropdown.classList.add('hidden');
          if(action === 'folder'){
            if(!requireSecure(function(){ $('#folderNameInput').value=''; $('#folderModal').classList.remove('hidden'); $('#folderNameInput').focus(); })) return;
            $('#folderNameInput').value = '';
            $('#folderModal').classList.remove('hidden');
            $('#folderNameInput').focus();
          } else if(action === 'text'){
            if(!requireSecure(function(){ $('#textFileName').value=''; $('#textContent').value=''; $('#textModal').classList.remove('hidden'); $('#textFileName').focus(); })) return;
            $('#textFileName').value = ''; $('#textContent').value = '';
            $('#textModal').classList.remove('hidden');
            $('#textFileName').focus();
          } else if(action === 'upload'){
            if(!requireSecure(function(){ chunksMode=false; $('#fileInput').click(); })) return;
            chunksMode = false;
            $('#fileInput').click();
          } else if(action === 'chunked'){
            if(!requireSecure(function(){ chunksMode=true; $('#fileInput').click(); })) return;
            chunksMode = true;
            $('#fileInput').click();
          }
        });
      });

      var folderInput = $('#folderNameInput'), folderCreate = $('#folderModalCreate');
      if(folderInput) folderInput.addEventListener('input', function(){ folderCreate.disabled = this.value.trim().length===0; });
      if(folderInput) folderInput.addEventListener('keydown', function(e){ if(e.key==='Enter' && !folderCreate.disabled) folderCreate.click(); });
      var folderClose = $('#folderModalClose'), folderCancel = $('#folderModalCancel');
      if(folderClose) folderClose.onclick = function(){ $('#folderModal').classList.add('hidden'); };
      if(folderCancel) folderCancel.onclick = function(){ $('#folderModal').classList.add('hidden'); };
      if(folderCreate) folderCreate.onclick = function(){
        var name = $('#folderNameInput').value.trim(); if(!name) return;
        $('#folderModal').classList.add('hidden');
        sendAction('action=mkdir&name=' + encodeURIComponent(name)).then(function(j){
          if(j.status === 'ok'){ toast('Created "'+name+'"'); navigate(state.cwd); }
          else toast(j.message || 'Create folder failed', 'error');
        });
      };

      var textName = $('#textFileName'), textCreate = $('#textModalCreate');
      if(textName) textName.addEventListener('input', function(){ textCreate.disabled = this.value.trim().length===0; });
      var textClose = $('#textModalClose'), textCancel = $('#textModalCancel');
      if(textClose) textClose.onclick = function(){ $('#textModal').classList.add('hidden'); };
      if(textCancel) textCancel.onclick = function(){ $('#textModal').classList.add('hidden'); };
      if(textCreate) textCreate.onclick = function(){
        var name = $('#textFileName').value.trim() || 'untitled.txt';
        var content = $('#textContent').value;
        $('#textModal').classList.add('hidden');
        sendAction('action=mkfile&name=' + encodeURIComponent(name)).then(function(j){
          if(j.status !== 'ok'){ toast(j.message || 'Create file failed', 'error'); return; }
          if(!content){ toast('Created "'+name+'"'); navigate(state.cwd); return; }
          saveFileContent(name, content, function(ok){
            toast(ok ? 'Created "'+name+'"' : 'Created, but writing content failed', ok?undefined:'error');
            navigate(state.cwd);
          });
        });
      };

      $$('[data-modal-close]').forEach(function(btn){
        btn.addEventListener('click', function(){ $('#'+btn.dataset.modalClose).classList.add('hidden'); });
      });
      var renClose = $('#renameModalClose'), renCancel = $('#renameModalCancel');
      if(renClose) renClose.onclick = function(){ $('#renameModal').classList.add('hidden'); };
      if(renCancel) renCancel.onclick = function(){ $('#renameModal').classList.add('hidden'); };
      var delCancel = $('#deleteModalCancel');
      if(delCancel) delCancel.onclick = function(){ $('#deleteModal').classList.add('hidden'); };
      var authClose = $('#authModalClose2');
      if(authClose) authClose.onclick = function(){ $('#authModal').classList.add('hidden'); pendingSecureAction = null; if($('#authPassword')) $('#authPassword').value=''; if(pendingSecureCancel){ var cancel=pendingSecureCancel; pendingSecureCancel=null; cancel(); } };
      var unlockBtn = $('#unlockBtn');
      if(unlockBtn) unlockBtn.onclick = function(){ openAuthInfo(false); };
      var unlockSubmit = $('#authModalUnlock');
      if(unlockSubmit) unlockSubmit.onclick = submitSecureUnlock;
      var lockBtn = $('#authModalLock');
      if(lockBtn) lockBtn.onclick = lockSecureMode;
      var authPassword = $('#authPassword');
      if(authPassword) authPassword.addEventListener('keydown', function(e){ if(e.key === 'Enter') submitSecureUnlock(); });
      var authUsername = $('#authUsername');
      if(authUsername) authUsername.addEventListener('keydown', function(e){ if(e.key === 'Enter' && $('#authPassword')) $('#authPassword').focus(); });
    }

    /* duplicate-name conflict dialog (shared by rename + upload flows) */
    function openDuplicateModal(kind, name, onResolve){
      var overlay = document.createElement('div');
      overlay.className = 'modal-overlay';
      var box = document.createElement('div');
      box.className = 'modal-content';
      var safeName = escapeHtml(name);
      var timerId = null;
      var showTimer = kind === 'upload';
      box.innerHTML =
        '<h3 class="text-lg font-semibold text-foreground">Item already exists</h3>'+
        '<p class="mt-1 text-sm text-muted-foreground">"'+safeName+'" already exists. What would you like to do?</p>'+
        '<div class="mt-4 flex flex-wrap gap-2">'+
          '<button class="rounded-full px-4 py-2 text-sm font-medium" id="dupReplace" style="background:hsl(var(--destructive));color:hsl(var(--destructive-foreground));">Replace</button>'+
          '<button class="rounded-full px-4 py-2 text-sm font-medium hover:bg-muted" id="dupSkip">Skip</button>'+
          '<button class="rounded-full px-4 py-2 text-sm font-medium hover:bg-muted" id="dupCancel">Cancel</button>'+
        '</div>'+
        (showTimer ? '<p class="mt-3 text-xs text-muted-foreground text-center" id="dupTimer">Auto-skip in 60s</p>' : '');
      overlay.appendChild(box);
      document.body.appendChild(overlay);

      function cleanup(){ clearTimeout(timerId); overlay.remove(); }

      if(showTimer){
        var timerSec = 60;
        var timerEl = box.querySelector('#dupTimer');
        (function tick(){
          if(timerSec <= 0){ cleanup(); if(onResolve) onResolve('skip'); return; }
          timerEl.textContent = 'Auto-skip in ' + timerSec + 's';
          timerSec--;
          timerId = setTimeout(tick, 1000);
        })();
      }

      box.querySelector('#dupReplace').addEventListener('click', function(){
        cleanup();
        if(kind === 'rename'){
          sendAction('action=rename&name=' + encodeURIComponent(currentRenameName) + '&newname=' + encodeURIComponent(currentNewName) + '&overwrite=true').then(function(j){
            if(j.status === 'ok'){ toast('Replaced'); navigate(state.cwd); }
            else toast(j.message || 'Replace failed', 'error');
          });
        } else if(onResolve) onResolve('replace');
      });
      box.querySelector('#dupSkip').addEventListener('click', function(){
        cleanup();
        if(kind === 'rename'){
          var base = currentNewName, ext = '';
          var dot = currentNewName.lastIndexOf('.');
          if(dot > 0){ base = currentNewName.substring(0,dot); ext = currentNewName.substring(dot); }
          var counter = 1, maxTries = 100;
          (function attempt(){
            if(counter > maxTries){ toast('Too many duplicates \u2013 rename failed', 'error'); return; }
            var tryName = base + ' ' + counter + ext;
            sendAction('action=rename&name=' + encodeURIComponent(currentRenameName) + '&newname=' + encodeURIComponent(tryName)).then(function(j){
              if(j.status === 'ok'){ toast('Renamed to "'+tryName+'"'); navigate(state.cwd); }
              else if(j.status === 'duplicate'){ counter++; attempt(); }
              else toast(j.message || 'Skip failed', 'error');
            });
          })();
        } else if(onResolve) onResolve('skip');
      });
      box.querySelector('#dupCancel').addEventListener('click', function(){
        cleanup();
        if(onResolve) onResolve('cancel');
      });
    }

    /* =========================================================
       UPLOAD ENGINE (resumable, 10MB-chunked, sample-based dedup
       preflight) - ported verbatim from the original implementation,
       now driving the new bottom-right upload panel instead of the
       old drawer.
       ========================================================= */
    function uploadRow(file){
      var id = uid();
      var row = document.createElement('div');
      row.className = 'upload-row';
      row.id = 'up-' + id;
      row.innerHTML =
        '<div class="upload-row-top"><span>'+escapeHtml(file.name)+'</span><span class="upload-row-percent">0%</span></div>'+
        '<div class="upload-track"><div class="upload-fill"></div></div>'+
        '<div class="upload-row-status">'+fmtBytes(file.size)+' \u00b7 queued\u2026</div>';
      $('#uploadList').appendChild(row);
      return row;
    }
    function setRowProgress(row, pct){
      row.querySelector('.upload-row-percent').textContent = pct + '%';
      row.querySelector('.upload-fill').style.width = pct + '%';
    }
    function setRowStatus(row, text, isError){
      var s = row.querySelector('.upload-row-status');
      s.textContent = text;
      s.style.color = isError ? 'hsl(var(--destructive))' : '';
    }
    function maybeCloseDrawerAutoHide(){
      var pending = $$('.upload-row:not(.done):not(.failed)', $('#uploadList')).length;
      setBusy(pending > 0);
    }

    function handleFiles(fileList){
      if(!requireSecure(function(){ handleFiles(fileList); })) return;
      var files = Array.prototype.slice.call(fileList);
      if(!files.length) return;
      uploadTargetFolder = state.cwd;
      pendingFiles = files;
      currentFileIndex = 0;
      var panel = $('#uploadPanel');
      panel.classList.add('open');
      $('#uploadPanelTitle').textContent = 'Uploading ' + files.length + ' file' + (files.length>1?'s':'');
      $('#uploadList').innerHTML = '';
      state.uploadRows = files.map(uploadRow);
      currentUploadFile = pendingFiles[0];
      resetUploadState();
      startUpload(false);
    }

    function resetUploadState(){
      uploadToken = null; neededChunks = null; overwriteFlag = false; totalChunksCount = 0; completedCount = 0;
    }
    function advanceQueue(rowIndex, statusText){
      resetUploadState();
      currentFileIndex++;
      maybeCloseDrawerAutoHide();
      if(currentFileIndex < pendingFiles.length){
        currentUploadFile = pendingFiles[currentFileIndex];
        startUpload(false);
      } else {
        if(state.cwd === uploadTargetFolder) navigate(state.cwd);
        uploadTargetFolder = null;
      }
    }
    function skipCurrentFile(rowIndex, reason){
      var row = state.uploadRows[rowIndex];
      var msg = reason==='identical' ? 'Skipped (identical)' : reason==='duplicate' ? 'Skipped (duplicate)' : reason==='cancelled' ? 'Skipped (cancelled)' : 'Error: ' + reason;
      row.classList.add('failed');
      setRowStatus(row, msg, true);
      advanceQueue(rowIndex);
    }

    function startUpload(overwrite){
      var file = currentUploadFile;
      var rowIndex = currentFileIndex;
      var row = state.uploadRows[rowIndex];
      overwriteFlag = overwrite;
      setRowStatus(row, 'Checking…');
      var totalSize = file.size;
      var isSmall = totalSize <= 10 * 1024 * 1024;
      var blobToSend;
      if(isSmall){
        blobToSend = file;
      } else {
        var sliceSize = 1024 * 1024;
        var slices = [];
        slices.push(file.slice(0, sliceSize));
        var midStart = Math.floor(totalSize / 2 - sliceSize / 2);
        slices.push(file.slice(midStart, midStart + sliceSize));
        slices.push(file.slice(totalSize - sliceSize, totalSize));
        blobToSend = new Blob(slices);
      }
      var reader = new FileReader();
      reader.onerror = function(){
        setRowStatus(row, 'Could not read the selected file', true);
        skipCurrentFile(rowIndex, 'file-read');
      };
      reader.onload = function(e){
        var rawBytes = e.target.result;
        var xhr = new XMLHttpRequest();
        xhr.withCredentials = true;
        xhr.timeout = 180000;
        activeXHRs.push(xhr);
        var mode = chunksMode ? 'chunks' : 'normal';
        var modified = Number(file.lastModified || 0);
        var qs = '?name=' + encodeURIComponent(file.name) + '&size=' + totalSize +
          '&modified=' + modified + '&mode=' + mode;
        if(overwrite) qs += '&overwrite=true';
        xhr.open('POST', uploadTargetFolder + qs, true);
        xhr.setRequestHeader('Content-Type', 'application/octet-stream');
        function cleanup(){ activeXHRs = activeXHRs.filter(function(h){ return h !== xhr; }); }
        xhr.onload = function(){
          cleanup();
          if(xhr.status === 200){
            try{
              var resp = JSON.parse(xhr.responseText);
              if(resp.status === 'identical'){
                setRowStatus(row, 'Identical file already exists', true);
                skipCurrentFile(rowIndex, 'identical');
              } else if(resp.status === 'complete'){
                row.classList.add('done');
                setRowProgress(row, 100);
                setRowStatus(row, 'Done');
                advanceQueue(rowIndex);
              } else if(resp.status === 'ok'){
                uploadToken = resp.token || null;
                if(resp.needed !== undefined && resp.needed !== null && resp.needed !== ''){
                  neededChunks = String(resp.needed).split(',').map(Number).filter(function(n){ return Number.isInteger(n) && n >= 0; });
                  neededChunks.sort(function(a,b){ return a-b; });
                } else neededChunks = [];
                completedCount = Number(resp.completed || 0);
                totalChunksCount = chunksMode ? (neededChunks.length + completedCount) : completedCount;
                if(chunksMode && uploadToken){
                  setRowStatus(row, completedCount > 0
                    ? 'Resuming from ' + completedCount + '/' + totalChunksCount + ' saved chunks…'
                    : 'Starting chunked upload…');
                  finishChunkedUpload(rowIndex, file, neededChunks, overwrite);
                } else {
                  setRowProgress(row, 0);
                  uploadFileDirect(rowIndex, file, overwrite);
                }
              } else if(resp.status === 'duplicate'){
                openDuplicateModal('upload', resp.name, function(action){
                  if(action === 'replace') startUpload(true);
                  else if(action === 'skip') skipAndRenameFile(rowIndex);
                  else skipCurrentFile(rowIndex, 'cancelled');
                });
              } else if(resp.status === 'locked'){
                setRowStatus(row, resp.message || 'This file already has an active upload.', true);
                skipCurrentFile(rowIndex, 'locked');
              } else {
                setRowStatus(row, resp.message || 'Upload check failed', true);
                skipCurrentFile(rowIndex, 'preflight');
              }
            }catch(e){
              setRowStatus(row, 'Invalid server response', true);
              skipCurrentFile(rowIndex, 'invalid-response');
            }
          } else {
            var message = 'HTTP ' + xhr.status;
            try { var err = JSON.parse(xhr.responseText); if(err.message) message = err.message; } catch(ignore) {}
            setRowStatus(row, message, true);
            skipCurrentFile(rowIndex, 'preflight');
          }
        };
        xhr.onerror = function(){ cleanup(); setRowStatus(row, 'Network error during upload check', true); skipCurrentFile(rowIndex, 'network'); };
        xhr.ontimeout = function(){ cleanup(); setRowStatus(row, 'Upload check timed out', true); skipCurrentFile(rowIndex, 'timeout'); };
        xhr.send(rawBytes);
      };
      reader.readAsArrayBuffer(blobToSend);
    }

    function skipAndRenameFile(rowIndex){
      var file = currentUploadFile;
      var dot = file.name.lastIndexOf('.');
      var base = dot > 0 ? file.name.substring(0,dot) : file.name;
      var ext = dot > 0 ? file.name.substring(dot) : '';
      var newFile = new File([file], base + ' 1' + ext, {type:file.type});
      currentUploadFile = newFile;
      resetUploadState();
      startUpload(false);
    }

    function uploadFileDirect(rowIndex, file, overwrite){
      var row = state.uploadRows[rowIndex];
      var d = new FormData();
      d.append('filename', file, file.name);
      var x = new XMLHttpRequest();
      x.withCredentials = true;
      x.timeout = 15 * 60 * 1000;
      activeXHRs.push(x);
      var url = uploadTargetFolder;
      var params = [];
      if(uploadToken) params.push('token=' + encodeURIComponent(uploadToken));
      if(overwrite) params.push('overwrite=true');
      if(params.length) url += '?' + params.join('&');
      x.open('POST', url, true);
      x.upload.addEventListener('progress', function(e){
        if(e.lengthComputable){
          var p = Math.round((e.loaded/e.total)*100);
          setRowProgress(row, p);
          setRowStatus(row, 'Uploading ' + p + '%');
        }
      });
      function cleanup(){ activeXHRs = activeXHRs.filter(function(h){ return h !== x; }); }
      x.onload = function(){
        cleanup();
        if(x.status === 200){
          try{
            var resp = JSON.parse(x.responseText);
            if(resp.status === 'ok' || resp.status === 'complete'){
              row.classList.add('done');
              setRowProgress(row, 100);
              setRowStatus(row, 'Done');
              advanceQueue(rowIndex);
            } else {
              setRowStatus(row, resp.message || 'Upload failed', true);
              skipCurrentFile(rowIndex, 'upload');
            }
          }catch(e){ setRowStatus(row, 'Invalid server response', true); skipCurrentFile(rowIndex, 'invalid-response'); }
        } else {
          var message = 'HTTP ' + x.status;
          try { var err = JSON.parse(x.responseText); if(err.message) message = err.message; } catch(ignore) {}
          setRowStatus(row, message, true);
          skipCurrentFile(rowIndex, 'upload');
        }
      };
      x.onerror = function(){ cleanup(); setRowStatus(row, 'Network error during upload', true); skipCurrentFile(rowIndex, 'network'); };
      x.ontimeout = function(){ cleanup(); setRowStatus(row, 'Upload timed out', true); skipCurrentFile(rowIndex, 'timeout'); };
      x.send(d);
    }

    function uploadSingleChunk(row, file, idx){
      var chunkSize = 10 * 1024 * 1024;
      var start = idx * chunkSize;
      var end = Math.min(start + chunkSize, file.size);
      var blob = file.slice(start, end);
      var form = new FormData();
      var padded = ('00000' + idx).slice(-5);
      var chunkName = 'chunk_' + padded + '.dat';
      form.append(chunkName, blob, chunkName);
      return new Promise(function(resolve, reject){
        var xhr = new XMLHttpRequest();
        xhr.withCredentials = true;
        xhr.timeout = 15 * 60 * 1000;
        activeXHRs.push(xhr);
        var url = uploadTargetFolder + '?token=' + encodeURIComponent(uploadToken);
        xhr.open('POST', url, true);
        function cleanup(){ activeXHRs = activeXHRs.filter(function(h){ return h !== xhr; }); }
        xhr.onload = function(){
          cleanup();
          if(xhr.status === 200){
            try{
              var resp = JSON.parse(xhr.responseText);
              if(resp.status === 'ok' || resp.status === 'complete'){
                completedCount++;
                setRowStatus(row, 'Uploading chunks: ' + completedCount + '/' + totalChunksCount + ' complete');
                setRowProgress(row, Math.round((completedCount / Math.max(totalChunksCount, 1)) * 100));
                resolve();
              } else reject(new Error(resp.message || ('Chunk ' + (idx + 1) + ' failed')));
            }catch(e){ reject(e); }
          } else {
            var message = 'HTTP ' + xhr.status;
            try { var err = JSON.parse(xhr.responseText); if(err.message) message = err.message; } catch(ignore) {}
            reject(new Error(message));
          }
        };
        xhr.onerror = function(){ cleanup(); reject(new Error('Network error uploading chunk ' + (idx + 1))); };
        xhr.ontimeout = function(){ cleanup(); reject(new Error('Timed out uploading chunk ' + (idx + 1))); };
        xhr.send(form);
      });
    }

    function uploadChunksInParallel(rowIndex, file, chunks, overwrite){
      var row = state.uploadRows[rowIndex];
      var queue = (chunks || []).slice();
      var firstError = null;
      function worker(){
        if(firstError || !queue.length) return Promise.resolve();
        var idx = queue.shift();
        return uploadSingleChunk(row, file, idx).then(worker, function(err){
          if(!firstError) firstError = err;
          // Let other in-flight chunks settle before returning the failure.
          return Promise.resolve();
        });
      }
      var workerCount = Math.min(CONCURRENCY, Math.max(queue.length, 1));
      var workers = [];
      for(var i = 0; i < workerCount; i++) workers.push(worker());
      return Promise.all(workers).then(function(){
        if(firstError) throw firstError;
      });
    }

    function finishChunkedUpload(rowIndex, file, chunks, overwrite){
      var row = state.uploadRows[rowIndex];
      uploadChunksInParallel(rowIndex, file, chunks, overwrite)
        .then(function(){ return finalizeUpload(rowIndex, 0); })
        .then(function(){
          row.classList.add('done');
          setRowProgress(row, 100);
          setRowStatus(row, 'Done');
          advanceQueue(rowIndex);
        })
        .catch(function(err){
          setRowStatus(row, 'Upload failed: ' + err.message + '. Select the same file again to resume completed chunks.', true);
          skipCurrentFile(rowIndex, 'upload');
        });
    }

    function finalizeUpload(rowIndex, recoveryCount){
      recoveryCount = recoveryCount || 0;
      var row = state.uploadRows[rowIndex];
      return new Promise(function(resolve, reject){
        var xhr = new XMLHttpRequest();
        xhr.withCredentials = true;
        xhr.timeout = 180000;
        activeXHRs.push(xhr);
        var url = uploadTargetFolder + '?token=' + encodeURIComponent(uploadToken) + '&action=finalize';
        if(overwriteFlag) url += '&overwrite=true';
        xhr.open('POST', url, true);
        xhr.setRequestHeader('Content-Type', 'text/plain');
        function cleanup(){ activeXHRs = activeXHRs.filter(function(h){ return h !== xhr; }); }
        xhr.onload = function(){
          cleanup();
          if(xhr.status === 200){
            try{
              var resp = JSON.parse(xhr.responseText);
              if(resp.status === 'ok' || resp.status === 'complete'){
                resolve();
              } else if(resp.status === 'incomplete' && resp.needed){
                var missing = String(resp.needed).split(',').map(Number).filter(function(n){
                  return Number.isInteger(n) && n >= 0 && n < totalChunksCount;
                }).sort(function(a,b){ return a-b; });
                if(!missing.length || recoveryCount >= 3){
                  reject(new Error('Server reports missing chunks: ' + resp.needed));
                  return;
                }
                setRowStatus(row, 'Completing ' + missing.length + ' missing chunk(s)…');
                uploadChunksInParallel(rowIndex, currentUploadFile, missing, overwriteFlag)
                  .then(function(){ return finalizeUpload(rowIndex, recoveryCount + 1); })
                  .then(resolve, reject);
              } else reject(new Error(resp.message || 'Finalization failed'));
            }catch(e){ reject(e); }
          } else {
            var message = 'HTTP ' + xhr.status;
            try { var err = JSON.parse(xhr.responseText); if(err.message) message = err.message; } catch(ignore) {}
            reject(new Error(message));
          }
        };
        xhr.onerror = function(){ cleanup(); reject(new Error('Network error during finalization')); };
        xhr.ontimeout = function(){ cleanup(); reject(new Error('Finalization timed out')); };
        xhr.send('finalize');
      });
    }

    window.addEventListener('beforeunload', function(e){
      var stillUploading = pendingFiles.length > 0 && currentFileIndex < pendingFiles.length;
      if(stillUploading){
        e.preventDefault();
        e.returnValue = 'You have pending uploads. Leaving will discard them.';
      }
      activeXHRs.forEach(function(xhr){ xhr.abort(); });
      activeXHRs = [];
    });

    /* =========================================================
       PREVIEW / EDIT VIEWER
       Image/video/audio/pdf preview kept as-is (native browser
       rendering). Text gets a NEW capability the mockup only
       faked with alert(): a real read/edit toggle that POSTs
       back to a new server endpoint (action=savefile) - see
       ServerHandler.java. Editing is disabled for files whose
       preview had to be truncated (>2MB) since saving a partial
       view back would silently corrupt the rest of the file.
       ========================================================= */
    var previewItem = null, previewTruncated = false, previewEditing = false, previewObjectUrl = null;
    var archiveState = null;
    var previewRequestSeq = 0;
    function stopPreviewMedia(){
      var body = $('#previewBody');
      if(previewObjectUrl){
        try { URL.revokeObjectURL(previewObjectUrl); } catch(e) {}
        previewObjectUrl = null;
      }
      if(!body) return;
      $$("video, audio", body).forEach(function(m){
        try{
          m.pause();
          m.removeAttribute('src');
          while(m.firstChild) m.removeChild(m.firstChild);
          m.load();
        }catch(e){}
      });
      $$("iframe.pdf-frame", body).forEach(function(frame){
        try { frame.removeAttribute('src'); } catch(e) {}
      });
    }

    function archiveDownloadUrl(entryPath){
      if(!archiveState || !entryPath) return '';
      return archiveState.url + '?archive=1&entry=' + encodeURIComponent(entryPath) + '&download=1&_=' + Date.now();
    }

    function archiveOpenUrl(entryPath){
      if(!archiveState || !entryPath) return '';
      return archiveState.url + '?archive=1&entry=' + encodeURIComponent(entryPath) + '&_=' + Date.now();
    }

    function syncArchivePreviewLinks(){
      var downloadBtn = $('#previewDownload');
      var openTab = $('#previewOpenTab');
      if(!downloadBtn || !openTab) return;
      if(archiveState && archiveState.mode === 'entry' && archiveState.entryPath){
        downloadBtn.href = archiveDownloadUrl(archiveState.entryPath);
        openTab.href = archiveOpenUrl(archiveState.entryPath);
      } else if(archiveState){
        downloadBtn.href = archiveState.url;
        openTab.href = archiveState.url;
      }
    }

    function renderPdfPreview(url, body){
      // Keep the PDF on its original same-origin URL. Android/Chrome's native
      // PDF renderer does not reliably handle blob: URLs inside an iframe.
      body.innerHTML = '';
      var frame = document.createElement('iframe');
      frame.className = 'pdf-frame';
      frame.title = 'PDF preview';
      frame.setAttribute('loading', 'eager');
      frame.setAttribute('referrerpolicy', 'same-origin');
      frame.src = url;
      body.appendChild(frame);
    }

    function closePreview(){
      previewRequestSeq++;
      archiveState = null;
      previewItem = null;
      previewTruncated = false;
      previewEditing = false;
      var pm = $('#previewModal');
      if(pm){ pm.classList.add('hidden'); pm.classList.remove('preview-large','archive-list-mode','archive-entry-mode','text-edit-mode'); }
      var body = $('#previewBody'); if(body) body.classList.remove('archive-body');
      var foot = $('#previewFoot'); if(foot) foot.style.display = 'none';
      var editToggle = $('#previewEditToggle'); if(editToggle) editToggle.style.display = 'none';
      stopPreviewMedia();
    }

    function archiveChildren(entries, prefix){
      var base = prefix ? prefix.replace(/\/+$/,'') + '/' : '';
      var seen = {};
      var out = [];
      (entries || []).forEach(function(entry){
        var name = entry && entry.name ? String(entry.name) : '';
        if(base && name.indexOf(base) !== 0) return;
        var rest = base ? name.slice(base.length) : name;
        if(!rest) return;
        var slash = rest.indexOf('/');
        if(slash === -1){
          out.push({ name: name, label: rest, isDirectory: !!entry.isDirectory, size: entry.size || 0, compressedSize: entry.compressedSize || 0, lastModified: entry.lastModified || 0, synthetic: false });
        } else {
          var dirName = base + rest.slice(0, slash);
          if(!seen[dirName]){
            seen[dirName] = true;
            out.push({ name: dirName, label: rest.slice(0, slash), isDirectory: true, size: 0, compressedSize: 0, lastModified: 0, synthetic: true });
          }
        }
      });
      out.sort(function(a, b){
        if(a.isDirectory !== b.isDirectory) return a.isDirectory ? -1 : 1;
        return a.label.localeCompare(b.label);
      });
      return out;
    }

    function archiveRenderBreadcrumbs(body){
      var bar = document.createElement('div');
      bar.className = 'archive-toolbar';
      var pathWrap = document.createElement('div');
      pathWrap.className = 'archive-pathparts';
      var root = document.createElement('button');
      root.className = 'archive-path-button' + (!archiveState.prefix ? ' active' : '');
      root.textContent = archiveState.isApk ? 'Package root' : (archiveState.isDeb ? 'Debian package root' : 'Archive root');
      root.onclick = function(){ archiveState.prefix = ''; archiveState.search = ''; archiveRenderArchive(body); };
      pathWrap.appendChild(root);
      var parts = (archiveState.prefix || '').split('/').filter(Boolean);
      var accumulated = '';
      parts.forEach(function(part, index){
        accumulated = accumulated ? accumulated + '/' + part : part;
        var sep = document.createElement('span');
        sep.className = 'archive-path-separator';
        sep.textContent = '/';
        pathWrap.appendChild(sep);
        var crumb = document.createElement('button');
        crumb.className = 'archive-path-button' + (index === parts.length - 1 ? ' active' : '');
        crumb.textContent = part;
        var target = accumulated;
        crumb.onclick = function(){ archiveState.prefix = target; archiveState.search = ''; archiveRenderArchive(body); };
        pathWrap.appendChild(crumb);
      });
      bar.appendChild(pathWrap);
      if(archiveState && archiveState.canWrite){
        var extract = document.createElement('button');
        extract.className = 'archive-action-btn';
        extract.textContent = 'Extract all';
        extract.title = 'Extract the whole archive into a new folder here';
        extract.onclick = function(){ extractCurrentArchive(extract); };
        bar.appendChild(extract);
      }
      return bar;
    }

    function extractCurrentArchive(triggerBtn){
      if(!archiveState || archiveState.extracting) return;
      archiveState.extracting = true;
      if(triggerBtn){ triggerBtn.disabled = true; triggerBtn.textContent = 'Extracting…'; }
      sendAction('action=extractarchive&archive=' + encodeURIComponent(archiveState.archiveName)).then(function(j){
        if(archiveState) archiveState.extracting = false;
        if(j.status === 'ok'){
          toast(j.message || ('Extracted "' + archiveState.archiveName + '"'));
          closePreview();
          navigate(state.cwd);
        } else {
          toast(j.message || 'Extract failed', 'error');
          if(triggerBtn){ triggerBtn.disabled = false; triggerBtn.textContent = 'Extract'; }
        }
      }).catch(function(){
        if(archiveState) archiveState.extracting = false;
        toast('Extract request failed', 'error');
        if(triggerBtn){ triggerBtn.disabled = false; triggerBtn.textContent = 'Extract'; }
      });
    }

    function archiveApkCategory(entry){
      var name = String(entry.name || '').replace(/\\/g, '/').replace(/^\/+/, '').toLowerCase();
      if(name === 'androidmanifest.xml' || /(^|\/)manifest\/(androidmanifest\.xml)$/.test(name) || /(^|\/)manifest\.json$/.test(name)) return 'manifest';
      if(/(^|\/)classes\d*\.dex$/.test(name) || /\.dex$/.test(name)) return 'dex';
      if(name === 'resources.arsc' || name.indexOf('res/') === 0 || name.indexOf('/res/') !== -1) return 'resources';
      if(name.indexOf('assets/') === 0 || name.indexOf('/assets/') !== -1) return 'assets';
      if(name.indexOf('lib/') === 0 || name.indexOf('/lib/') !== -1 || /\.so$/.test(name)) return 'native';
      return entry.isDirectory ? 'folders' : 'other';
    }

    function archiveGenericCategory(entry){
      if(entry.isDirectory) return 'folders';
      var kind = kindOf(entry.label || entry.name || '', false);
      if(kind === 'image') return 'images';
      if(kind === 'video' || kind === 'audio') return 'media';
      if(kind === 'pdf' || kind === 'doc') return 'documents';
      return 'files';
    }

    function archiveBinaryApkInfo(path){
      if(!archiveState || !archiveState.isApk) return null;
      var name = String(path || '').replace(/\\/g, '/');
      var lower = name.toLowerCase();
      if(/(^|\/)androidmanifest\.xml$/.test(lower)) return { title:'Compiled Android manifest', message:'This manifest is stored in Android binary XML format, not ordinary readable XML. Download this entry and inspect it with an APK-aware manifest viewer.' };
      if(/(^|\/)classes\d*\.dex$/.test(lower) || /\.dex$/.test(lower)) return { title:'Dalvik executable (DEX)', message:'This file contains compiled Android application bytecode. It is a binary component and cannot be meaningfully displayed as plain text here.' };
      if(/(^|\/)resources\.arsc$/.test(lower)) return { title:'Compiled Android resources', message:'This resource table contains compiled Android resource values. Download it for inspection with Android build tools.' };
      if((lower.indexOf('res/') !== -1 || lower.indexOf('/res/') !== -1) && /\.xml$/.test(lower)) return { title:'Compiled Android resource XML', message:'XML files under an APK res/ directory are normally compiled binary XML. Download this entry for APK-aware inspection.' };
      if(/(^|\/)lib\/.*\.so$/.test(lower) || /\.so$/.test(lower)) return { title:'Native shared library', message:'This is a compiled native library. It can be downloaded, but it is not a text preview.' };
      if(/^meta-inf\/.*\.(rsa|dsa|ec)$/.test(lower)) return { title:'APK signing material', message:'This is binary signing metadata. Download the entry to inspect it with an appropriate certificate tool.' };
      return null;
    }

    function archiveImmediateFolderCount(path){
      var base = path ? path.replace(/\/+$/,'') + '/' : '';
      var seen = {};
      (archiveState.entries || []).forEach(function(e){
        var name = String(e.name || '').replace(/\\/g, '/');
        if(name.indexOf(base) !== 0) return;
        var rest = name.slice(base.length);
        var slash = rest.indexOf('/');
        if(slash > 0) seen[base + rest.slice(0,slash)] = true;
      });
      return Object.keys(seen).length;
    }

    function archiveRenderRows(list, resultLabel){
      if(!archiveState || !list) return;
      list.innerHTML = '';
      var query = String(archiveState.search || '').trim().toLowerCase();
      var rows;
      if(query){
        rows = (archiveState.entries || []).map(function(e){
          var full = String(e.name || '').replace(/\\/g,'/').replace(/^\/+|\/+$/g,'');
          if(!full) return null;
          var parts = full.split('/');
          return { name:full, label:parts[parts.length-1], pathLabel:parts.length>1?parts.slice(0,-1).join('/'):'', isDirectory:!!e.isDirectory || String(e.name || '').endsWith('/'), size:e.size||0, compressedSize:e.compressedSize||0, lastModified:e.lastModified||0, synthetic:false };
        }).filter(function(e){ return e && (e.name.toLowerCase().indexOf(query)!==-1); });
      } else {
        rows = archiveChildren(archiveState.entries, archiveState.prefix || '');
      }
      var filter = archiveState.filter || 'all';
      rows = rows.filter(function(entry){
        if(filter === 'all') return true;
        if(filter === 'folders') return !!entry.isDirectory;
        if(filter === 'files') return !entry.isDirectory;
        var category = archiveState.isApk ? archiveApkCategory(entry) : archiveGenericCategory(entry);
        return category === filter;
      });
      var sort = archiveState.sortBy || 'name';
      rows.sort(function(a,b){
        if(!query && a.isDirectory !== b.isDirectory) return a.isDirectory ? -1 : 1;
        if(sort === 'size') return (Number(b.size)||0) - (Number(a.size)||0) || a.label.localeCompare(b.label);
        if(sort === 'type') return extOf(a.label).localeCompare(extOf(b.label)) || a.label.localeCompare(b.label);
        if(sort === 'modified') return (Number(b.lastModified)||0) - (Number(a.lastModified)||0) || a.label.localeCompare(b.label);
        return a.label.localeCompare(b.label, undefined, {numeric:true, sensitivity:'base'});
      });
      if(resultLabel) resultLabel.textContent = rows.length + (query ? ' matches across archive' : ' items in this folder');
      rows.forEach(function(entry){
        var row = document.createElement('div');
        row.className = 'archive-row';
        var main = document.createElement('div');
        main.className = 'archive-row-main';
        main.style.cursor = 'pointer';
        var kind = entry.isDirectory ? 'folder' : kindOf(entry.label || entry.name, false);
        var info = document.createElement('div');
        info.className = 'archive-entry-info';
        var title = document.createElement('span');
        title.className = 'archive-name';
        title.textContent = entry.label || entry.name;
        info.appendChild(title);
        var sub = document.createElement('span');
        sub.className = 'archive-entry-subpath';
        if(query && entry.pathLabel) sub.textContent = entry.pathLabel;
        else if(entry.isDirectory) sub.textContent = archiveImmediateFolderCount(entry.name) + ' subfolders';
        else if(entry.lastModified) sub.textContent = 'Modified ' + fmtDate(entry.lastModified);
        else sub.textContent = archiveState.isApk ? archiveApkCategory(entry).toUpperCase() : extOf(entry.label).toUpperCase() || 'FILE';
        info.appendChild(sub);
        main.innerHTML = iconSvg(kind, 'entry-icon type-' + kind, 18);
        main.appendChild(info);
        if(!entry.isDirectory){
          var ext = document.createElement('span');
          ext.className = 'archive-ext-pill';
          ext.textContent = extOf(entry.label) || 'FILE';
          main.appendChild(ext);
        }
        var meta = document.createElement('span');
        meta.className = 'archive-meta';
        if(entry.isDirectory) meta.textContent = 'Folder';
        else {
          meta.textContent = fmtBytes(entry.size || 0);
          if(entry.compressedSize > 0 && entry.size > 0 && entry.compressedSize < entry.size){
            var saved = Math.round((1 - entry.compressedSize / entry.size) * 100);
            meta.title = fmtBytes(entry.compressedSize) + ' compressed · ' + saved + '% smaller';
          }
        }
        main.appendChild(meta);
        main.onclick = function(){
          if(entry.isDirectory){
            archiveState.prefix = entry.name.replace(/\/+$/,'');
            archiveState.search = '';
            archiveState.mode = 'list';
            archiveRenderArchive(bodyForArchive(list));
          } else {
            archiveState.mode = 'entry';
            archiveState.entryPath = entry.name;
            syncArchivePreviewLinks();
            archiveRenderArchive(bodyForArchive(list));
          }
        };
        row.appendChild(main);
        if(!entry.isDirectory){
          var dlBtn = document.createElement('button');
          dlBtn.className = 'archive-dl-btn';
          dlBtn.title = 'Download ' + (entry.label || 'file');
          dlBtn.setAttribute('aria-label', 'Download ' + (entry.label || 'file'));
          dlBtn.innerHTML = downloadButtonSvg();
          dlBtn.onclick = function(e){
            e.stopPropagation();
            var a = document.createElement('a');
            a.href = archiveDownloadUrl(entry.name);
            a.download = entry.label || '';
            a.style.display = 'none';
            document.body.appendChild(a);
            a.click();
            setTimeout(function(){ if(a.parentNode) a.parentNode.removeChild(a); }, 1000);
          };
          row.appendChild(dlBtn);
        }
        list.appendChild(row);
      });
      if(!rows.length){
        var empty = document.createElement('div');
        empty.className = 'no-preview';
        empty.textContent = query ? 'No archive entries match this search.' : 'No entries match this filter in this folder.';
        list.appendChild(empty);
      }
    }

    function bodyForArchive(list){
      var node = list;
      while(node && !node.classList.contains('archive-preview')) node = node.parentNode;
      return node && node.parentNode ? node.parentNode : $('#previewBody');
    }

    function archiveRenderArchive(body){
      if(!archiveState || !archiveState.entries){ return; }
      syncArchivePreviewLinks();
      if(archiveState.mode === 'entry' && archiveState.entryPath){ archiveRenderEntry(body); return; }
      var previewModal = $('#previewModal');
      if(previewModal){ previewModal.classList.add('archive-list-mode'); previewModal.classList.remove('archive-entry-mode'); }
      var wrap = document.createElement('div');
      wrap.className = 'archive-preview';
      wrap.appendChild(archiveRenderBreadcrumbs(body));
      if(archiveState.isDeb && archiveState.notices && archiveState.notices.length){
        // Keep genuine safety/entry-limit notices, but do not repeat the
        // unsupported-compression explanation in the package browser UI.
        var visibleDebNotices = archiveState.notices.filter(function(notice){
          return !/uses a compression format that this build can list and download but cannot expand internally/i.test(String(notice || ''));
        });
        if(visibleDebNotices.length){
          var debNotice = document.createElement('div');
          debNotice.className = 'deb-viewer-notice';
          debNotice.textContent = visibleDebNotices.join(' ');
          wrap.appendChild(debNotice);
        }
      }
      if(archiveState.isJar && archiveState.canWrite){
        var jarNotice = document.createElement('div');
        jarNotice.className = 'jar-edit-notice';
        jarNotice.textContent = 'JAR signature note: editing a signed JAR changes its contents and invalidates its existing digital signature.';
        wrap.appendChild(jarNotice);
      }
      var controls = document.createElement('div'); controls.className = 'archive-controls';
      var search = document.createElement('label'); search.className = 'archive-search';
      search.innerHTML = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></svg>';
      var searchInput = document.createElement('input');
      searchInput.type = 'search'; searchInput.placeholder = archiveState.isApk ? 'Find manifest, DEX, resources…' : 'Search archive contents…';
      searchInput.value = archiveState.search || '';
      searchInput.setAttribute('aria-label', 'Search inside archive');
      search.appendChild(searchInput);
      var sort = document.createElement('select'); sort.className = 'archive-sort'; sort.setAttribute('aria-label','Sort archive entries');
      [['name','Name'],['size','Size'],['type','Type'],['modified','Modified']].forEach(function(option){ var o=document.createElement('option');o.value=option[0];o.textContent='Sort: '+option[1];sort.appendChild(o); });
      sort.value = archiveState.sortBy || 'name';
      controls.appendChild(search); controls.appendChild(sort); wrap.appendChild(controls);

      var filterRow = document.createElement('div'); filterRow.className = 'archive-filter-row';
      var filters = archiveState.isApk
        ? [['all','All'],['manifest','Manifest'],['dex','DEX'],['resources','Resources'],['assets','Assets'],['native','Libraries'],['folders','Folders'],['other','Other']]
        : [['all','All'],['folders','Folders'],['files','Files'],['images','Images'],['media','Media'],['documents','Documents']];
      filters.forEach(function(item){
        var btn = document.createElement('button'); btn.type = 'button'; btn.className = 'archive-filter' + ((archiveState.filter || 'all') === item[0] ? ' active' : '');
        btn.textContent = item[1];
        btn.onclick = function(){ archiveState.filter = item[0]; $$('.archive-filter', filterRow).forEach(function(b){b.classList.toggle('active',b===btn);}); archiveRenderRows(list, resultLabel); };
        filterRow.appendChild(btn);
      });
      wrap.appendChild(filterRow);
      var listHead = document.createElement('div'); listHead.className = 'archive-list-head';
      var count = document.createElement('span'); count.textContent = 'CONTENTS';
      var resultLabel = document.createElement('span'); resultLabel.className = 'archive-result-count';
      listHead.appendChild(count); listHead.appendChild(resultLabel); wrap.appendChild(listHead);
      var list = document.createElement('div'); list.className = 'archive-list'; wrap.appendChild(list);
      body.innerHTML = ''; body.appendChild(wrap);
      searchInput.addEventListener('input', function(){ archiveState.search = searchInput.value; archiveRenderRows(list, resultLabel); });
      sort.addEventListener('change', function(){ archiveState.sortBy = sort.value; archiveRenderRows(list, resultLabel); });
      // Keep an active row navigation target independent of list rendering.
      archiveRenderRows(list, resultLabel);
    }

    function archiveRenderEntry(body){
      if(!archiveState || !archiveState.entryPath) return;
      stopPreviewMedia();
      syncArchivePreviewLinks();
      var kind = kindOf(archiveState.entryPath, false);
      var binaryInfo = archiveBinaryApkInfo(archiveState.entryPath);
      var previewModal = $('#previewModal');
      if(previewModal){
        previewModal.classList.toggle('archive-list-mode', !!binaryInfo);
        previewModal.classList.toggle('archive-entry-mode', !binaryInfo);
      }
      if(binaryInfo){
        var binaryCard = document.createElement('div');
        binaryCard.className = 'archive-binary-card';
        var binaryIcon = document.createElement('div');
        binaryIcon.innerHTML = iconSvg('apk', 'entry-icon type-apk', 30);
        var binaryTitle = document.createElement('div'); binaryTitle.className = 'archive-binary-title'; binaryTitle.textContent = binaryInfo.title;
        var binaryText = document.createElement('p'); binaryText.className = 'archive-binary-copy'; binaryText.textContent = binaryInfo.message;
        var binaryDownload = document.createElement('a'); binaryDownload.className = 'archive-binary-download'; binaryDownload.href = archiveDownloadUrl(archiveState.entryPath); binaryDownload.download = archiveState.entryPath.split('/').pop(); binaryDownload.textContent = 'Download this component';
        binaryCard.appendChild(binaryIcon); binaryCard.appendChild(binaryTitle); binaryCard.appendChild(binaryText); binaryCard.appendChild(binaryDownload);
        body.innerHTML = ''; body.appendChild(binaryCard);
        return;
      }
      var container = document.createElement('div');
      container.className = 'archive-entry-view';
      var toolbar = document.createElement('div');
      toolbar.className = 'archive-entry-toolbar';
      var back = document.createElement('button');
      back.className = 'archive-back-btn';
      back.textContent = 'Back to list';
      back.onclick = function(){
        previewRequestSeq++;
        stopPreviewMedia();
        archiveState.mode = 'list';
        archiveState.entryPath = '';
        archiveRenderArchive(body);
      };
      toolbar.appendChild(back);
      var title = document.createElement('div');
      title.className = 'archive-entry-title';
      title.textContent = archiveState.entryPath;
      title.setAttribute('title', archiveState.entryPath);
      toolbar.appendChild(title);
      syncArchivePreviewLinks();
      container.appendChild(toolbar);
      var content = document.createElement('div');
      content.className = 'archive-entry-body';
      content.innerHTML = '<div class="no-preview">Loading archive entry…</div>';
      container.appendChild(content);
      body.innerHTML = '';
      body.appendChild(container);
      var token = ++previewRequestSeq;
      if(kind === 'pdf'){
        var pdfFrame = document.createElement('iframe');
        pdfFrame.className = 'pdf-frame';
        pdfFrame.title = 'PDF preview: ' + archiveState.entryPath;
        pdfFrame.setAttribute('loading', 'eager');
        pdfFrame.setAttribute('referrerpolicy', 'same-origin');
        pdfFrame.src = archiveOpenUrl(archiveState.entryPath);
        content.innerHTML = '';
        content.appendChild(pdfFrame);
        return;
      }
      fetch(archiveState.url + '?archive=1&entry=' + encodeURIComponent(archiveState.entryPath) + '&_=' + Date.now(), {credentials:'same-origin'})
        .then(function(r){ if(!r.ok) throw new Error('HTTP ' + r.status); return kind === 'text' ? r.text() : r.blob(); })
        .then(function(payload){
          if(token !== previewRequestSeq) return;
          if(kind === 'text'){
            var ta = document.createElement('textarea');
            ta.className = 'editor';
            ta.value = payload;
            content.innerHTML = '';
            content.appendChild(ta);
            if(archiveState.canWrite && !hostHtmlEnabled){
              var saveBtn = document.createElement('button');
              saveBtn.className = 'rounded-full bg-primary px-4 py-2 text-sm font-medium text-primary-foreground hover:opacity-90 transition-opacity';
              saveBtn.textContent = 'Save';
              saveBtn.onclick = function(){
                sendAction('action=savearchivefile&archive=' + encodeURIComponent(archiveState.archiveName) + '&name=' + encodeURIComponent(archiveState.entryPath) + '&content=' + encodeURIComponent(ta.value))
                  .then(function(j){
                    if(j.status === 'ok'){ toast('Saved'); renderArchivePreview({name: archiveState.archiveName}, archiveState.url, body); }
                    else toast(j.message || 'Save failed', 'error');
                  })
                  .catch(function(){ toast('Save failed', 'error'); });
              };
              var delBtn = document.createElement('button');
              delBtn.className = 'rounded-full px-4 py-2 text-sm font-medium text-foreground hover:bg-muted transition-colors';
              delBtn.textContent = 'Delete';
              delBtn.onclick = function(){
                sendAction('action=deletearchiveentry&archive=' + encodeURIComponent(archiveState.archiveName) + '&name=' + encodeURIComponent(archiveState.entryPath))
                  .then(function(j){
                    if(j.status === 'ok'){ toast('Deleted'); renderArchivePreview({name: archiveState.archiveName}, archiveState.url, body); }
                    else toast(j.message || 'Delete failed', 'error');
                  })
                  .catch(function(){ toast('Delete failed', 'error'); });
              };
              var saveWrap = document.createElement('div');
              saveWrap.className = 'archive-entry-actions';
              saveWrap.appendChild(delBtn);
              saveWrap.appendChild(saveBtn);
              content.appendChild(saveWrap);
            }
          } else {
            var blobUrl = URL.createObjectURL(payload);
            previewObjectUrl = blobUrl;
            var preview;
            if(kind === 'image') preview = '<img src="' + blobUrl + '" alt="' + escapeHtml(archiveState.entryPath) + '">';
            else if(kind === 'video') preview = '<video src="' + blobUrl + '" controls></video>';
            else if(kind === 'audio') preview = '<audio src="' + blobUrl + '" controls style="width:90%;"></audio>';
            else preview = '<div class="no-preview">No preview for this archive entry.</div>';
            content.innerHTML = preview;
          }
        })
        .catch(function(){
          if(token !== previewRequestSeq) return;
          content.innerHTML = '<div class="no-preview">Could not load this archive entry.</div>';
        });
    }

    function renderArchivePreview(item, url, body){
      body.classList.add('archive-body');
      var token = ++previewRequestSeq;
      var archiveExt = extOf(item.name);
      var isDebPackage = archiveExt === 'deb';
      archiveState = { archiveName: item.name, url: url, entries: [], prefix: '', mode: 'list', entryPath: '', isApk: ['apk','aab','apks','apkm','xapk'].indexOf(archiveExt) !== -1, isJar: archiveExt === 'jar', isDeb: isDebPackage, notices: [], search: '', filter: 'all', sortBy: 'name', canWrite: !isDebPackage && state.authRequired && !hostHtmlEnabled };
      body.innerHTML = '<div class="no-preview">Loading archive contents…</div>';
      fetch(url + '?archive=1&_=' + Date.now(), {credentials:'same-origin'}).then(function(r){
        if(!r.ok) throw new Error('HTTP ' + r.status);
        return r.json();
      }).then(function(data){
        if(token !== previewRequestSeq) return;
        if(!data || data.status !== 'ok') throw new Error('Invalid archive payload');
        if(!archiveState) return;
        archiveState.entries = data.entries || [];
        archiveState.notices = data.notices || [];
        archiveState.count = data.count || archiveState.entries.length;
        archiveState.mode = 'list';
        syncArchivePreviewLinks();
        archiveRenderArchive(body);
      }).catch(function(){
        if(token !== previewRequestSeq) return;
        body.innerHTML = '<div class="no-preview">Could not read archive contents.<br>Use download to inspect it locally.</div>';
      });
    }

    function openPreview(item, startEditing){
      closePreview();
      previewItem = item; previewEditing = false; previewTruncated = false;
      var kind = kindOf(item.name, false);
      $('#previewName').textContent = item.name;
      var url = itemUrl(item.name);
      $('#previewDownload').href = url;
      var openTab = $('#previewOpenTab');
      if(openTab) openTab.href = url;
      var body = $('#previewBody');
      var previewModal = $('#previewModal');
      var isArchivePreview = kind === 'zip' || kind === 'apk' || kind === 'deb';
      if(previewModal){
        previewModal.classList.toggle('preview-large', isArchivePreview || kind === 'pdf');
        previewModal.classList.toggle('archive-list-mode', isArchivePreview);
        previewModal.classList.remove('archive-entry-mode');
      }
      if(body){
        body.classList.toggle('archive-body', isArchivePreview);
        body.classList.remove('text-preview-body');
      }
      var editToggle = $('#previewEditToggle');
      var foot = $('#previewFoot');
      foot.style.display = 'none';
      editToggle.style.display = 'none';

      if(kind === 'image'){
        body.innerHTML = '<img src="'+url+'" alt="'+escapeHtml(item.name)+'">';
      } else if(kind === 'video'){
        body.innerHTML = '<video src="'+url+'" controls></video>';
      } else if(kind === 'audio'){
        body.innerHTML = '<audio src="'+url+'" controls style="width:90%;"></audio>';
      } else if(kind === 'pdf'){
        renderPdfPreview(url, body);
      } else if(kind === 'zip' || kind === 'apk' || kind === 'deb') {
        renderArchivePreview(item, url, body);
      } else if(kind === 'text'){
        var canWrite = state.authRequired && !hostHtmlEnabled;
        if(canWrite) editToggle.style.display = 'flex';
        renderTextPreview(item, url, body, function(){
          if(startEditing && canWrite) enterEditMode();
        });
      } else {
        body.innerHTML = '<div class="no-preview">'+iconSvg(kind)+'<br><br>No inline preview for this file type.<br>Use download, or open it in a new tab.</div>';
      }
      $('#previewModal').classList.remove('hidden');
    }

    function renderTextPreview(item, url, body, onReady){
      var requestToken = previewRequestSeq;
      var CAP = 2 * 1024 * 1024; // keep the browser responsive on huge files
      body.classList.add('text-preview-body');
      body.innerHTML = '<div class="no-preview">Loading preview\u2026</div>';
      var knownSize = item.size || 0;
      var needsRange = knownSize > CAP;
      var req = needsRange
        ? fetch(url, { credentials:'same-origin', headers: { Range: 'bytes=0-' + (CAP - 1) } })
        : fetch(url, { credentials:'same-origin' });
      req.then(function(r){
        if(!r.ok && r.status !== 206) throw new Error('HTTP ' + r.status);
        return r.text();
      }).then(function(text){
        if(requestToken !== previewRequestSeq) return;
        previewTruncated = needsRange || text.length > CAP;
        if(text.length > CAP) text = text.slice(0, CAP);
        var pre = document.createElement('pre');
        pre.textContent = text + (previewTruncated ? '\n\n\u2026 (truncated \u2013 download to see the full file, editing is disabled for truncated previews)' : '');
        body.innerHTML = '';
        body.appendChild(pre);
        if(onReady) onReady();
      }).catch(function(){
        if(requestToken !== previewRequestSeq) return;
        body.innerHTML = '<div class="no-preview">Could not load a text preview.<br>Use download to open it.</div>';
      });
    }

    function enterEditMode(){
      if(previewTruncated){ toast('Editing is disabled for previews too large to load in full', 'error'); return; }
      var previewModal = $('#previewModal');
      if(previewModal) previewModal.classList.add('preview-large','text-edit-mode');
      var body = $('#previewBody');
      var pre = body.querySelector('pre');
      var text = pre ? pre.textContent : '';
      var ta = document.createElement('textarea');
      ta.className = 'editor';
      ta.value = text;
      body.innerHTML = '';
      body.appendChild(ta);
      ta.focus();
      previewEditing = true;
      $('#previewFoot').style.display = 'flex';
    }
    function exitEditMode(reload){
      previewEditing = false;
      $('#previewFoot').style.display = 'none';
      var previewModal = $('#previewModal');
      if(previewModal) previewModal.classList.remove('text-edit-mode','preview-large');
      if(previewItem) renderTextPreview(previewItem, itemUrl(previewItem.name), $('#previewBody'));
    }
    function saveFileContent(name, content, cb){
      sendAction('action=savefile&name=' + encodeURIComponent(name) + '&content=' + encodeURIComponent(content))
        .then(function(j){ cb(j.status === 'ok', j.message); })
        .catch(function(){ cb(false, 'Network error'); });
    }

    /* =========================================================
       OVERLAY / MODAL HELPERS (mockup convention: hidden class)
       ========================================================= */
    function closeAllOverlays(){
      $$('.modal-overlay').forEach(function(o){ if(!o.classList.contains('hidden')) o.classList.add('hidden'); });
      closePreview();
      closePanel();
      var nd = $('#newDropdown'); if(nd) nd.classList.add('hidden');
    }
    document.addEventListener('keydown', function(e){
      if(e.key === 'Escape') closeAllOverlays();
    });
    document.addEventListener('click', function(e){
      $$('.modal-overlay').forEach(function(ov){
        if(e.target === ov) ov.classList.add('hidden');
      });
    });

    /* =========================================================
       TOASTS
       ========================================================= */
    function toast(msg, type){
      var t = document.createElement('div');
      t.className = 'toast' + (type==='error' ? ' error' : '');
      t.textContent = msg;
      var host = $('#toasts');
      if(!host) return;
      host.appendChild(t);
      setTimeout(function(){
        t.style.opacity='0'; t.style.transition='opacity .2s';
        setTimeout(function(){ t.remove(); }, 200);
      }, 3200);
    }

    /* =========================================================
       MODE / CONNECTION / STORAGE (sidebar footer)
       ========================================================= */
    function updateModeUI(){
      var dot = $('#connDot');
      if(dot) dot.classList.toggle('public', !state.authRequired);
      var unlockBtn = $('#unlockBtn');
      if(unlockBtn){
        unlockBtn.style.display = state.authRequired ? 'inline-flex' : 'none';
        unlockBtn.classList.toggle('is-unlocked', !!state.secure);
        unlockBtn.setAttribute('aria-label', state.secure ? 'Secure Mode unlocked. Open session controls' : 'Unlock Secure Mode');
        var label = $('#unlockBtnLabel');
        if(label) label.textContent = state.secure ? 'Unlocked' : 'Unlock';
        unlockBtn.title = state.secure ? 'Secure Mode unlocked — click to lock or view session' : 'Unlock Secure Mode for one hour';
      }
      var addr = $('#connAddr');
      if(addr) addr.textContent = (typeof serverAddress !== 'undefined' && serverAddress) ? serverAddress : window.location.host;
      var uploadDisabled = hostHtmlEnabled;
      var newBtn = $('#newBtn'); if(newBtn) newBtn.style.display = uploadDisabled ? 'none' : '';
    }
    function updateStorageUI(freeBytes, totalBytes){
      var wrap = $('#storageWrap');
      if(freeBytes == null || totalBytes == null || freeBytes < 0 || totalBytes <= 0){
        if(wrap) wrap.style.display = 'none';
        return;
      }
      if(wrap) wrap.style.display = '';
      var used = totalBytes - freeBytes;
      var pct = Math.min(100, Math.max(0, (used/totalBytes)*100));
      var fill = $('#storageFill'); if(fill) fill.style.width = pct.toFixed(1) + '%';
      var txt = $('#storageText'); if(txt) txt.textContent = fmtBytes(used) + ' of ' + fmtBytes(totalBytes) + ' used';
    }
    function setAuthModalError(message){
      var error = $('#authModalError');
      if(!error) return;
      error.textContent = message || '';
      error.style.display = message ? 'block' : 'none';
    }
    function openAuthInfo(forceUnlock){
      var modal = $('#authModal');
      var title = $('#authModalTitle');
      var body = $('#authModalBody');
      var fields = $('#authLoginFields');
      var unlock = $('#authModalUnlock');
      var lock = $('#authModalLock');
      var pill = $('#authSessionPill');
      setAuthModalError('');
      if(!state.authRequired){
        title.textContent = 'Secure Mode is off';
        body.innerHTML = '<p>No Secure Mode credentials are configured. Set a username and password in the WebServer app to enable protected changes.</p><p class=\"mt-2\">Browsing and reading files remain available.</p>';
        if(fields) fields.style.display = 'none';
        if(unlock) unlock.style.display = 'none';
        if(lock) lock.style.display = 'none';
        if(pill) pill.style.display = 'none';
      } else if(state.secure && !forceUnlock){
        title.textContent = 'Secure Mode unlocked';
        var seconds = Math.max(0, state.authExpiresInSeconds || 0);
        body.textContent = 'Protected actions are enabled in this browser session. The session expires in about ' + Math.ceil(seconds / 60) + ' minute(s), and never lasts longer than one hour.';
        if(fields) fields.style.display = 'none';
        if(unlock) unlock.style.display = 'none';
        if(lock) lock.style.display = '';
        if(pill){ pill.textContent = 'Unlocked'; pill.style.display = ''; }
      } else {
        title.textContent = 'Unlock Secure Mode';
        body.textContent = 'Enter the username and password configured in the WebServer app.';
        if(fields) fields.style.display = '';
        if(unlock) unlock.style.display = '';
        if(lock) lock.style.display = 'none';
        if(pill) pill.style.display = 'none';
        var password = $('#authPassword');
        if(password) password.value = '';
      }
      modal.classList.remove('hidden');
      if(state.authRequired && !state.secure && !forceUnlock){
        var userInput = $('#authUsername'); if(userInput) userInput.focus();
      } else if(state.authRequired && !state.secure){
        var userInput2 = $('#authUsername'); if(userInput2) userInput2.focus();
      }
    }
    function submitSecureUnlock(){
      if(!state.authRequired){ openAuthInfo(); return; }
      var username = $('#authUsername') ? $('#authUsername').value : '';
      var password = $('#authPassword') ? $('#authPassword').value : '';
      if(!username || !password){ setAuthModalError('Enter both username and password.'); return; }
      var unlockButton = $('#authModalUnlock');
      if(unlockButton){ unlockButton.disabled = true; unlockButton.textContent = 'Checking…'; }
      fetch((state.cwd || '/') + '?action=auth-unlock', {
        method:'POST', credentials:'same-origin',
        headers:{'Content-Type':'application/x-www-form-urlencoded;charset=UTF-8'},
        body:'username=' + encodeURIComponent(username) + '&password=' + encodeURIComponent(password),
        cache:'no-store'
      }).then(function(response){
        return response.json().then(function(json){ return {ok:response.ok, status:response.status, data:json}; });
      }).then(function(result){
        if(!result.ok || !result.data || result.data.status !== 'ok' || !result.data.authenticated){
          setAuthModalError((result.data && result.data.message) || 'Incorrect username or password.');
          return;
        }
        state.secure = true;
        state.authExpiresInSeconds = Number(result.data.expiresInSeconds || 3600);
        if($('#authPassword')) $('#authPassword').value = '';
        updateModeUI();
        $('#authModal').classList.add('hidden');
        toast('Secure Mode unlocked for 1 hour');
        var pending = pendingSecureAction;
        pendingSecureAction = null;
        pendingSecureCancel = null;
        navigate(state.cwd, false, function(){ if(typeof pending === 'function') pending(); });
      }).catch(function(){ setAuthModalError('Could not contact the server. Try again.'); })
        .finally(function(){ if(unlockButton){ unlockButton.disabled = false; unlockButton.textContent = 'Unlock'; } });
    }
    function lockSecureMode(){
      fetch((state.cwd || '/') + '?action=auth-lock', { method:'POST', credentials:'same-origin', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:'', cache:'no-store' })
        .then(function(response){ return response.json(); })
        .then(function(){
          state.secure = false;
          state.authExpiresInSeconds = 0;
          updateModeUI();
          $('#authModal').classList.add('hidden');
          toast('Secure Mode locked');
          navigate(state.cwd, false);
        }).catch(function(){ toast('Could not lock Secure Mode', 'error'); });
    }

    /* =========================================================
       STARRED VIEW (real, localStorage-backed - renders straight
       from the cached metadata captured when each item was starred,
       no cross-folder re-scan needed)
       ========================================================= */
    function renderStarredView(area){
      var map = getStarred();
      var list = Object.keys(map).map(function(k){ return map[k]; });
      if(!list.length){
        area.innerHTML = emptyStateHtml('Nothing starred yet', 'Star files or folders from their details panel to find them here quickly.');
        return;
      }
      list.sort(function(a,b){ return a.name.localeCompare(b.name); });
      var isGrid = state.view === 'grid';
      var wrap = document.createElement('div');
      wrap.className = isGrid ? 'grid-view' : 'list-view';
      list.forEach(function(item){
        var kind = kindOf(item.name, item.isDirectory);
        var el = document.createElement('div');
        el.className = 'item-card ' + (item.isDirectory ? 'folder' : 'file');
        el.tabIndex = 0;
        el.setAttribute('role', 'button');
        el.setAttribute('aria-label', (item.isDirectory ? 'Open starred folder: ' : 'Preview starred file: ') + item.name);
        var unstarBtn = '<button class="info-btn starred" data-unstar title="Unstar" aria-label="Remove from starred">'+starButtonSvg(true)+'</button>';
        if(isGrid){
          el.innerHTML =
            '<div class="item-info">' +
              '<div class="preview-area">'+iconSvg(kind, '', 48)+'</div>' +
              '<div class="info-bar"><span class="icon">'+iconSvg(kind, '', 20)+'</span><span class="name">'+escapeHtml(item.name)+'</span>'+unstarBtn+'</div>' +
            '</div>';
        } else {
          el.innerHTML =
            '<div class="item-info"><div class="icon">'+iconSvg(kind, '', 24)+'</div><div class="name">'+escapeHtml(item.name)+'</div></div>' +
            '<div class="item-actions">'+unstarBtn+'</div>';
        }
        el.querySelector('[data-unstar]').addEventListener('click', function(e){
          e.stopPropagation();
          toggleStarred(item.path, item);
          renderStarredView(area);
        });
        function openStarredItem(){
          var savedPath = normalizePath(item.path || '/');
          var folder = item.isDirectory ? savedPath : (savedPath.slice(0, savedPath.lastIndexOf('/')) || '/');
          state.viewingStarred = false;
          navigate(folder, undefined, function(){
            if(!item.isDirectory) openPreview(item);
          });
        }
        el.addEventListener('click', function(e){
          if(e.target.closest('[data-unstar]')) return;
          openStarredItem();
        });
        el.addEventListener('keydown', function(e){
          if(e.target !== el && e.target.closest('button, a, input, select, textarea')) return;
          if(e.key === 'Enter' || e.key === ' '){ e.preventDefault(); openStarredItem(); }
        });
        wrap.appendChild(el);
      });
      area.appendChild(wrap);
    }


    /* =========================================================
       TOP-LEVEL WIRING
       ========================================================= */
    function bindTopLevel(){
      var panelCloseBtn = $('#panelCloseBtn');
      if(panelCloseBtn) panelCloseBtn.addEventListener('click', closePanel);
      var panelOverlayEl = $('#panelOverlay');
      if(panelOverlayEl) panelOverlayEl.addEventListener('click', closePanel);

      var searchInput = $('#searchInput');
      if(searchInput) searchInput.addEventListener('input', function(e){ state.query = e.target.value; renderFiles(); });

      var sortSelect = $('#sortSelect');
      var sortOrderBtn = $('#sortOrderBtn');
      function updateSortDescription(){
        if(!sortOrderBtn) return;
        var direction = state.sortDesc ? 'desc' : 'asc';
        var label = 'Sorted by ' + state.sort + ' (' + direction + ')';
        sortOrderBtn.setAttribute('title', label);
        sortOrderBtn.setAttribute('aria-label', label + '. Change sort direction');
        sortOrderBtn.classList.toggle('descending', state.sortDesc);
      }
      if(sortSelect) sortSelect.addEventListener('change', function(e){
        state.sort = e.target.value;
        updateSortDescription();
        renderFiles();
      });
      if(sortOrderBtn) sortOrderBtn.addEventListener('click', function(){
        state.sortDesc = !state.sortDesc;
        updateSortDescription();
        renderFiles();
      });
      updateSortDescription();

      var gridBtn = $('#gridViewBtn'), listBtn = $('#listViewBtn');
      function setView(v){
        state.view = v;
        storageSet('ws_view', v);
        if(gridBtn){ gridBtn.classList.toggle('active', v==='grid'); gridBtn.setAttribute('aria-pressed', v==='grid'); }
        if(listBtn){ listBtn.classList.toggle('active', v==='list'); listBtn.setAttribute('aria-pressed', v==='list'); }
        renderFiles();
      }
      if(gridBtn) gridBtn.addEventListener('click', function(){ setView('grid'); });
      if(listBtn) listBtn.addEventListener('click', function(){ setView('list'); });
      setView(state.view);

      var fileInput = $('#fileInput');
      if(fileInput) fileInput.addEventListener('change', function(e){ handleFiles(e.target.files); this.value=''; });

      var contentArea = $('#contentArea');
      if(contentArea){
        ['dragenter','dragover'].forEach(function(evt){
          contentArea.addEventListener(evt, function(e){ e.preventDefault(); contentArea.classList.add('dragging'); });
        });
        ['dragleave','drop'].forEach(function(evt){
          contentArea.addEventListener(evt, function(e){ e.preventDefault(); if(evt==='drop'||e.target===contentArea) contentArea.classList.remove('dragging'); });
        });
        contentArea.addEventListener('drop', function(e){
          if(state.viewingStarred) return;
          handleFiles(e.dataTransfer.files);
        });
      }

      var uploadPanelClose = $('#uploadPanelClose');
      if(uploadPanelClose) uploadPanelClose.addEventListener('click', function(){
        $('#uploadPanel').classList.remove('open');
        $('#uploadList').innerHTML = '';
      });

      var connCard = $('#sidebarConnCard');
      if(connCard) connCard.addEventListener('click', openAuthInfo);

      var themeToggle = $('#themeToggle'), themeIcon = $('#themeIcon');
      var themeQuery = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
      var savedTheme = storageGet('ws_theme', '');
      var followSystemTheme = savedTheme !== 'dark' && savedTheme !== 'light';
      var moonIcon = '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>';
      var sunIcon = '<circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42"/>';
      function applyTheme(t, persist){
        var isDark = t === 'dark';
        document.documentElement.classList.toggle('dark', isDark);
        document.documentElement.style.colorScheme = isDark ? 'dark' : 'light';
        var meta = document.querySelector('meta[name="theme-color"]');
        if(meta) meta.setAttribute('content', isDark ? '#121212' : '#f8fafd');
        if(themeIcon) themeIcon.innerHTML = isDark ? sunIcon : moonIcon;
        if(themeToggle){
          themeToggle.setAttribute('aria-label', isDark ? 'Switch to light theme' : 'Switch to dark theme');
          themeToggle.setAttribute('title', isDark ? 'Switch to light theme' : 'Switch to dark theme');
          themeToggle.setAttribute('aria-pressed', isDark ? 'true' : 'false');
        }
        if(persist){
          storageSet('ws_theme', t);
          followSystemTheme = false;
        }
      }
      applyTheme(savedTheme === 'dark' || savedTheme === 'light' ? savedTheme : (themeQuery && themeQuery.matches ? 'dark' : 'light'), false);
      if(themeToggle) themeToggle.addEventListener('click', function(){
        applyTheme(document.documentElement.classList.contains('dark') ? 'light' : 'dark', true);
      });
      if(themeQuery){
        var onSystemThemeChange = function(e){ if(followSystemTheme) applyTheme(e.matches ? 'dark' : 'light', false); };
        if(themeQuery.addEventListener) themeQuery.addEventListener('change', onSystemThemeChange);
        else if(themeQuery.addListener) themeQuery.addListener(onSystemThemeChange);
      }

      var sidebarMyDrive = $('#sidebarMyDrive'), sidebarServerBtn = $('#sidebarServerBtn');
      function goRoot(){ state.viewingStarred = false; navigate('/'); }
      if(sidebarMyDrive) sidebarMyDrive.addEventListener('click', goRoot);
      if(sidebarServerBtn) sidebarServerBtn.addEventListener('click', goRoot);

      var sidebarStarred = $('#sidebarStarred');
      if(sidebarStarred) sidebarStarred.addEventListener('click', function(){
        state.viewingStarred = true;
        $$('.nav-item').forEach(function(n){ n.classList.remove('active'); });
        sidebarStarred.classList.add('active');
        $('#breadcrumbNav').innerHTML = '<span class="breadcrumb-item active">Starred</span>';
        closePanel();
        renderFiles();
      });

      var menuToggle = $('#menuToggle'), closeSidebarBtn = $('#closeSidebarBtn'), sidebarOverlay = $('#sidebarOverlay'), sidebar = $('#sidebar'), bodyWrap = $('#bodyWrap');
      var isMobile = window.innerWidth < 769, sidebarOpen = true;
      function toggleSidebar(open){
        if(typeof open === 'undefined') open = !sidebarOpen;
        sidebarOpen = open;
        if(isMobile){
          sidebar.classList.toggle('open', open);
          sidebarOverlay.classList.toggle('open', open);
        } else {
          bodyWrap.classList.toggle('sidebar-hidden', !open);
          bodyWrap.classList.toggle('sidebar-visible', open);
        }
      }
      if(menuToggle) menuToggle.addEventListener('click', function(e){
        e.stopPropagation();
        if(isMobile){ sidebar.classList.add('open'); sidebarOverlay.classList.add('open'); sidebarOpen = true; }
        else toggleSidebar();
      });
      if(closeSidebarBtn) closeSidebarBtn.addEventListener('click', function(){
        if(isMobile){ sidebar.classList.remove('open'); sidebarOverlay.classList.remove('open'); sidebarOpen = false; }
        else toggleSidebar(false);
      });
      if(sidebarOverlay) sidebarOverlay.addEventListener('click', function(){
        sidebar.classList.remove('open'); sidebarOverlay.classList.remove('open'); sidebarOpen = false;
      });
      window.addEventListener('resize', function(){
        var nowMobile = window.innerWidth < 769;
        if(nowMobile !== isMobile){
          isMobile = nowMobile;
          sidebar.classList.remove('open'); sidebarOverlay.classList.remove('open');
          if(!isMobile) toggleSidebar(true);
        }
      });

      var previewClose = $('#previewClose');
      if(previewClose) previewClose.addEventListener('click', function(){ closePreview(); });
      var editToggle = $('#previewEditToggle');
      if(editToggle) editToggle.addEventListener('click', function(){ if(previewEditing) exitEditMode(); else if(requireSecure(function(){ enterEditMode(); })) enterEditMode(); });
      var editCancel = $('#previewEditCancel');
      if(editCancel) editCancel.addEventListener('click', function(){ exitEditMode(); });
      var editSave = $('#previewEditSave');
      if(editSave) editSave.addEventListener('click', function(){
        if(!previewItem) return;
        var ta = $('#previewBody textarea.editor');
        if(!ta) return;
        saveFileContent(previewItem.name, ta.value, function(ok, msg){
          if(ok){ toast('Saved'); previewItem.size = ta.value.length; previewItem.lastModified = Date.now(); exitEditMode(); }
          else toast(msg || 'Save failed', 'error');
        });
      });

      bindNewDropdown();

      if(hostHtmlEnabled){
        var nb = $('#newBtn'); if(nb) nb.style.display = 'none';
      }
    }

    /* =========================================================
       INIT - uses the server-hydrated items, no extra round trip
       for the first paint.
       ========================================================= */
    document.addEventListener('DOMContentLoaded', function(){
      bindTopLevel();
      try { history.replaceState({ folder: normalizePath(state.cwd) }, '', normalizePath(state.cwd)); } catch(e) {}
      renderCrumbs();
      updateModeUI();
      renderFiles();
      if(typeof initialFreeSpace === 'number' && typeof initialTotalSpace === 'number') updateStorageUI(initialFreeSpace, initialTotalSpace);
    });
})();


/* SK Player 4.2 — locked B2 design lab state, routing and interactions. */
(function () {
  const D = window.SKData;
  const params = new URLSearchParams(location.search);
  const clone = x => JSON.parse(JSON.stringify(x));
  const pick = (key, allowed, fallback) => {
    const v = params.get(key);
    return allowed.includes(v) ? v : fallback;
  };

  const initialScreen = params.get('screen') || 'home';
  const state = {
    palette: pick('palette', D.paletteThemes.map(p => p.id), 'b2'),
    theme: pick('theme', ['light', 'dark'], 'dark'),
    device: pick('device', ['phone', 'tablet'], 'phone'),
    entitlement: pick('entitlement', ['free', 'premium'], 'free'),
    screen: 'home',
    labScreen: 'home',
    folder: params.get('folder') || null,
    query: params.get('q') || '',
    sort: pick('sort', D.sortOptions, D.sortOptions[0]),
    view: pick('view', ['grid', 'list'], 'grid'),
    folders: clone(D.folders),
    hidden: clone(D.hiddenFolders),
    videos: clone(D.videos),
    recentStreams: clone(D.recentStreams),
    favourites: clone(D.recentStreams).filter(x => x.fav),
    settings: clone(D.settings),
    urlInput: '',
    urlError: null,
    lastRefreshed: null,
    searchReturn: { screen: 'home', folder: null },
    sheet: null,
    toast: null,
    undoHide: null,
    // playback (approved chrome, preserved)
    playing: true,
    chrome: true,
    drawer: false,
    seek: 0.44,
    playIndex: 0,
    playQueue: [],
    playbackReturn: 'folder',
    embed: params.get('embed') === '1',
    audit: params.get('audit') === '1'
  };
  if (params.get('palette')) state.settings.palette = state.palette;
  if (params.get('sheet')) state.sheet = makeDemoSheet(params.get('sheet'));
  if (initialScreen === 'folder-menu') {
    state.screen = 'home'; state.labScreen = 'folder-menu';
    state.sheet = { kind: 'folder', id: (state.folders[0] || {}).id };
  } else if (initialScreen === 'video-menu') {
    state.screen = 'folder'; state.labScreen = 'video-menu';
    state.folder = 'movies'; state.sheet = { kind: 'video', id: 'v1' };
  } else if (initialScreen === 'sort') {
    state.screen = 'home'; state.labScreen = 'sort'; state.sheet = { kind: 'sort' };
  } else if (initialScreen === 'pro') {
    state.screen = 'network'; state.labScreen = 'pro'; state.sheet = { kind: 'pro' };
  } else if (initialScreen === 'lt') {
    state.screen = 'settings'; state.labScreen = 'settings';
  } else {
    state.screen = initialScreen; state.labScreen = initialScreen;
    if (initialScreen === 'folder') state.folder = state.folder || (state.folders[0] || {}).id;
    if (initialScreen === 'playback') {
      state.playbackReturn = 'folder';
      state.folder = 'movies';
      state.playQueue = state.videos.filter(v => v.folder === 'movies');
      state.playIndex = 0;
    }
  }
  function makeDemoSheet(kind) {
    if (kind === 'folder') return { kind: 'folder', id: (state.folders[0] || {}).id };
    if (kind === 'video') return { kind: 'video', id: 'v1' };
    if (kind === 'sort') return { kind: 'sort' };
    if (kind === 'pro') return { kind: 'pro' };
    return null;
  }

  const $device = document.getElementById('device');
  const $notes = document.getElementById('notes');
  let toastTimer = null;

  function showToast(text, undo = false) {
    state.toast = { text, undo };
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
      if (state.toast && state.toast.text === text) { state.toast = null; if (!state.embed) render(); }
    }, undo ? 4500 : 2400);
  }

  function shellClasses() {
    document.documentElement.dataset.theme = state.theme;
    document.documentElement.dataset.palette = state.palette;
    document.documentElement.dataset.device = state.device;
    document.body.classList.toggle('embed', state.embed);
  }

  function syncControls() {
    document.querySelectorAll('[data-lab]').forEach(b => {
      const key = b.dataset.lab;
      const on = state[key] === b.dataset.value;
      b.classList.toggle('on', on);
      b.setAttribute('aria-pressed', String(on));
    });
    document.querySelectorAll('.studio-screens [data-screen]').forEach(b => {
      b.classList.toggle('on', b.dataset.screen === state.labScreen);
    });
  }

  function renderNotes() {
    const tips = {
      home: 'Home shows device video folders only. Top bar: SK logo/title, Search, Sort and View (grid/list). Exactly three bottom tabs: Home, Network, Settings. Long-press or three-dot opens the same folder menu.',
      'folder-menu': 'Folder long-press and the three-dot button open this same context menu. Hide folder is explicit and reversible from Settings → Hidden folders. No selection-mode hide-on-press.',
      'video-menu': 'Approved B2 video context menu styling. Global sorting lives only under the top-bar Sort control, separate from item actions.',
      sort: 'Global sort sheet (Newest first, Oldest first, Name A–Z, Largest first, Longest first). Separate from folder/video item actions.',
      settings: 'Compact category-based Settings: Appearance, Playback, Library, Hidden folders, About. Open Video File, metadata toggles and global Show Hidden Folders are removed.',
      appearance: 'B2 Blue is the approved default; additional colour themes (Emerald, Violet, Amber) change accent colours only, in both light and dark modes.',
      hidden: 'Hidden-folder recovery lives inside Settings. Hiding is explicit; Show / Unhide all restore folders to Home.',
      network: 'Flagship Network Stream page: URL input, Paste, Play, Recent streams and Favourites. StreamBoost is optional; standard streaming stays efficient and is never degraded.',
      pro: 'StreamBoost Pro architecture: extended buffering + disk caching gated by the existing premium entitlement (MonetizationBridge / Entitlement.ACTIVE). No pricing or buffer limits finalised; limits follow benchmarks. All buffering stops when playback stops.',
      playback: 'Approved playback interface preserved unchanged: 56 px top band, 50 px seek row, 46 px six-slot transport, 196 px drawer, BrandNavy + AccentCyan tokens.',
      components: 'Lab-only reusable components board for B2; Components is not part of the three-tab app navigation.',
    };
    const tip = tips[state.labScreen] || tips[state.screen] ||
      'Locked B2 with owner-requested final corrections: folders-only Home, 3 tabs, unified context menus, category Settings with subpages, flagship Network + StreamBoost architecture.';
    $notes.innerHTML = `<span class="note-tag">B2 · Owner final corrections</span>
      <h3>SK Player 4.2 · B2 refined</h3>
      <p>${tip}</p>
      <ul>
        <li>Palette: <strong>${state.palette === 'b2' ? 'B2 Blue (default)' : state.palette}</strong> · Theme: <strong>${state.theme}</strong></li>
        <li>Three tabs only: Home · Network · Settings. No separate Library page.</li>
        <li>Playback screen is preserved; no native Android code changed in this design pass.</li>
      </ul>`;
  }

  function render() {
    shellClasses();
    syncControls();
    window.SK = state;
    const fn = window.Screens[state.screen] || window.Screens.home;
    const html = fn(state);
    $device.innerHTML = state.screen === 'playback' ? html : `<div class="screen" data-screen="${state.screen}">${html}</div>`;
    renderNotes();
    fitLayout();
    if (state.audit) runAudit();
  }

  function runAudit() {
    const W = window.innerWidth;
    const issues = [];
    if (document.documentElement.scrollWidth > W + 1) issues.push({ t: 'page-overflow-x', sw: document.documentElement.scrollWidth, iw: W });
    document.querySelectorAll('#device *').forEach(el => {
      const cs = getComputedStyle(el);
      if (cs.display === 'none' || cs.visibility === 'hidden') return;
      const r = el.getBoundingClientRect();
      if (r.width === 0 || r.height === 0) return;
      if (r.right > W + 1 || r.left < -1) {
        // Horizontal scrollers are intentional only on lab bars; app content must fit.
        if (!el.closest('.studio-bar')) issues.push({ t: 'outside-viewport', cls: String(el.className || el.tagName).slice(0, 40), right: Math.round(r.right), left: Math.round(r.left) });
      }
      if (el.children.length === 0 && (el.textContent || '').trim() && el.scrollWidth > el.clientWidth + 2 &&
          cs.textOverflow !== 'ellipsis' && cs.overflowX !== 'auto' && cs.overflowX !== 'scroll' && cs.whiteSpace !== 'nowrap') {
        issues.push({ t: 'text-overflow', cls: String(el.className || el.tagName).slice(0, 30), txt: el.textContent.trim().slice(0, 30) });
      }
      if (el.scrollHeight > el.clientHeight + 4 && cs.overflowY === 'hidden' && !el.closest('.scroll') && !el.closest('.sheet')) {
        issues.push({ t: 'clipped-y', cls: String(el.className || el.tagName).slice(0, 40), sh: el.scrollHeight, ch: el.clientHeight });
      }
    });
    const pre = document.createElement('pre');
    pre.id = 'audit-result';
    pre.textContent = 'AUDIT ' + state.screen + ' ' + JSON.stringify(issues.slice(0, 12));
    pre.style.cssText = 'position:fixed;left:-9999px;top:0;visibility:hidden';
    document.body.appendChild(pre);
  }

  function fitLayout() {
    const note = document.getElementById('scaledNote');
    const shell = document.getElementById('deviceShell');
    const dev = $device;
    if (!dev || !shell) return;
    dev.style.transform = ''; dev.style.transformOrigin = 'top left';
    dev.style.width = ''; dev.style.height = '';
    shell.style.width = ''; shell.style.height = '';
    if (note) { note.hidden = true; note.textContent = ''; }
    if (state.embed) return;
    const mobile = window.innerWidth <= 760;
    if (mobile) {
      if (state.device === 'tablet') {
        const scale = window.innerWidth / 1180;
        dev.style.width = '1180px'; dev.style.height = '820px';
        dev.style.transform = `scale(${scale})`;
        shell.style.height = `${Math.round(820 * scale)}px`;
        if (note) { note.hidden = false; note.textContent = `Tablet layout scaled to ${Math.round(scale * 100)}% to fit · open on desktop/tablet for 1:1`; }
      }
      return;
    }
    if (state.device === 'tablet' && window.innerWidth - 44 < 1194) {
      const scale = (window.innerWidth - 44) / 1194;
      dev.style.width = '1180px'; dev.style.height = '820px';
      dev.style.transform = `scale(${scale})`;
      shell.style.width = `${Math.round(1180 * scale)}px`;
      shell.style.height = `${Math.round(820 * scale)}px`;
      if (note) { note.hidden = false; note.textContent = `Tablet layout scaled to ${Math.round(scale * 100)}% to fit this window`; }
    }
  }

  function setLabScreen(name) {
    state.sheet = null;
    state.toast = null;
    state.labScreen = name;
    if (name === 'folder-menu') {
      state.screen = 'home'; state.folder = null;
      state.sheet = { kind: 'folder', id: (state.folders[0] || {}).id };
    } else if (name === 'video-menu') {
      state.screen = 'folder'; state.folder = state.folder || (state.folders[0] || {}).id || 'movies';
      const v = state.videos.find(x => x.folder === state.folder) || state.videos[0];
      if (v) state.sheet = { kind: 'video', id: v.id };
    } else if (name === 'sort') {
      state.screen = 'home'; state.folder = null; state.sheet = { kind: 'sort' };
    } else if (name === 'pro') {
      state.screen = 'network'; state.sheet = { kind: 'pro' };
    } else if (name === 'folder') {
      state.screen = 'folder';
      state.folder = state.folder || (state.folders[0] || {}).id;
    } else if (name === 'playback') {
      state.screen = 'playback';
      state.playbackReturn = 'folder';
      state.folder = state.folder || 'movies';
      state.playQueue = state.videos.filter(v => v.folder === state.folder);
      state.playIndex = 0; state.seek = 0.44; state.playing = true; state.chrome = true; state.drawer = false;
    } else {
      state.screen = name;
    }
    syncURL();
    render();
  }

  function syncURL() {
    if (state.embed) return;
    const q = new URLSearchParams();
    q.set('screen', state.labScreen || state.screen);
    q.set('palette', state.palette); q.set('theme', state.theme);
    q.set('device', state.device); q.set('entitlement', state.entitlement);
    if (state.sort !== D.sortOptions[0]) q.set('sort', state.sort);
    if (state.view !== 'grid') q.set('view', state.view);
    history.replaceState(null, '', '?' + q.toString());
  }

  function formatBytes(bytes) {
    if (!bytes) return '0 MB';
    const gb = bytes / (1024 * 1024 * 1024);
    if (gb >= 1) return gb.toFixed(1).replace(/\.0$/, '') + ' GB';
    return Math.round(bytes / (1024 * 1024)) + ' MB';
  }
  function openFolderMenu(id) {
    state.sheet = { kind: 'folder', id };
    state.toast = null;
    render();
  }
  function openVideoMenu(id) { state.sheet = { kind: 'video', id }; state.toast = null; render(); }
  function openSort() { state.sheet = { kind: 'sort' }; state.toast = null; render(); }

  function sortVideos(list) {
    const arr = [...list];
    switch (state.sort) {
      case 'Oldest first': arr.sort((a, b) => a.added - b.added); break;
      case 'Name A–Z': arr.sort((a, b) => a.title.localeCompare(b.title)); break;
      case 'Largest first': arr.sort((a, b) => b.bytes - a.bytes); break;
      case 'Longest first': arr.sort((a, b) => b.secs - a.secs); break;
      default: arr.sort((a, b) => b.added - a.added);
    }
    return arr;
  }
  function fmtSec(sec) {
    sec = Math.max(0, Math.round(sec));
    const h = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60), s = sec % 60;
    return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}` : `${m}:${String(s).padStart(2, '0')}`;
  }

  function openFolder(id) {
    state.folder = id; state.screen = 'folder'; state.labScreen = 'folder'; state.sheet = null; state.toast = null;
    syncURL(); render();
  }

  function playVideo(id, startOver) {
    const v = state.videos.find(x => x.id === id);
    if (!v) return;
    const folderVids = sortVideos(state.videos.filter(x => x.folder === v.folder));
    state.playQueue = folderVids.map(x => ({ ...x }));
    state.playIndex = Math.max(0, folderVids.findIndex(x => x.id === id));
    const prev = state.screen;
    state.playbackReturn = prev === 'search' ? 'search' : (prev === 'network' ? 'network' : 'folder');
    state.folder = v.folder;
    state.seek = startOver ? 0 : (v.progress > 0 && v.progress < 1 ? v.progress : 0);
    state.playing = true; state.chrome = true; state.drawer = false;
    state.screen = 'playback'; state.labScreen = 'playback'; state.sheet = null; state.toast = null;
    syncURL(); render();
  }

  function parseStreamTitle(url, host) {
    try {
      const u = new URL(url);
      const segs = u.pathname.split('/').filter(Boolean);
      let last = segs.length ? decodeURIComponent(segs[segs.length - 1]) : '';
      last = last.replace(/\.(m3u8|mpd|mp4|mkv|webm|avi|mov|ts)$/i, '').replace(/[_-]+/g, ' ').trim();
      if (last && last.length > 1 && !/^index$/i.test(last)) return last.replace(/\b\w/g, c => c.toUpperCase());
      return host;
    } catch { return host || 'Network stream'; }
  }
  function streamKind(url) {
    if (/\.m3u8(\?|$)/i.test(url)) return 'HLS';
    if (/\.mpd(\?|$)/i.test(url)) return 'DASH';
    if (/^rtsp:/i.test(url)) return 'RTSP';
    return 'Video';
  }
  function playStreamUrl(url, knownTitle) {
    let host = '';
    try { host = new URL(url).host; } catch {}
    const existing = state.recentStreams.find(x => x.url === url) || state.favourites.find(x => x.url === url);
    const title = knownTitle || existing?.title || parseStreamTitle(url, host);
    const fav = state.favourites.some(x => x.url === url);
    const entry = existing ? { ...existing, lastPlayed: 'Just now', fav } : {
      id: 's' + Date.now(), title, url, host, kind: streamKind(url), lastPlayed: 'Just now', fav,
    };
    state.recentStreams = [entry, ...state.recentStreams.filter(x => x.url !== url)].slice(0, 12);
    // keep favourite object's lastPlayed current
    state.favourites = state.favourites.map(x => x.url === url ? { ...x, lastPlayed: 'Just now' } : x);
    state.playQueue = [{ title, thumb: 'assets/thumbs/coastline.jpg', res: streamKind(url), dur: 'LIVE', secs: 3600, folderName: 'Network' }];
    state.playIndex = 0; state.seek = 0; state.playing = true; state.chrome = true; state.drawer = false;
    state.playbackReturn = 'network';
    state.screen = 'playback'; state.labScreen = 'playback'; state.sheet = null; state.toast = null;
    syncURL(); render();
  }

  function exitPlayback() {
    const item = state.playQueue[state.playIndex];
    if (item && item.id) {
      const v = state.videos.find(x => x.id === item.id);
      if (v) {
        v.progress = state.seek;
        v.left = state.seek >= 0.985 ? '' : fmtSec(v.secs * (1 - state.seek)) + ' left';
        if (state.seek >= 0.985) v.completed = true;
      }
    }
    state.screen = state.playbackReturn || 'folder';
    state.labScreen = state.screen;
    state.chrome = true; state.drawer = false;
    syncURL(); render();
  }

  function toggleFav(id) {
    const all = [...state.recentStreams, ...state.favourites];
    const st = all.find(x => x.id === id) || all.find(x => x.url === id);
    if (!st) return;
    const isFav = state.favourites.some(x => x.url === st.url);
    if (isFav) {
      state.favourites = state.favourites.filter(x => x.url !== st.url);
      state.recentStreams = state.recentStreams.map(x => x.url === st.url ? { ...x, fav: false } : x);
    } else {
      state.favourites = [...state.favourites, { ...st, fav: true }];
      state.recentStreams = state.recentStreams.map(x => x.url === st.url ? { ...x, fav: true } : x);
    }
    render();
  }

  document.addEventListener('click', ev => {
    const $ = sel => ev.target.closest(sel);
    // Lab controls
    const labSet = $('[data-lab]');
    if (labSet) {
      state[labSet.dataset.lab] = labSet.dataset.value;
      if (labSet.dataset.lab === 'palette') state.settings.palette = state.palette;
      syncURL(); render(); return;
    }
    const labScreen = $('.studio-screens [data-screen]');
    if (labScreen) { setLabScreen(labScreen.dataset.screen); return; }

    // Sheets close
    const closeSheet = $('[data-close-sheet]');
    if (closeSheet) { state.sheet = null; render(); return; }

    // Tabs
    const tab = $('[data-tab]');
    if (tab) {
      state.sheet = null; state.toast = null;
      const t = tab.dataset.tab;
      state.folder = null;
      if (t === 'home') { state.screen = 'home'; state.labScreen = 'home'; }
      else if (t === 'network') { state.screen = 'network'; state.labScreen = 'network'; }
      else { state.screen = 'settings'; state.labScreen = 'settings'; }
      syncURL(); render(); return;
    }

    // In-app navigation
    const nav = $('[data-nav]');
    if (nav) {
      const n = nav.dataset.nav;
      state.sheet = null; state.toast = null;
      if (n === 'search') {
        state.searchReturn = { screen: state.screen === 'folder' ? 'folder' : 'home', folder: state.folder };
        state.screen = 'search'; state.labScreen = 'search'; state.query = '';
      } else {
        state.screen = n; state.labScreen = n;
      }
      syncURL(); render(); return;
    }

    // Lab sheet shortcuts
    const folderMenu = $('[data-folder-menu]');
    if (folderMenu) { openFolderMenu(folderMenu.dataset.folderMenu); return; }

    const videoMenu = $('[data-video-menu]');
    if (videoMenu) { openVideoMenu(videoMenu.dataset.videoMenu); return; }

    // Open folder (ignores click immediately after a long-press menu open)
    const openF = $('[data-open-folder]');
    if (openF) {
      if (Date.now() < suppressClickUntil) { suppressClickUntil = 0; return; }
      openFolder(openF.dataset.openFolder); return;
    }

    // Play/download
    const playV = $('[data-play-video]');
    if (playV) { playVideo(playV.dataset.playVideo, playV.dataset.startOver === '1'); return; }

    const details = $('[data-video-details]');
    if (details) { state.sheet = { kind: 'videoDetails', id: details.dataset.videoDetails }; render(); return; }

    const share = $('[data-share-video]');
    if (share) {
      const v = state.videos.find(x => x.id === share.dataset.shareVideo);
      state.sheet = null;
      showToast(`Share sheet · ${v ? v.title : 'Video'} (preview)`);
      render(); return;
    }

    const renameV = $('[data-rename-video]');
    if (renameV) { state.sheet = { kind: 'renameVideo', id: renameV.dataset.renameVideo }; render(); return; }
    const confirmRename = $('[data-confirm-rename]');
    if (confirmRename) {
      const v = state.videos.find(x => x.id === confirmRename.dataset.confirmRename);
      const input = document.getElementById('renameInput');
      const name = input ? input.value.trim() : '';
      if (!v) return;
      if (!name) { showToast('Name cannot be empty'); render(); return; }
      v.title = name;
      state.sheet = null;
      showToast(`Renamed to ${name}`);
      render(); return;
    }
    const hideV = $('[data-hide-video-folder]');
    if (hideV) {
      const v = state.videos.find(x => x.id === hideV.dataset.hideVideoFolder);
      if (!v) return;
      const idx = state.folders.findIndex(f => f.id === v.folder);
      if (idx >= 0) {
        const prev = { folders: clone(state.folders), hidden: clone(state.hidden), toast: state.toast };
        const [f] = state.folders.splice(idx, 1);
        state.hidden = [...state.hidden, f];
        state.undoHide = prev;
        state.sheet = null;
        if (state.screen === 'folder' && state.folder === f.id) { state.folder = null; state.screen = 'home'; state.labScreen = 'home'; }
        showToast(`"${f.name}" hidden`, true);
        syncURL(); render();
      }
      return;
    }
    const delV = $('[data-delete-video]');
    if (delV) { state.sheet = { kind: 'deleteVideo', id: delV.dataset.deleteVideo }; render(); return; }
    const confirmDel = $('[data-confirm-delete]');
    if (confirmDel) {
      const id = confirmDel.dataset.confirmDelete;
      const v = state.videos.find(x => x.id === id);
      if (v) {
        state.videos = state.videos.filter(x => x.id !== id);
        state.playQueue = state.playQueue.filter(x => x.id !== id);
        const folder = state.folders.find(f => f.id === v.folder);
        if (folder) {
          const remaining = state.videos.filter(x => x.folder === folder.id);
          folder.count = remaining.length;
          const totalBytes = remaining.reduce((s, x) => s + (x.bytes || 0), 0);
          folder.size = formatBytes(totalBytes);
          if (remaining.length === 0) state.folders = state.folders.filter(f => f.id !== folder.id);
        }
        state.recentStreams = state.recentStreams;
        state.sheet = null;
        showToast(`Deleted ${v.title}`);
        if (state.screen === 'folder' && state.folder === v.folder && !state.folders.some(f => f.id === v.folder)) {
          state.folder = null; state.screen = 'home'; state.labScreen = 'home';
        }
        syncURL(); render();
      }
      return;
    }

    const sortOpt = $('[data-sort-option]');
    if (sortOpt) { state.sort = sortOpt.dataset.sortOption; state.sheet = null; render(); return; }

    const hideF = $('[data-hide-folder]');
    if (hideF) {
      const id = hideF.dataset.hideFolder;
      const idx = state.folders.findIndex(f => f.id === id);
      if (idx >= 0) {
        const prev = { folders: clone(state.folders), hidden: clone(state.hidden), toast: state.toast };
        const [f] = state.folders.splice(idx, 1);
        state.hidden = [...state.hidden, f];
        state.undoHide = prev;
        state.sheet = null;
        showToast(`"${f.name}" hidden`, true);
        render();
      }
      return;
    }

    const unhide = $('[data-unhide-folder]');
    if (unhide) {
      const id = unhide.dataset.unhideFolder;
      const idx = state.hidden.findIndex(f => f.id === id);
      if (idx >= 0) {
        const [f] = state.hidden.splice(idx, 1);
        state.folders = [...state.folders, f];
        showToast(`"${f.name}" visible again`);
        render();
      }
      return;
    }

    const chip = $('[data-search-chip]');
    if (chip) {
      state.query = chip.dataset.searchChip || '';
      state.screen = 'search';
      render();
      const inp = document.getElementById('searchInput');
      if (inp) { inp.focus(); inp.setSelectionRange(inp.value.length, inp.value.length); }
      return;
    }

    const fav = $('[data-toggle-fav]');
    if (fav) { toggleFav(fav.dataset.toggleFav); return; }
    const rem = $('[data-remove-stream]');
    if (rem) {
      const id = rem.dataset.removeStream;
      state.recentStreams = state.recentStreams.filter(x => x.id !== id);
      render(); return;
    }
    const playStream = $('[data-play-stream]');
    if (playStream) {
      const id = playStream.dataset.playStream;
      const st = state.recentStreams.find(x => x.id === id) || state.favourites.find(x => x.id === id);
      if (st) playStreamUrl(st.url, st.title);
      return;
    }
    const openPro = $('[data-open-pro]');
    if (openPro) { state.sheet = { kind: 'pro' }; render(); return; }
    const confirmClear = $('[data-confirm-clear-history]');
    if (confirmClear) {
      state.videos.forEach(v => { v.progress = 0; v.left = null; v.completed = false; });
      state.sheet = null; showToast('Playback history cleared'); render(); return;
    }

    const setTheme = $('[data-set-theme]');
    if (setTheme) { state.theme = setTheme.dataset.setTheme; syncURL(); render(); return; }
    const setPalette = $('[data-set-palette]');
    if (setPalette) {
      state.palette = setPalette.dataset.setPalette;
      state.settings.palette = state.palette;
      syncURL(); render(); return;
    }

    const toggleSetting = $('[data-toggle-setting]');
    if (toggleSetting) {
      const key = toggleSetting.dataset.toggleSetting;
      state.settings[key] = !state.settings[key];
      render(); return;
    }

    // Playback seek
    const seek = $('[data-seek]');
    if (seek) {
      const r = seek.getBoundingClientRect();
      state.seek = Math.min(1, Math.max(0, (ev.clientX - r.left) / r.width));
      render(); return;
    }

    // Generic actions
    const act = $('[data-action]');
    if (act) {
      const a = act.dataset.action;
      if (a === 'noop') return;
      if (a === 'folder-back') { state.folder = null; state.screen = 'home'; state.labScreen = 'home'; state.sheet = null; syncURL(); render(); return; }
      if (a === 'search-back') {
        state.sheet = null;
        state.screen = state.searchReturn?.screen || 'home';
        state.folder = state.searchReturn?.folder || null;
        state.labScreen = state.screen;
        syncURL(); render(); return;
      }
      if (a === 'back-to-settings') { state.screen = 'settings'; state.labScreen = 'settings'; state.sheet = null; syncURL(); render(); return; }
      if (a === 'clear-search') { state.query = ''; render(); return; }
      if (a === 'open-sort') { openSort(); return; }
      if (a === 'toggle-view') { state.view = state.view === 'grid' ? 'list' : 'grid'; syncURL(); render(); return; }
      if (a === 'refresh-library') { state.lastRefreshed = 'just now'; showToast('Library refreshed'); render(); return; }
      if (a === 'open-clear-history') { state.sheet = { kind: 'clearHistory' }; render(); return; }
      if (a === 'confirm-clear-history') {
        state.videos.forEach(v => { v.progress = 0; v.left = null; v.completed = false; });
        state.sheet = null; showToast('Playback history cleared'); render(); return;
      }
      if (a === 'unhide-all') {
        if (state.hidden.length) {
          state.folders = [...state.folders, ...state.hidden];
          state.hidden = [];
          showToast('All folders visible again'); render();
        }
        return;
      }
      if (a === 'undo-hide') {
        if (state.undoHide) {
          const u = state.undoHide;
          state.folders = u.folders; state.hidden = u.hidden;
          state.undoHide = null; state.toast = null;
          render();
        }
        return;
      }
      if (a === 'paste-url') {
        state.urlInput = D.clipboardSample; state.urlError = null;
        showToast('Pasted from clipboard'); render(); return;
      }
      if (a === 'clear-url') { state.urlInput = ''; state.urlError = null; render(); return; }
      if (a === 'play-url') {
        const url = (state.urlInput || '').trim();
        if (!url) { state.urlError = 'Enter a stream URL to play.'; render(); return; }
        if (!/^(https?|rtsp):\/\/[^\s]+$/i.test(url)) { state.urlError = 'Enter a valid http(s) or rtsp URL.'; render(); return; }
        state.urlError = null;
        playStreamUrl(url);
        return;
      }
      if (a === 'clear-recents') { state.recentStreams = []; render(); return; }
      if (a === 'open-legal') { state.sheet = { kind: 'legal' }; render(); return; }
      if (a === 'exit-playback') { exitPlayback(); return; }
      if (a === 'toggle-chrome') { state.chrome = !state.chrome; state.drawer = false; render(); return; }
      if (a === 'toggle-play') { state.playing = !state.playing; render(); return; }
      if (a === 'toggle-drawer') { state.drawer = !state.drawer; render(); return; }
      if (a === 'next') { if (state.playQueue.length > 1) state.playIndex = (state.playIndex + 1) % state.playQueue.length; state.playing = true; render(); return; }
      if (a === 'prev') { if (state.playQueue.length > 1) state.playIndex = (state.playIndex - 1 + state.playQueue.length) % state.playQueue.length; state.playing = true; render(); return; }
      if (a === 'rew') { state.seek = Math.max(0, state.seek - 0.06); render(); return; }
      if (a === 'fwd') { state.seek = Math.min(1, state.seek + 0.06); render(); return; }
    }
  });

  // Live inputs (no re-render while typing)
  document.addEventListener('input', ev => {
    if (ev.target && ev.target.id === 'streamInput') {
      state.urlInput = ev.target.value;
      if (state.urlError) {
        state.urlError = null;
        const hint = document.getElementById('urlHint');
        if (hint) { hint.textContent = 'Paste a link copied from another app, or type a video / HLS / DASH / RTSP URL.'; hint.classList.remove('error'); }
      }
      return;
    }
    if (ev.target && ev.target.id === 'searchInput') {
      state.query = ev.target.value;
      render();
      const inp = document.getElementById('searchInput');
      if (inp) { inp.focus(); inp.setSelectionRange(inp.value.length, inp.value.length); }
    }
  });

  // Long-press opens the same folder context menu as the three-dot button.
  let lpTimer = null, lpTarget = null, lpStart = null, suppressClickUntil = 0;
  document.addEventListener('pointerdown', ev => {
    const t = ev.target.closest('[data-open-folder]');
    if (!t || (ev.pointerType === 'mouse' && ev.button !== 0)) return;
    lpTarget = t;
    lpStart = { x: ev.clientX, y: ev.clientY };
    if (lpTimer) clearTimeout(lpTimer);
    lpTimer = setTimeout(() => {
      if (!lpTarget) return;
      const id = lpTarget.dataset.openFolder;
      lpTarget = null;
      suppressClickUntil = Date.now() + 900;
      if (id) openFolderMenu(id);
    }, 550);
  });
  const cancelLp = () => { if (lpTimer) clearTimeout(lpTimer); lpTarget = null; };
  document.addEventListener('pointermove', ev => {
    if (lpTarget && lpStart && (Math.abs(ev.clientX - lpStart.x) > 8 || Math.abs(ev.clientY - lpStart.y) > 8)) cancelLp();
  });
  document.addEventListener('pointerup', cancelLp);
  document.addEventListener('pointercancel', cancelLp);
  document.addEventListener('contextmenu', ev => {
    const t = ev.target.closest('[data-open-folder]');
    if (t) { ev.preventDefault(); openFolderMenu(t.dataset.openFolder); }
  });

  document.addEventListener('keydown', ev => {
    if ((ev.key === 'Enter' || ev.key === ' ') && ev.target.matches && ev.target.matches('[role="button"][data-open-folder]')) {
      ev.preventDefault(); ev.target.click();
    }
  });

  window.addEventListener('resize', () => { fitLayout(); });

  let centeredOnce = false;
  function centerActiveLab() {
    if (centeredOnce) return;
    document.querySelectorAll('.studio-controls, .studio-screens').forEach(wrap => {
      const act = wrap.querySelector('.on');
      if (wrap && act && window.innerWidth <= 760) {
        wrap.scrollLeft = Math.max(0, act.offsetLeft - (wrap.clientWidth - act.offsetWidth) / 2);
      }
    });
    centeredOnce = true;
  }
  function boot() {
    document.body.insertAdjacentHTML('afterbegin', window.SPIconSprite);
    render();
    requestAnimationFrame(centerActiveLab);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();

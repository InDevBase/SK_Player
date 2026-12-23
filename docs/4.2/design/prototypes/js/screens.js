/* SK Player 4.2 — locked B2 design lab screens: Home, Folder, Search, Playback, sheets. */
(function () {
  const D = window.SKData, ic = window.icon;
  const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const vids = n => `${n} video${n === 1 ? '' : 's'}`;
  const fmtSec = sec => {
    sec = Math.max(0, Math.round(sec));
    const h = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60), s = sec % 60;
    return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}` : `${m}:${String(s).padStart(2, '0')}`;
  };
  const statusbar = () => `<div class="statusbar"><span>21:07</span><span class="sb-right"><span>5G</span><span>▮▮▮</span><span class="sb-battery" aria-label="Battery 84%"></span></span></div>`;
  const iconbtn = (name, label, attrs = '', cls = '') =>
    `<button class="iconbtn ${cls}" ${attrs} aria-label="${esc(label)}">${ic(name)}</button>`;

  const TABS = [['home', 'home', 'Home'], ['network', 'globe', 'Network'], ['settings', 'settings', 'Settings']];
  function tabbar(active) {
    return `<nav class="tabbar" aria-label="Main navigation">${TABS.map(([id, icn, label]) =>
      `<button class="tab ${active === id ? 'on' : ''}" data-tab="${id}">${ic(icn)}<span>${label}</span></button>`).join('')}</nav>`;
  }
  function rail(active) {
    return `<nav class="rail" aria-label="Main navigation">
      <div class="rail-brand"><span class="brandmark">SK</span><span>4.2</span></div>
      ${TABS.map(([id, icn, label]) =>
        `<button class="rail-btn ${active === id ? 'on' : ''}" data-tab="${id}">${ic(icn)}<span>${label}</span></button>`).join('')}
    </nav>`;
  }
  function topbar(o) {
    return `<header class="topbar">
      ${o.back ? iconbtn('back', o.backLabel || 'Back', `data-action="${o.back}"`) : (o.brand ? `<span class="brandmark" aria-hidden="true">SK</span>` : '')}
      <div class="grow"><h1>${esc(o.title)}</h1>${o.sub ? `<span class="sub">${esc(o.sub)}</span>` : ''}</div>
      ${(o.actions || []).join('')}
    </header>`;
  }
  function shell(s, active, top, scroll, extra = '') {
    return `${statusbar()}<div class="appframe">${rail(active)}<div class="maincol">${top}${scroll}${extra}${tabbar(active)}</div></div>${sheetHTML(s)}${toastHTML(s)}`;
  }
  const toastHTML = s => s.toast ? `<div class="snackbar" role="status"><span>${esc(s.toast.text)}</span>${s.toast.undo ? `<button data-action="undo-hide">Undo</button>` : ''}</div>` : '';

  // ── Data helpers ──────────────────────────────────────────────
  function sortKeyVideos(videos) {
    const arr = [...videos];
    switch (window.SK?.sort || 'Newest first') {
      case 'Oldest first': arr.sort((a, b) => a.added - b.added); break;
      case 'Name A–Z': arr.sort((a, b) => a.title.localeCompare(b.title)); break;
      case 'Largest first': arr.sort((a, b) => b.bytes - a.bytes); break;
      case 'Longest first': arr.sort((a, b) => b.secs - a.secs); break;
      default: arr.sort((a, b) => b.added - a.added);
    }
    return arr;
  }
  function folderStats(s, folder) {
    const vids = s.videos.filter(v => v.folder === folder.id);
    return {
      count: folder.count,
      size: folder.size,
      newest: vids.reduce((m, v) => Math.max(m, v.added || 0), 0),
      oldest: vids.reduce((m, v) => m === 0 ? (v.added || 0) : Math.min(m, v.added || 0), 0),
      bytes: vids.reduce((sum, v) => sum + (v.bytes || 0), 0),
      secs: vids.reduce((sum, v) => sum + (v.secs || 0), 0),
    };
  }
  function sortedFolders(s) {
    const arr = s.folders.map(f => ({ f, st: folderStats(s, f) }));
    switch (s.sort) {
      case 'Oldest first': arr.sort((a, b) => a.st.oldest - b.st.oldest); break;
      case 'Name A–Z': arr.sort((a, b) => a.f.name.localeCompare(b.f.name)); break;
      case 'Largest first': arr.sort((a, b) => b.st.bytes - a.st.bytes); break;
      case 'Longest first': arr.sort((a, b) => b.st.secs - a.st.secs); break;
      default: arr.sort((a, b) => b.st.newest - a.st.newest);
    }
    return arr.map(x => x.f);
  }
  function folderById(s, id) { return s.folders.find(f => f.id === id) || s.hidden.find(f => f.id === id); }
  function videoById(s, id) { return s.videos.find(v => v.id === id); }
  function metaText(v, showFolder) {
    const parts = [];
    if (v.res) parts.push(v.res);
    if (v.subs) parts.push(`CC ${v.subs}`);
    if (v.size) parts.push(v.size);
    if (showFolder) parts.push(v.folderName);
    return parts.join(' · ') || 'Video';
  }
  function progressOf(v) { return v.progress > 0 ? Math.min(1, v.progress) : 0; }
  function remainingText(v) {
    if (v.completed || v.progress >= 1) return 'Watched';
    if (v.left) return v.left;
    if (v.progress > 0) return fmtSec(v.secs * (1 - v.progress)) + ' left';
    return '';
  }

  // ── Shared media row ─────────────────────────────────────────
  function videoRowHTML(s, v, showFolder = false) {
    const pct = Math.round(progressOf(v) * 100);
    const remaining = remainingText(v);
    const completed = v.completed || v.progress >= 1;
    return `<div class="vrow" data-video-row="${v.id}">
      <button class="vrow-open" data-play-video="${v.id}" data-start-over="${completed ? 1 : 0}" aria-label="${completed ? 'Replay' : (v.progress > 0 ? 'Resume' : 'Play')} ${esc(v.title)}">
        <span class="vrow-thumb"><img src="${v.thumb}" alt=""><span class="vrow-play" aria-hidden="true">${ic('play')}</span><span class="art-tag">${v.dur}</span></span>
        <span class="vrow-meta">
          <span class="vrow-title-row"><span class="vrow-title">${esc(v.title)}</span>${v.isNew && !completed ? '<span class="pill new">NEW</span>' : ''}</span>
          <span class="vrow-sub">${esc(metaText(v, showFolder)).replace(/CC ([^·]+)/g, '<span class="b2-subs">CC $1</span>')}</span>
          ${pct > 0 ? `<span class="vprogress"><span class="progress"><i style="width:${pct}%"></i></span>${completed ? `<span class="watched">${ic('check', 'ic-sm')}Watched</span>` : `<span>${esc(remaining)}</span>`}</span>` : ''}
        </span>
      </button>
      ${iconbtn('more', 'Video options', `data-video-menu="${v.id}"`, 'vrow-more')}
    </div>`;
  }

  // ── Home: folders only ───────────────────────────────────────
  function home(s) {
    const folders = sortedFolders(s);
    const gridCls = s.view === 'grid' ? 'folder-grid' : 'folder-grid list-view';
    const folderItems = folders.map(f => {
      const st = folderStats(s, f);
      if (s.view === 'grid') {
        return `<div class="folder-card-wrap">
          <button class="folder-card" data-open-folder="${f.id}" data-longpress-folder="${f.id}" aria-label="Open ${esc(f.name)}, ${f.count} videos">
            <span class="folder-card-art"><img src="${f.cover}" alt=""><span class="folder-count-pill">${f.count}</span></span>
            <span class="folder-card-name">${esc(f.name)}</span>
            <span class="folder-card-meta">${vids(f.count)} · ${f.size}</span>
          </button>
          ${iconbtn('more', `Folder options for ${f.name}`, `data-folder-menu="${f.id}"`, 'folder-menu-btn')}
        </div>`;
      }
      return `<div class="folder-row-wrap">
        <button class="folder-row" data-open-folder="${f.id}" data-longpress-folder="${f.id}" aria-label="Open ${esc(f.name)}, ${f.count} videos">
          <span class="folder-art"><img src="${f.cover}" alt=""></span>
          <span class="folder-row-text"><span class="folder-row-name">${esc(f.name)}</span><span class="folder-row-meta">${vids(f.count)} · ${f.size}</span></span>
        </button>
        ${iconbtn('more', `Folder options for ${f.name}`, `data-folder-menu="${f.id}"`, 'folder-menu-btn')}
      </div>`;
    }).join('');
    const top = topbar({
      title: 'SK Player', sub: `${folders.length} folders · sorted by ${s.sort}`, brand: true,
      actions: [
        iconbtn('search', 'Search videos', 'data-nav="search"'),
        iconbtn('sort', `Sort folders: ${s.sort}`, 'data-open-sort data-action="open-sort"'),
        iconbtn(s.view === 'grid' ? 'list' : 'grid', s.view === 'grid' ? 'Switch to list view' : 'Switch to grid view', 'data-action="toggle-view"'),
      ],
    });
    const scroll = `<div class="scroll"><div class="home-scroll scroll-pad">
      ${folders.length ? `<div class="${gridCls}">${folderItems}</div>` : `<div class="empty"><div class="big-ic">${ic('folder')}</div><h3>No folders visible</h3><p>Your video folders will appear here.</p></div>`}
    </div></div>`;
    return shell(s, 'home', top, scroll);
  }

  // ── Folder videos ─────────────────────────────────────────────
  function folder(s) {
    const f = folderById(s, s.folder) || s.folders[0];
    if (!f) return home(s);
    const videos = sortKeyVideos(s.videos.filter(v => v.folder === f.id));
    const top = topbar({
      title: f.name, sub: `${vids(f.count)} · ${f.size}`,
      back: 'folder-back', backLabel: 'Back to folders',
      actions: [
        iconbtn('sort', `Sort videos: ${s.sort}`, 'data-open-sort data-action="open-sort"'),
        iconbtn('search', 'Search videos', 'data-nav="search"'),
      ],
    });
    const scroll = `<div class="list-head"><span class="count">Sort: ${esc(s.sort)}</span></div>
      <div class="scroll"><div class="video-list">${videos.length ? videos.map(v => videoRowHTML(s, v)).join('') : `<div class="empty"><div class="big-ic">${ic('folder')}</div><h3>This folder is empty</h3><p>Its videos were moved or deleted.</p><button class="btn ghost small" data-action="folder-back">Back to folders</button></div>`}</div></div>`;
    return shell(s, 'home', top, scroll);
  }

  // ── Search ───────────────────────────────────────────────────
  function search(s) {
    const q = (s.query || '').trim().toLowerCase();
    const chips = [...new Set(s.folders.map(f => f.name))].slice(0, 4);
    const results = q ? sortKeyVideos(s.videos.filter(v => (v.title + ' ' + v.folderName + ' ' + v.res + ' ' + (v.subs || '')).toLowerCase().includes(q))) : [];
    let body;
    if (!q) {
      body = `<div class="search-empty"><div class="big-ic">${ic('search')}</div><h3>Search your library</h3><p>Video titles, folders, resolution or subtitles — all offline.</p></div>`;
    } else if (!results.length) {
      body = `<div class="search-empty"><div class="big-ic">${ic('search')}</div><h3>No matches</h3><p>Nothing found for “${esc(s.query.trim())}”.</p><button class="btn ghost small" data-search-chip="">Clear search</button></div>`;
    } else {
      body = `<div class="search-hint">${results.length} result${results.length === 1 ? '' : 's'} · “${esc(s.query.trim())}”</div>
        <div class="video-list">${results.map(v => videoRowHTML(s, v, true)).join('')}</div>`;
    }
    const top = `<header class="topbar">
      ${iconbtn('back', 'Back', 'data-action="search-back"')}
      <div class="field grow">${ic('search', 'ic-sm')}
        <input id="searchInput" type="search" placeholder="Search videos, folders…" value="${esc(s.query || '')}" aria-label="Search videos" autocomplete="off">
        ${s.query ? iconbtn('close', 'Clear search', 'data-action="clear-search"') : ''}
      </div>
    </header>`;
    const scroll = `<div class="scroll"><div class="search-body">
      ${chips.length ? `<div class="chips">${chips.map(c => `<button class="chip" data-search-chip="${esc(c)}">${esc(c)}</button>`).join('')}</div>` : ''}
      ${body}
    </div></div>`;
    return shell(s, 'home', top, scroll);
  }

  // ── Sheets: folder menu, video menu, sort, details, history, Pro ──
  function sheetHeader(title, closeLabel = 'Close') {
    return `<div class="sheet-head"><span class="handle"></span></div>
      <div class="sheet-head"><span class="sheet-title">${esc(title)}</span>${iconbtn('close', closeLabel, 'data-close-sheet')}</div>`;
  }
  function sheetHTML(s) {
    const sh = s.sheet;
    if (!sh) return '';
    let inner = '';
    if (sh.kind === 'folder') {
      const f = folderById(s, sh.id);
      if (!f) return '';
      inner = `${sheetHeader('Folder options')}
        <div class="mi-header">
          <div class="mi-art"><img class="art-img" src="${f.cover}" alt=""></div>
          <div><strong>${esc(f.name)}</strong><span>${vids(f.count)} · ${f.size}</span></div>
        </div>
        <button class="menu-item" data-open-folder="${f.id}"><span class="mi-icon">${ic('folder')}</span><span>Open folder</span></button>
        <button class="menu-item" data-hide-folder="${f.id}"><span class="mi-icon">${ic('hide')}</span><span>Hide folder<span class="mi-sub">Remove from Home · restore in Settings → Hidden folders</span></span></button>`;
    } else if (sh.kind === 'video') {
      const v = videoById(s, sh.id);
      if (!v) return '';
      const completed = v.completed || v.progress >= 1;
      const hasResume = v.progress > 0 && !completed;
      const primary = completed ? 'Replay' : (hasResume ? 'Resume' : 'Play');
      inner = `${sheetHeader('Video options')}
        <div class="mi-header">
          <div class="mi-art"><img class="art-img" src="${v.thumb}" alt=""></div>
          <div><strong>${esc(v.title)}</strong><span>${esc(metaText(v, true))}</span></div>
        </div>
        <button class="menu-item" data-play-video="${v.id}" data-start-over="${completed ? 1 : 0}"><span class="mi-icon">${ic('play')}</span><span>${primary}${hasResume ? `<span class="mi-sub">${esc(remainingText(v))}</span>` : ''}</span></button>
        ${hasResume ? `<button class="menu-item" data-play-video="${v.id}" data-start-over="1"><span class="mi-icon">${ic('refresh')}</span><span>Play from beginning<span class="mi-sub">Clear saved position</span></span></button>` : ''}
        <button class="menu-item" data-video-details="${v.id}"><span class="mi-icon">${ic('info')}</span><span>Video details<span class="mi-sub">Resolution, subtitles, duration, size, path</span></span></button>
        <button class="menu-item" data-share-video="${v.id}"><span class="mi-icon">${ic('share')}</span><span>Share</span></button>
        <button class="menu-item" data-rename-video="${v.id}"><span class="mi-icon">${ic('edit')}</span><span>Rename<span class="mi-sub">Change the file name in MediaStore</span></span></button>
        <button class="menu-item" data-hide-video-folder="${v.id}"><span class="mi-icon">${ic('hide')}</span><span>Hide folder<span class="mi-sub">Hide ${esc(v.folderName)} from Home · restore in Settings</span></span></button>
        <button class="menu-item danger" data-delete-video="${v.id}"><span class="mi-icon">${ic('trash')}</span><span>Delete<span class="mi-sub">Permanently delete this video · confirmation required</span></span></button>`;
    } else if (sh.kind === 'sort') {
      inner = `${sheetHeader('Sort folders & videos')}
        <div class="sel-label">Global sort</div>
        ${D.sortOptions.map(o => `<button class="menu-item" data-sort-option="${esc(o)}"><span class="mi-icon">${ic('sort')}</span><span>${esc(o)}</span>${s.sort === o ? `<span class="mi-check">${ic('check', 'ic-sm')}</span>` : ''}</button>`).join('')}`;
    } else if (sh.kind === 'videoDetails') {
      const v = videoById(s, sh.id);
      if (!v) return '';
      inner = `${sheetHeader('Video details')}
        <div class="mi-header">
          <div class="mi-art"><img class="art-img" src="${v.thumb}" alt=""></div>
          <div><strong>${esc(v.title)}</strong><span>${esc(metaText(v, true))}</span></div>
        </div>
        <div class="set-card" style="margin:4px 0 8px">
          <div class="set-row"><span class="set-copy"><span class="set-name">Folder</span><span class="set-desc">${esc(v.folderName)}</span></span></div>
          <div class="set-row"><span class="set-copy"><span class="set-name">Resolution</span><span class="set-desc">${esc(v.res)}</span></span></div>
          <div class="set-row"><span class="set-copy"><span class="set-name">Subtitles</span><span class="set-desc">${v.subs ? 'CC ' + esc(v.subs) : 'None detected'}</span></span></div>
          <div class="set-row"><span class="set-copy"><span class="set-name">Duration</span><span class="set-desc">${esc(v.dur)}</span></span></div>
          <div class="set-row"><span class="set-copy"><span class="set-name">File size</span><span class="set-desc">${esc(v.size)}</span></span></div>
          <div class="set-row"><span class="set-copy"><span class="set-name">Added</span><span class="set-desc">${esc(v.when)}</span></span></div>
        </div>
        <button class="btn ghost" style="width:100%" data-close-sheet>Close</button>`;
    } else if (sh.kind === 'renameVideo') {
      const v = videoById(s, sh.id);
      if (!v) return '';
      inner = `${sheetHeader('Rename video')}
        <div class="mi-header">
          <div class="mi-art"><img class="art-img" src="${v.thumb}" alt=""></div>
          <div><strong>${esc(v.title)}</strong><span>${esc(metaText(v, true))}</span></div>
        </div>
        <label class="url-label" for="renameInput" style="margin-top:6px">File name</label>
        <div class="field">${ic('edit', 'ic-sm')}<input id="renameInput" type="text" value="${esc(v.title)}" aria-label="New file name" autocomplete="off"></div>
        <div style="display:flex;gap:8px;margin-top:12px"><button class="btn ghost" style="flex:1" data-close-sheet>Cancel</button><button class="btn primary" style="flex:1" data-confirm-rename="${v.id}">Rename</button></div>`;
    } else if (sh.kind === 'deleteVideo') {
      const v = videoById(s, sh.id);
      if (!v) return '';
      inner = `${sheetHeader('Delete video?')}
        <div class="mi-header">
          <div class="mi-art"><img class="art-img" src="${v.thumb}" alt=""></div>
          <div><strong>${esc(v.title)}</strong><span>${esc(metaText(v, true))}</span></div>
        </div>
        <p style="font-size:12.5px;color:var(--text-2);line-height:1.5;margin:4px 4px 14px">This permanently deletes this video and its subtitles from this device. This cannot be undone.</p>
        <div style="display:flex;gap:8px"><button class="btn ghost" style="flex:1" data-close-sheet>Cancel</button><button class="btn danger" style="flex:1;background:var(--danger);color:#fff;border-color:transparent" data-confirm-delete="${v.id}">Delete</button></div>`;
    } else if (sh.kind === 'clearHistory') {
      inner = `${sheetHeader('Clear playback history?')}
        <p style="font-size:12.5px;color:var(--text-2);line-height:1.5;margin:4px 4px 14px">Resume positions and watched marks are removed from this device. Your video files are not touched.</p>
        <div style="display:flex;gap:8px"><button class="btn ghost" style="flex:1" data-close-sheet>Cancel</button><button class="btn primary" style="flex:1" data-confirm-clear-history>Clear history</button></div>`;
    } else if (sh.kind === 'pro') {
      inner = `${sheetHeader('SK StreamBoost Pro', 'Close StreamBoost Pro')}
        <div class="boost-row" style="padding:4px 4px 8px">
          <span class="set-ico">${ic('shield')}</span>
          <span class="boost-copy"><span class="boost-title">Advanced streaming for difficult networks</span><span class="boost-sub">Standard streaming stays efficient and unchanged. StreamBoost Pro adds optional extended buffering and disk caching.</span></span>
        </div>
        <ul class="boost-bullets">
          <li><strong>Extended buffering</strong> — larger forward window for unstable connections; adaptive to network conditions.</li>
          <li><strong>Disk cache</strong> — bounded local cache for reconnects and short seek-backs; cleared by storage rules.</li>
          <li><strong>Existing premium entitlement</strong> — included when the app already has an active Premium entitlement; no separate account, subscription or payment flow is added.</li>
          <li><strong>Resource protection</strong> — stops buffering when playback stops and pauses cache work; respects battery saver, metered networks and free storage.</li>
          <li><strong>No artificial throttling</strong> — free streaming is never degraded; StreamBoost remains optional.</li>
        </ul>
        <p class="boost-fine">Pricing, buffer limits and cache budgets are not finalised. They will be chosen from benchmarks, not estimates. StreamBoost improves resilience and reconnection; it cannot guarantee zero buffering on every network.</p>
        <button class="btn primary" style="width:100%;margin-top:12px" data-close-sheet>Got it</button>`;
    } else if (sh.kind === 'legal') {
      inner = `${sheetHeader('Privacy, terms & licences')}
        <p style="font-size:12.5px;color:var(--text-2);line-height:1.55;margin:4px 4px 10px">SK Player 4.2 is an offline local video player with no account, no analytics and no tracking. Network streaming only connects to links you enter. Hidden folders are hidden from the library only — they are not encrypted.</p>
        <button class="btn primary" style="width:100%" data-close-sheet>Close</button>`;
    }
    return `<div class="scrim" data-close-sheet></div><div class="sheet" role="dialog" aria-label="${esc(sh.kind)}">${inner}</div>`;
  }

  // ── Approved playback interface (preserved) ───────────────────
  function playback(s) {
    const queue = s.playQueue && s.playQueue.length ? s.playQueue : [{ title: 'Monsoon Letters', thumb: 'assets/thumbs/monsoon-letters.jpg', secs: 2538, dur: '42:18', res: '1080p', subs: 'EN', folderName: 'Movies' }];
    const v = queue[(s.playIndex || 0) % queue.length];
    const total = v.secs || 2538;
    const pct = Math.max(0, Math.min(1, s.seek !== undefined ? s.seek : 0.44));
    const pos = total * pct;
    const times = pct >= 0.5 ? `${fmtSec(total - pos)} left` : v.dur || fmtSec(total);
    const tabs = s.drawer ? `<div class="ptabs" role="menu" aria-label="Player menu">
      ${[['Play', 'Play from beginning'], ['Display', 'Aspect · Fit'], ['Audio', 'Stereo · Default'], ['Subtitle', 'English · Off'], ['Tools', 'Equalizer · Sleep'], ['Help', 'Shortcuts · About']].map(([a, b]) => `<div class="mrow">${a}<span>${b}</span></div>`).join('')}
    </div>` : '';
    return `<div class="player ${s.chrome === false ? 'chrome-hidden' : ''}" data-screen="playback">
      <div class="video" data-action="toggle-chrome" aria-label="Video surface">
        <div class="video-frame">
          <img src="${v.thumb}" alt="">
          <div class="vf-plane"></div>
          <div class="vf-caption"><small>${esc(v.folderName || 'Network')} · ${esc(v.res || 'Stream')}</small><strong>${esc(v.title)}</strong></div>
        </div>
      </div>
      <div class="topband">
        ${iconbtn('back', 'Back', 'data-action="exit-playback"', 'pbtn back')}
        <div class="ptitle">${esc(v.title)}</div>
        ${iconbtn('playlist', 'Playlist', 'data-action="noop"', 'pbtn')}
        <span class="decoder">HW</span>
        ${iconbtn('more', 'More options', 'data-action="toggle-drawer"', 'pbtn')}
      </div>
      ${tabs}
      <div class="bottomband">
        <div class="seekrow">
          <span class="clock">${fmtSec(pos)}</span>
          <div class="seek" data-seek="1" role="slider" aria-label="Seek" aria-valuemin="0" aria-valuemax="${total}" aria-valuenow="${Math.round(pos)}" aria-valuetext="${fmtSec(pos)}">
            <div class="track"><div class="buffer"></div><div class="fill" style="width:${Math.round(pct * 100)}%"></div><div class="thumb" style="left:${Math.round(pct * 100)}%"></div></div>
          </div>
          <span class="clock">${v.dur || fmtSec(total)}</span>
        </div>
        <div class="transport">
          <button class="slot" data-action="noop" aria-label="Lock">${ic('lock')}</button>
          <button class="slot" data-action="prev" aria-label="Previous">${ic('prev')}</button>
          <button class="slot" data-action="rew" aria-label="Rewind 10 seconds">${ic('rewind')}</button>
          <button class="slot play" data-action="toggle-play" aria-label="${s.playing ? 'Pause' : 'Play'}">${ic(s.playing ? 'pause' : 'play')}</button>
          <button class="slot" data-action="fwd" aria-label="Forward 10 seconds">${ic('forward')}</button>
          <button class="slot" data-action="next" aria-label="Next">${ic('next')}</button>
        </div>
      </div>
      ${s.chrome === false ? '<div class="preserve-note">Chrome hidden · tap to reveal</div>' : ''}
    </div>`;
  }

  window.SKShared = {
    esc, ic, iconbtn, statusbar, topbar, shell, sheetHeader, sheetHTML, toastHTML, tabbar, rail,
    videoRowHTML, folderById, videoById, metaText, fmtSec, sortedFolders, folderStats, sortKeyVideos,
    remainingText, progressOf, TABS,
  };
  window.Screens = { home, folder, search, playback };
})();

/* SK Player 4.2 design lab — shared screen primitives + Home / Library / Folder / Search. */
(function () {
  const D = window.SKData, ic = window.icon;
  const isB2 = () => window.SKConcept === 'b2';
  const thumbImg = v => `<img class="art-img" src="${v.thumb}" alt="">`;
  const vcount = n => `${n} video${n === 1 ? '' : 's'}`;
  const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  function statusbar() {
    return `<div class="statusbar"><span>21:07</span><span class="sb-right"><span>5G</span><span aria-hidden="true">▮▮▮</span><span class="sb-battery" aria-label="Battery 84%"></span></span></div>`;
  }
  function rail(active) {
    const items = [['home', 'home', 'Home'], ['library', 'folder', 'Library'], ['search', 'search', 'Search'], ['menus', 'sort', 'Sort'], ['settings', 'settings', 'Settings']];
    return `<nav class="rail" aria-label="Library navigation">
      <div class="rail-brand"><span class="brandmark">SK</span><span>4.2</span></div>
      ${items.map(([id, icn, label]) => `<button class="rail-btn ${active === id ? 'on' : ''}" data-nav="${id}" aria-label="${label}">${ic(icn)}<span>${label}</span></button>`).join('')}
      <div class="rail-foot"><button class="rail-btn" data-nav="playback" aria-label="Playback (approved)">${ic('play')}<span>Play</span></button></div>
    </nav>`;
  }
  function tabbar(active) {
    const items = [['home', 'home', 'Home'], ['library', 'folder', 'Library'], ['search', 'search', 'Search'], ['settings', 'settings', 'Settings']];
    return `<nav class="tabbar" aria-label="Main navigation">
      ${items.map(([id, icn, label]) => `<button class="tab ${active === id ? 'on' : ''}" data-nav="${id}">${ic(icn)}<span>${label}</span></button>`).join('')}
    </nav>`;
  }
  function artBox(v, cls) {
    return `<div class="art ${v.art} ${cls || ''}">${thumbImg(v)}<span class="art-tag">${v.dur}</span></div>`;
  }
  function videoRow(v, opts) {
    opts = opts || {};
    const sel = opts.selection !== undefined ? opts.selection : false;
    const b2 = isB2();
    const meta = b2
      ? `<span>${v.res}</span>${v.subs ? `<span class="b2-subs">CC · ${esc(v.subs)}</span>` : ''}<span>${v.size}</span>${opts.showContext ? `<span>${esc(v.folderName)}</span>` : ''}${opts.showWhen ? `<span>${esc(v.when)}</span>` : ''}`
      : `<span>${esc(v.folderName)}</span><span>${v.res}</span><span>${v.size}</span>${opts.showWhen ? `<span>${esc(v.when)}</span>` : ''}`;
    const thumbInner = `${thumbImg(v)}${b2 ? `<span class="b2-thumb-play" aria-hidden="true">${ic('play')}</span>` : ''}<span class="art-tag">${v.dur}</span>`;
    const thumbEl = b2
      ? `<button class="art ${v.art} thumb b2-thumb-btn" data-nav="playback" aria-label="Play ${esc(v.title)}">${thumbInner}</button>`
      : `<div class="art ${v.art} thumb">${thumbInner}</div>`;
    return `<div class="vrow" data-video-row="${v.id}">
      ${opts.checkbox ? `<button class="checkbox" data-toggle-select="${v.id}" aria-checked="${sel}" aria-label="Select ${esc(v.title)}">${sel ? ic('check', 'ic-sm') : ''}</button>` : ''}
      ${thumbEl}
      <div class="vmeta">
        <div class="vtitle"><span class="vt-name">${esc(v.title)}</span>${v.isNew && !opts.noNew ? '<span class="pill new">New</span>' : ''}</div>
        <div class="vsub">${meta}</div>
        ${v.progress > 0 && v.progress < 1 ? `<div class="vprogress"><div class="progress"><i style="width:${Math.round(v.progress * 100)}%"></i></div><span>${v.left}</span></div>` : (v.progress >= 1 ? `<div class="vprogress"><span>Watched</span></div>` : '')}
      </div>
      ${opts.noMenu ? '' : `<button class="iconbtn more" data-nav="menus" data-video="${v.id}" aria-label="Options for ${esc(v.title)}">${ic('more')}</button>`}
    </div>`;
  }
  function folderRow(f, idx, opts) {
    opts = opts || {};
    const mosaic = f.art.map(a => `<i class="${a}"></i>`).join('');
    const checkbox = opts.selection ? `<button class="checkbox" data-toggle-select="${f.id}" aria-checked="${opts.selected ? 'true' : 'false'}" aria-label="Select ${esc(f.name)}">${opts.selected ? ic('check', 'ic-sm') : ''}</button>` : '';
    const attrs = opts.selection ? '' : `role="button" tabindex="0" data-open-folder="${f.id}" aria-label="Open ${esc(f.name)}, ${vcount(f.count)}"`;
    const trailing = opts.selection ? '' : `<button class="folder-opts iconbtn" data-nav="menus" data-video="v1" aria-label="Options for ${esc(f.name)}">${ic('more')}</button>`;
    return `<div class="folder-row" ${attrs}>
      ${idx !== undefined && !opts.selection ? `<span class="fnum">${String(idx + 1).padStart(2, '0')}</span>` : ''}
      ${checkbox}
      <span class="folder-art" aria-hidden="true"><img class="folder-img" src="assets/thumbs/${f.cover}" alt="">${mosaic}</span>
      <span class="folder-info"><span class="folder-name">${esc(f.name)}</span><span class="folder-sub">${vcount(f.count)} · ${f.size}</span></span>
      ${trailing}
    </div>`;
  }
  function topbar(opts) {
    return `<header class="topbar">
      ${opts.back ? `<button class="iconbtn" data-nav="${opts.back}" aria-label="Back">${ic('back')}</button>` : (opts.brand ? `<span class="brandmark" aria-hidden="true">SK</span>` : '')}
      <div class="grow"><h1>${esc(opts.title)}</h1>${opts.sub ? `<span class="sub">${esc(opts.sub)}</span>` : ''}</div>
      ${(opts.actions || []).join('')}
    </header>`;
  }
  function shell(active, top, scroll, extraBottom) {
    return `${statusbar()}<div class="appframe">${rail(active)}<div class="maincol">${top}${scroll}${extraBottom || ''}${tabbar(active)}</div></div>`;
  }
  function miniPlayer(s) {
    if (s.miniDismissed) return '';
    const list = D.videos, v = list[(s.playIndex || 0) % list.length];
    const pos = Math.round(v.secs * (s.seek !== undefined ? s.seek : 0.44));
    const fmt = sec => `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, '0')}`;
    const pct = Math.round((s.seek !== undefined ? s.seek : 0.44) * 100);
    return `<div class="b2-miniplayer" aria-label="Now playing">
      <button class="b2-mini-thumb" data-nav="playback" aria-label="Open player"><span class="art ${v.art}">${thumbImg(v)}</span></button>
      <button class="b2-mini-info" data-nav="playback" aria-label="Open ${esc(v.title)}">
        <span class="b2-mini-title">${esc(v.title)}</span>
        <span class="b2-mini-sub">${fmt(pos)} / ${v.dur} · ${v.res}</span>
        <span class="progress"><i style="width:${pct}%"></i></span>
      </button>
      <button class="iconbtn b2-mini-play" data-action="toggle-play" aria-label="${s.playing ? 'Pause' : 'Play'}">${ic(s.playing ? 'pause' : 'play')}</button>
      <button class="iconbtn b2-mini-close" data-action="dismiss-mini" aria-label="Close mini-player">${ic('close', 'ic-sm')}</button>
    </div>`;
  }

  /* ── HOME ─────────────────────────────────────────── */
  function homeA() {
    const cont = [D.videos[1], D.videos[5], D.videos[3]];
    return shell('home',
      topbar({ title: 'SK Player', sub: `${D.folders.length} folders · ${D.videos.length} videos · 18 GB local`, brand: true, actions: [
        `<button class="iconbtn" data-nav="search" aria-label="Search">${ic('search')}</button>`,
        `<button class="iconbtn" data-nav="settings" aria-label="Settings">${ic('settings')}</button>`
      ] }),
      `<div class="scroll"><div class="home-scroll">
        <div class="a-hero art-1" role="button" tabindex="0" data-nav="playback" aria-label="Resume Monsoon Letters">
          <div class="hero-top"><span class="pill">Continue watching</span><span class="pill">1080p · Dolby stereo</span></div>
          <h2>Monsoon Letters</h2>
          <p>Movies · 0:18:42 / 0:42:18 · 23:36 left</p>
          <div class="progress"><i style="width:44%"></i></div>
          <div class="hero-actions"><span class="btn primary">${ic('play', 'ic-sm')} Resume</span><span class="btn ghost">Details</span></div>
        </div>
        <div class="section-head"><h2>Continue watching</h2><button class="link" data-nav="library">View all</button></div>
        <div class="rail-row">
          ${cont.map(v => `<button class="rail-card" data-nav="playback" aria-label="Resume ${esc(v.title)}">
            <div class="art ${v.art}"><span class="art-tag">${v.dur}</span></div>
            <div class="rc-body"><div class="rc-title">${esc(v.title)}</div><div class="rc-sub">${v.left || v.folderName}</div><div class="progress"><i style="width:${Math.round((v.progress || 0.15) * 100)}%"></i></div></div>
          </button>`).join('')}
        </div>
        <div class="section-head"><h2>Folders</h2><button class="link" data-nav="library">Manage</button></div>
        <div class="folder-grid">
          ${D.folders.map(f => `<button class="folder-tile" data-open-folder="${f.id}"><span class="ft-icon">${ic('folder')}</span><span><strong>${esc(f.name)}</strong><span>${vcount(f.count)} · ${f.size}</span></span></button>`).join('')}
        </div>
        <div class="section-head"><h2>Recently added</h2><button class="link" data-nav="library">Library</button></div>
        ${[D.videos[5], D.videos[0]].map(v => videoRow(v)).join('')}
      </div></div>`);
  }
  function homeB() {
    const cont = [D.videos[0], D.videos[1], D.videos[5], D.videos[3]];
    return shell('home',
      topbar({ title: 'SK Player', sub: 'Local library · Tuesday, 21:07', actions: [
        `<button class="iconbtn" data-nav="search" aria-label="Search">${ic('search')}</button>`,
        `<button class="iconbtn" data-nav="settings" aria-label="Settings">${ic('settings')}</button>`
      ] }),
      `<div class="scroll"><div class="home-scroll">
        <div class="b-masthead"><h2>What’s on<br>tonight</h2><span>Vol. 4 · SK Player</span></div>
        <div class="b-bento">
          <div class="b-feature art-2" role="button" tabindex="0" data-nav="playback" aria-label="Resume Night Market">
            <div class="kicker">Continue watching</div>
            <strong>Night Market</strong>
            <div class="meta">Movies · 18:05 · 6:52 left</div>
            <div class="progress"><i style="width:62%"></i></div>
          </div>
          <div class="b-stat"><span>Library</span><strong>${D.videos.length}</strong><small>videos · ${D.folders.length} folders</small></div>
          <div class="b-stat"><span>In progress</span><strong>4</strong><small>across 3 folders</small></div>
        </div>
        <div class="b-shelf">
          <div class="b-shelf-head"><h3>Continue</h3><button data-nav="library">All videos →</button></div>
          <div class="b-continue">
            ${cont.map(v => `<button class="card" data-nav="playback" aria-label="Resume ${esc(v.title)}">
              <div class="art ${v.art}"><span class="art-tag">${v.dur}</span></div>
              <strong>${esc(v.title)}</strong><span>${v.left || (v.progress ? 'In progress' : 'Not started')}</span>
              <div class="progress"><i style="width:${Math.round((v.progress || 0.12) * 100)}%"></i></div>
            </button>`).join('')}
          </div>
        </div>
        <div class="b-shelf">
          <div class="b-shelf-head"><h3>Folders</h3><button data-nav="library">Open library →</button></div>
          <div class="b-ledger">
            ${D.folders.map((f, i) => `<button class="b-ledger-row" data-open-folder="${f.id}"><span class="idx">${String(i + 1).padStart(2, '0')}</span><span class="name">${esc(f.name)}</span><span class="val">${f.count} · ${f.size}</span><span class="val">›</span></button>`).join('')}
          </div>
        </div>
        <div class="b-shelf">
          <div class="b-shelf-head"><h3>Recently added</h3><button data-nav="selection">Select</button></div>
          ${[D.videos[5], D.videos[0]].map(v => videoRow(v)).join('')}
        </div>
      </div></div>`);
  }
  function homeC() {
    const cont = [D.videos[0], D.videos[3], D.videos[5]];
    return shell('home',
      topbar({ title: 'SK Player', sub: 'LIBRARY 08 · QUEUE 03 · LOCAL 18.4 GB', actions: [
        `<button class="iconbtn" data-nav="search" aria-label="Search">${ic('search')}</button>`,
        `<button class="iconbtn" data-nav="settings" aria-label="Settings">${ic('settings')}</button>`
      ] }),
      `<div class="scroll"><div class="home-scroll">
        <div class="c-strip">
          <div><span>Folders</span><strong>04</strong></div>
          <div><span>Videos</span><strong>08</strong></div>
          <div><span>In progress</span><strong>03</strong></div>
        </div>
        <div class="home-cols">
          <div>
            <div class="c-now">
              <div class="art art-1" style="height:146px"><span class="art-tag">42:18</span></div>
              <div class="c-now-body">
                <div class="info"><strong>Monsoon Letters</strong><span>MOVIES · 00:18:42 / 00:42:18 · −23:36</span><div class="progress"><i style="width:44%"></i></div></div>
                <button class="iconbtn bordered" data-nav="playback" aria-label="Resume Monsoon Letters">${ic('play')}</button>
              </div>
            </div>
            <div class="c-quick">
              <button data-nav="search">${ic('search')}<span>Search</span></button>
              <button data-nav="library">${ic('folder')}<span>Folders</span></button>
              <button data-nav="search">${ic('globe')}<span>Stream</span></button>
              <button data-nav="settings">${ic('settings')}<span>Setup</span></button>
            </div>
            <div class="c-secbar"><span>Folders / 04</span><button data-nav="library">All →</button></div>
            <div class="b-ledger">
              ${D.folders.map((f, i) => `<button class="b-ledger-row" data-open-folder="${f.id}"><span class="idx">${String(i + 1).padStart(2, '0')}</span><span class="name">${esc(f.name)}</span><span class="val">${f.count} / ${f.size}</span></button>`).join('')}
            </div>
          </div>
          <div>
            <div class="c-secbar"><span>Continue / 03</span><button data-nav="library">Library →</button></div>
            <div class="c-list">
              ${cont.map(v => `<div class="vrow"><div class="art ${v.art} thumb"><span class="art-tag">${v.dur}</span></div><div class="vmeta"><div class="vtitle">${esc(v.title)}</div><div class="vsub">${esc(v.folderName)} · ${v.res} · ${v.left || v.size}</div><div class="vprogress"><div class="progress"><i style="width:${Math.round((v.progress || 0.15) * 100)}%"></i></div></div></div><button class="iconbtn more" data-nav="playback" aria-label="Play ${esc(v.title)}">${ic('play')}</button></div>`).join('')}
            </div>
          </div>
        </div>
      </div></div>`);
  }


  /* ── HOME · B2 media-first ─────────────────────────── */
  function homeB2(s) {
    const cont = [D.videos[0], D.videos[1], D.videos[5], D.videos[3]];
    return shell('home',
      topbar({ title: 'SK Player', sub: 'Local videos', brand: true, actions: [
        `<button class="iconbtn" data-nav="search" aria-label="Search">${ic('search')}</button>`,
        `<button class="iconbtn" data-nav="settings" aria-label="Settings">${ic('settings')}</button>`
      ] }),
      `<div class="scroll"><div class="home-scroll b2-home">
        <div class="b2-section-head"><h2>Continue watching</h2><button class="b2-link" data-nav="library">See all</button></div>
        <div class="b2-rail">
          ${cont.map(v => `<button class="b2-card" data-nav="playback" aria-label="Resume ${esc(v.title)}">
            ${artBox(v, 'b2-card-art')}
            <span class="b2-card-body">
              <span class="b2-card-text"><span class="b2-card-title">${esc(v.title)}</span><span class="b2-card-meta">${v.res}${v.subs ? ` · CC ${esc(v.subs)}` : ''} · ${v.left || v.folderName}</span></span>
              <span class="b2-card-play" aria-hidden="true">${ic('play')}</span>
            </span>
            <span class="b2-card-progress progress"><i style="width:${Math.round((v.progress || 0.2) * 100)}%"></i></span>
          </button>`).join('')}
        </div>
        <div class="b2-section-head"><h2>Folders</h2><button class="b2-link" data-nav="library">Manage</button></div>
        <div class="b2-folder-grid">
          ${D.folders.map(f => `<button class="b2-folder" data-open-folder="${f.id}"><span class="folder-art"><img class="folder-img" src="assets/thumbs/${f.cover}" alt=""></span><span class="b2-folder-text"><strong>${esc(f.name)}</strong><span>${vcount(f.count)}</span></span>${ic('chev', 'ic-sm')}</button>`).join('')}
        </div>
        <div class="b2-section-head"><h2>Recent videos</h2><button class="b2-link" data-nav="library">All videos</button></div>
        <div class="b2-video-list">
          ${[D.videos[0], D.videos[1], D.videos[3], D.videos[5]].map(v => videoRow(v)).join('')}
        </div>
      </div></div>`, miniPlayer(s));
  }

  /* ── LIBRARY ──────────────────────────────────────── */
  function library(s) {
    return shell('library',
      topbar({ title: 'Library', sub: `${D.folders.length} folders · ${D.videos.length} videos`, actions: [
        `<button class="iconbtn" data-nav="search" aria-label="Search videos">${ic('search')}</button>`,
        `<button class="iconbtn" data-nav="menus" data-menu-tab="sort" aria-label="Sort videos">${ic('sort')}</button>`,
        `<button class="iconbtn" data-nav="settings" aria-label="Settings">${ic('settings')}</button>`
      ] }),
      `<div class="scroll"><div class="lib-wrap">
        <div class="lib-head">
          <span class="count">${isB2() ? `Sort: ${esc(s.sort)}` : `${s.sort.toUpperCase()} · TAP A FOLDER TO OPEN`}</span>
          <div class="lib-tools">
            <button class="btn small ghost" data-nav="selection">${ic('check', 'ic-sm')} Select</button>
          </div>
        </div>
        <div class="lib-layout">
          <div class="folder-list">${D.folders.map((f, i) => folderRow(f, i)).join('')}</div>
          <div class="video-section">
            <div class="section-head"><h2>Videos</h2><button class="link" data-nav="menus" data-video="v1">Options</button></div>
            ${D.videos.slice(0, 4).map(v => videoRow(v)).join('')}
          </div>
        </div>
      </div></div>`, isB2() ? miniPlayer(s) : '');
  }

  /* ── FOLDER ───────────────────────────────────────── */
  function folder(s) {
    const f = D.folders.find(x => x.id === s.folder) || D.folders[0];
    const list = D.videos.filter(v => v.folder === f.id);
    return shell('home',
      topbar({ title: f.name, sub: `${vcount(list.length)} · ${f.size}`, back: 'library', actions: [
        `<button class="iconbtn" data-nav="menus" data-menu-tab="sort" aria-label="Sort videos">${ic('sort')}</button>`,
        `<button class="iconbtn" data-nav="search" aria-label="Search videos">${ic('search')}</button>`,
        `<button class="iconbtn" data-nav="settings" aria-label="Settings">${ic('settings')}</button>`
      ] }),
      `<div class="scroll"><div class="lib-wrap">
        <div class="lib-head">
          <span class="count">${isB2() ? `Sort: ${esc(s.sort)}` : `SORT · ${s.sort.toUpperCase()}`}</span>
          <div class="lib-tools">
            ${isB2() ? '' : `<button class="btn small ghost" data-nav="search">${ic('search', 'ic-sm')} Find</button>`}
            <button class="btn small ghost" data-nav="selection">${ic('check', 'ic-sm')} Select</button>
          </div>
        </div>
        <div class="video-section" style="margin-top:4px">
          ${list.map(v => videoRow(v, { showWhen: true })).join('')}
        </div>
      </div></div>`, isB2() ? miniPlayer(s) : '');
  }

  /* ── SEARCH ───────────────────────────────────────── */
  function resultsHTML(s) {
    const q = (s.query || '').trim().toLowerCase();
    if (!q) {
      return `<div class="empty"><div class="big-ic">${ic('search')}</div><h3>Search your library</h3><p>Titles, folders, resolution or duration — all offline.</p>
        <div class="chips" style="justify-content:center">${D.recentSearches.map(r => `<button class="pill accent" data-search-chip="${esc(r)}">${esc(r)}</button>`).join('')}</div></div>`;
    }
    const hits = D.videos.filter(v => (v.title + ' ' + v.folderName + ' ' + v.res + ' ' + v.dur).toLowerCase().includes(q));
    if (!hits.length) {
      return `<div class="empty"><div class="big-ic">${ic('search')}</div><h3>No matches</h3><p>Nothing found for “${esc(s.query.trim())}”. Try a folder or resolution.</p>
        <button class="btn ghost small" data-search-chip="">Clear search</button></div>`;
    }
    return `<div class="search-hint">${hits.length} RESULT${hits.length === 1 ? '' : 'S'} · “${esc(s.query.trim())}”</div>
      <div class="b-ledger" style="border-top:1px solid var(--line)">${hits.map(v => videoRow(v, { showWhen: true, showContext: true })).join('')}</div>`;
  }
  function search(s) {
    return shell('search',
      `<header class="topbar">
        <button class="iconbtn" data-nav="library" aria-label="Back">${ic('back')}</button>
        <div class="field grow">${ic('search', 'ic-sm')}<input id="searchInput" type="search" placeholder="Search videos, folders…" value="${esc(s.query || '')}" aria-label="Search library" autocomplete="off"></div>
        ${s.query ? `<button class="iconbtn" data-nav="search" data-clear-search="1" aria-label="Clear search">${ic('close')}</button>` : ''}
      </header>`,
      `<div class="scroll"><div class="search-body">
        <div class="chips">${['1080p', '4K', 'Movies', 'Series', 'Today'].map(c => `<button class="pill" data-search-chip="${c}">${c}</button>`).join('')}</div>
        <div class="section-head"><h2>Results</h2></div>
        <div id="searchResults" class="search-results">${resultsHTML(s)}</div>
      </div></div>`);
  }

  window.SKShared = { esc, statusbar, rail, tabbar, artBox, videoRow, folderRow, topbar, shell };
  window.Screens = { home: s => ({ a: homeA, b: homeB, b2: homeB2, c: homeC }[s.concept])(s), library, folder, search };
  window.searchResultsHTML = resultsHTML;
})();

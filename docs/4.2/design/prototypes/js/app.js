/* SK Player 4.2 design lab — state, routing and interactions. */
(function () {
  const D = window.SKData;
  const params = new URLSearchParams(location.search);
  const pick = (k, allowed, fallback) => (allowed.includes(params.get(k)) ? params.get(k) : fallback);

  const state = {
    concept: pick('concept', ['a', 'b', 'b2', 'c'], 'b2'),
    theme: pick('theme', ['light', 'dark'], 'dark'),
    device: pick('device', ['phone', 'tablet'], 'phone'),
    screen: pick('screen', ['home', 'library', 'folder', 'search', 'selection', 'menus', 'settings', 'components', 'playback'], 'home'),
    folder: 'movies',
    query: params.get('q') || '',
    sort: D.sortOptions[0],
    menuTab: pick('menu', ['video', 'sort'], 'video'),
    selection: ['v1', 'v2'],
    settings: Object.assign({ compact: false }, D.settings),
    playing: true,
    miniDismissed: false,
    chrome: true,
    drawer: params.get('drawer') === '1',
    seek: 0.44,
    playIndex: 0,
    embed: params.get('embed') === '1',
    audit: params.get('audit') === '1'
  };
  if (params.get('hidden') === '1') state.settings.showHidden = true;

  const $device = document.getElementById('device');
  const $notes = document.getElementById('notes');

  function shellClasses() {
    document.documentElement.dataset.concept = state.concept;
    document.documentElement.dataset.theme = state.theme;
    document.documentElement.dataset.device = state.device;
    document.body.classList.toggle('embed', state.embed);
  }

  function syncControls() {
    document.querySelectorAll('[data-set]').forEach(b => {
      const k = b.dataset.set, v = b.dataset.value;
      b.classList.toggle('on', state[k] === v);
      b.setAttribute('aria-pressed', String(state[k] === v));
    });
    document.querySelectorAll('.studio-screens [data-screen]').forEach(b => {
      b.classList.toggle('on', b.dataset.screen === state.screen);
    });
  }

  function renderNotes() {
    const c = D.concepts[state.concept];
    const extra = {
      playback: { tag: 'Preserved interface', title: 'Approved playback — untouched', body: 'The playback chrome is shown only to confirm it is preserved. Geometry and tokens are unchanged: 56 px top band, 50 px seek row, 46 px six-slot transport row, 196 px drawer, scrims 20 / 14 / 38 %, BrandNavy #060D18 and AccentCyan #43B5FF. Tap the video to toggle chrome, play/pause, or ⋮ for the drawer.' },
      selection: { tag: 'Selection mode', title: 'Explicit actions, 48 px targets', body: 'Long-press enters selection; Hide stays a labelled action (no hidden gesture), destructive actions are separated, and the selection bar stays reachable above the navigation inset.' },
      menus: { tag: 'Menus', title: 'One sheet, two tabs', body: 'Video options keeps resume, play-from-start and details first; Sort lives beside it instead of a second toolbar menu. Use the tabs to switch, or pick a sort key.' },
      settings: { tag: 'Settings', title: 'Everything has a home', body: 'Appearance (light/dark) is first, then Playback, Library, Network and About. The sheet has a visible close, a clear title and no clipped About card. Toggle Show hidden folders to reveal the Private folder row.' },
      search: { tag: 'Search', title: 'Live offline search', body: 'Type in the field or pick a chip; results filter titles, folders, resolution and duration instantly. Try “monsoon”, “4K” or “drone”.' },
      components: { tag: 'Reusable system', title: 'Tokens → components', body: 'Every primitive on this board is driven by CSS custom properties in css/tokens.css and shared component classes in css/app.css. The same classes render in all three concepts and both themes.' }
    }[state.screen];
    $notes.innerHTML = `<span class="note-tag">${extra ? extra.tag : c.tag}</span>
      <h3>${extra ? extra.title : c.name}</h3>
      <p>${extra ? extra.body : c.summary}</p>
      <ul>${c.bullets.map(b => `<li>${b}</li>`).join('')}</ul>
      <p style="margin:0;color:#7f8b97;font-size:11px">Approval checkpoint — nothing in app code is changed. Playback tab is preserved, not a redesign.</p>`;
  }

  function render() {
    shellClasses();
    syncControls();
    window.SKConcept = state.concept;
    const html = window.Screens[state.screen](state);
    $device.innerHTML = state.screen === 'playback' ? html : `<div class="screen" data-screen="${state.screen}">${html}</div>`;
    renderNotes();
    fitLayout();
    if (state.audit) runAudit();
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

  function runAudit() {
    const W = window.innerWidth, H = window.innerHeight;
    const issues = [];
    if (document.documentElement.scrollWidth > W + 1) issues.push({ t: 'page-overflow-x', sw: document.documentElement.scrollWidth, iw: W });
    document.querySelectorAll('#device *').forEach(el => {
      const cs = getComputedStyle(el);
      if (cs.display === 'none' || cs.visibility === 'hidden') return;
      const r = el.getBoundingClientRect();
      if (r.width === 0 || r.height === 0) return;
      if (r.right > W + 1 || r.left < -1) {
        const scrollable = el.closest('.rail-row, .b-continue, .b2-rail');
        if (!scrollable) issues.push({ t: 'outside-viewport', cls: el.className || el.tagName, right: Math.round(r.right), left: Math.round(r.left) });
      }
      if (el.children.length === 0 && (el.textContent || '').trim() && el.scrollWidth > el.clientWidth + 2 && cs.textOverflow !== 'ellipsis' && cs.overflowX !== 'auto' && cs.overflowX !== 'scroll' && cs.whiteSpace !== 'nowrap') {
        issues.push({ t: 'text-overflow', cls: el.className || el.tagName, txt: el.textContent.trim().slice(0, 30) });
      }
      if (el.scrollHeight > el.clientHeight + 4 && cs.overflowY === 'hidden' && !el.closest('.scroll')) {
        issues.push({ t: 'clipped-y', cls: el.className || el.tagName, sh: el.scrollHeight, ch: el.clientHeight });
      }
    });
    const pre = document.createElement('pre');
    pre.id = 'audit-result';
    pre.textContent = 'AUDIT ' + state.screen + ' ' + JSON.stringify(issues.slice(0, 12));
    document.body.appendChild(pre);
  }

  function syncURL() {
    if (state.embed) return;
    const q = new URLSearchParams();
    q.set('concept', state.concept); q.set('theme', state.theme);
    q.set('device', state.device); q.set('screen', state.screen);
    if (state.query) q.set('q', state.query);
    if (state.menuTab !== 'video') q.set('menu', state.menuTab);
    history.replaceState(null, '', '?' + q.toString());
  }

  document.addEventListener('click', ev => {
    const screenBtn = ev.target.closest('.studio-screens [data-screen]');
    if (screenBtn) {
      state.screen = screenBtn.dataset.screen;
      if (state.screen !== 'playback') { state.chrome = true; state.drawer = false; }
      update(); return;
    }
    const setBtn = ev.target.closest('[data-set]');
    if (setBtn) { state[setBtn.dataset.set] = setBtn.dataset.value; update(); return; }
    const nav = ev.target.closest('[data-nav]');
    if (nav) {
      if (nav.dataset.nav === 'menus' && nav.dataset.menuTab) state.menuTab = nav.dataset.menuTab;
      if (nav.dataset.nav === 'search' && nav.dataset.clearSearch) state.query = '';
      state.screen = nav.dataset.nav;
      if (state.screen === 'playback') state.miniDismissed = false;
      if (state.screen !== 'playback') { state.chrome = true; state.drawer = false; }
      update();
      return;
    }
    const toggleSel = ev.target.closest('[data-toggle-select]');
    if (toggleSel) {
      const id = toggleSel.dataset.toggleSelect;
      const i = state.selection.indexOf(id);
      if (i >= 0) state.selection.splice(i, 1); else state.selection.push(id);
      update(); return;
    }
    const folder = ev.target.closest('[data-open-folder]');
    if (folder) { state.folder = folder.dataset.openFolder; state.screen = 'folder'; update(); return; }
    const selAll = ev.target.closest('[data-select-all]');
    if (selAll) {
      state.selection = state.selection.length >= 5 ? [] : [...D.folders.slice(0, 2).map(f => f.id), ...D.videos.slice(0, 3).map(v => v.id)];
      update(); return;
    }
    const sw = ev.target.closest('[data-toggle-switch]');
    if (sw) {
      const k = sw.dataset.toggleSwitch;
      state.settings[k] = !state.settings[k];
      update(); return;
    }
    const tab = ev.target.closest('[data-menu-tab]');
    if (tab) { state.menuTab = tab.dataset.menuTab; update(); return; }
    const sortOpt = ev.target.closest('[data-sort-option]');
    if (sortOpt) { state.sort = sortOpt.dataset.sortOption; update(); return; }
    const chip = ev.target.closest('[data-search-chip]');
    if (chip) {
      state.query = chip.dataset.searchChip || '';
      state.screen = 'search';
      update();
      const inp = document.getElementById('searchInput');
      if (inp) { inp.focus(); inp.setSelectionRange(inp.value.length, inp.value.length); }
      return;
    }
    const seek = ev.target.closest('[data-seek]');
    if (seek) {
      const r = seek.getBoundingClientRect();
      state.seek = Math.min(1, Math.max(0, (ev.clientX - r.left) / r.width));
      update(); return;
    }
    const act = ev.target.closest('[data-action]');
    if (act) {
      const a = act.dataset.action;
      if (a === 'close-menu') { state.screen = 'library'; update(); }
      else if (a === 'exit-playback') { state.screen = 'home'; state.chrome = true; state.drawer = false; update(); }
      else if (a === 'toggle-chrome') { state.chrome = !state.chrome; state.drawer = false; update(); }
      else if (a === 'toggle-play') { state.playing = !state.playing; update(); }
      else if (a === 'dismiss-mini') { state.miniDismissed = true; update(); }
      else if (a === 'toggle-drawer') { state.drawer = !state.drawer; update(); }
      else if (a === 'next') { state.playIndex = (state.playIndex + 1) % D.videos.length; state.playing = true; update(); }
      else if (a === 'prev') { state.playIndex = (state.playIndex - 1 + D.videos.length) % D.videos.length; state.playing = true; update(); }
      else if (a === 'rew') { state.seek = Math.max(0, state.seek - 0.06); update(); }
      else if (a === 'fwd') { state.seek = Math.min(1, state.seek + 0.06); update(); }
    }
  });

  window.addEventListener('resize', () => { fitLayout(); });

  document.addEventListener('input', ev => {
    if (ev.target && ev.target.id === 'searchInput') {
      state.query = ev.target.value;
      const box = document.getElementById('searchResults');
      if (box) box.innerHTML = window.searchResultsHTML(state);
      syncURL();
    }
  });

  document.addEventListener('keydown', ev => {
    if ((ev.key === 'Enter' || ev.key === ' ') && ev.target.matches && ev.target.matches('[role="button"][data-nav],[role="button"][data-open-folder]')) {
      ev.preventDefault();
      ev.target.click();
    }
  });

  function update() { render(); syncURL(); }

  let centeredOnce = false;
  function centerActiveConcept() {
    if (centeredOnce || window.innerWidth > 760) return;
    const wrap = document.querySelector('.studio-controls');
    const act = wrap && wrap.querySelector('.seg button.on');
    if (wrap && act) { wrap.scrollLeft = Math.max(0, act.offsetLeft - (wrap.clientWidth - act.offsetWidth) / 2); centeredOnce = true; }
  }

  function boot() {
    document.body.insertAdjacentHTML('afterbegin', window.SPIconSprite);
    render();
    requestAnimationFrame(centerActiveConcept);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();

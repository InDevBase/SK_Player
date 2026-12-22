/* SK Player 4.2 design lab — Selection, Menus, Settings, Components, Approved playback. */
(function () {
  const D = window.SKData, ic = window.icon;
  const { esc, statusbar, topbar, shell, videoRow, folderRow, artBox, tabbar, rail } = window.SKShared;
  const vcount = n => `${n} video${n === 1 ? '' : 's'}`;
  const fmt = sec => { sec = Math.max(0, Math.floor(sec)); return `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, '0')}`; };

  function selection(s) {
    const selected = new Set(s.selection || []);
    const count = selected.size;
    const rows = D.videos.slice(0, 5).map(v => videoRow(v, { checkbox: true, selection: selected.has(v.id), noMenu: true })).join('');
    return shell('library',
      `<header class="topbar">
        <button class="iconbtn" data-nav="library" aria-label="Exit selection">${ic('close')}</button>
        <div class="grow"><h1>${count} selected</h1><span class="sub">${count ? 'Tap to deselect · Hide stays explicit' : 'Select items to act on them'}</span></div>
        <button class="btn small ghost" data-select-all="1">${count === 5 ? 'Clear' : 'All'}</button>
      </header>`,
      `<div class="scroll"><div class="sel-wrap">
        <div class="section-head"><h2>Folders</h2><span class="pill">Long-press selects</span></div>
        <div class="folder-list">${D.folders.slice(0, 2).map((f, i) => folderRow(f, i, { selection: true, selected: selected.has(f.id) })).join('')}</div>
        <div class="section-head" style="margin-top:16px"><h2>Videos</h2><span class="pill">${D.videos.length} total</span></div>
        ${rows}
      </div></div>
      <div class="selbar" role="toolbar" aria-label="Selection actions">
        <span class="selcount">${count} selected</span>
        <button class="iconbtn" data-nav="playback" aria-label="Play selected" ${count ? '' : 'disabled'}>${ic('play')}</button>
        <button class="iconbtn" data-action="noop" aria-label="Share selected" ${count ? '' : 'disabled'}>${ic('share')}</button>
        <button class="iconbtn" data-action="noop" aria-label="Rename selected" ${count ? '' : 'disabled'}>${ic('edit')}</button>
        <button class="iconbtn" data-action="noop" aria-label="Hide selected" ${count ? '' : 'disabled'}>${ic('hide')}</button>
        <button class="iconbtn" data-action="noop" aria-label="Delete selected" ${count ? '' : 'disabled'}>${ic('trash')}</button>
        <button class="iconbtn" data-action="noop" aria-label="More actions" ${count ? '' : 'disabled'}>${ic('more')}</button>
      </div>`);
  }

  function menus(s) {
    const tab = s.menuTab || 'video';
    const v = D.videos[0];
    const vtab = `<div class="mi-header">
        ${artBox(v, 'mi-art')}
        <div><strong>${esc(v.title)}</strong><span>${v.folderName} · ${v.dur} · ${v.res} · ${v.size}</span></div>
      </div>
      <button class="menu-item" data-nav="playback"><span class="mi-icon">${ic('play')}</span><span>Resume<span class="mi-sub">${v.left}</span></span></button>
      <button class="menu-item" data-nav="playback"><span class="mi-icon">${ic('refresh')}</span><span>Play from beginning<span class="mi-sub">Clear saved position</span></span></button>
      <button class="menu-item" data-action="noop"><span class="mi-icon">${ic('info')}</span><span>Video details<span class="mi-sub">Resolution, duration, size, path</span></span></button>
      <button class="menu-item" data-action="noop"><span class="mi-icon">${ic('share')}</span><span>Share</span></button>
      <button class="menu-item" data-action="noop"><span class="mi-icon">${ic('edit')}</span><span>Rename</span></button>
      <button class="menu-item" data-action="noop"><span class="mi-icon">${ic('hide')}</span><span>Hide folder<span class="mi-sub">Undo available in snackbar</span></span></button>
      <button class="menu-item danger" data-action="noop"><span class="mi-icon">${ic('trash')}</span><span>Delete<span class="mi-sub">Confirmation required</span></span></button>`;
    const stab = D.sortOptions.map(o => `<button class="menu-item" data-sort-option="${esc(o)}"><span class="mi-icon">${ic('sort')}</span><span>${esc(o)}</span>${s.sort === o ? `<span class="mi-check">${ic('check', 'ic-sm')}</span>` : ''}</button>`).join('');
    return `${statusbar()}<div class="appframe">${rail('library')}<div class="maincol">
        ${topbar({ title: 'Library', sub: `${D.folders.length} folders · ${D.videos.length} videos` })}
        <div class="scroll"><div class="lib-wrap">
          <div class="lib-layout">
            <div class="folder-list">${D.folders.map((f, i) => folderRow(f, i)).join('')}</div>
            <div class="video-section"><div class="section-head"><h2>Videos</h2></div>${D.videos.slice(0, 3).map(x => videoRow(x, { noMenu: true })).join('')}</div>
          </div>
        </div></div>
        ${tabbar('library')}
      </div></div>
      <div class="scrim" data-action="close-menu" aria-hidden="true"></div>
      <div class="sheet menu-sheet" role="dialog" aria-label="Menus">
        <div class="handle"></div>
        <div class="mtabs" role="tablist">
          <button role="tab" aria-selected="${tab === 'video'}" class="mtab ${tab === 'video' ? 'on' : ''}" data-menu-tab="video">Video options</button>
          <button role="tab" aria-selected="${tab === 'sort'}" class="mtab ${tab === 'sort' ? 'on' : ''}" data-menu-tab="sort">Sort · ${esc(s.sort)}</button>
          <button class="iconbtn" data-action="close-menu" aria-label="Close menu" style="margin-left:auto">${ic('close')}</button>
        </div>
        <div class="msheet-body">${tab === 'sort' ? stab : vtab}</div>
      </div>`;
  }

  function settings(s) {
    const on = k => s.settings[k] ? 'true' : 'false';
    const row = (icn, name, desc, right) => `<div class="set-row"><span class="set-ico">${ic(icn)}</span><span class="set-copy"><span class="set-name">${name}</span><span class="set-desc">${desc}</span></span>${right || ''}</div>`;
    const sw = k => `<button class="switch" role="switch" aria-checked="${on(k)}" data-toggle-switch="${k}" aria-label="${k}"></button>`;
    return shell('settings', '',
      `<div class="scroll"><div class="settings-wrap">
        <div class="settings-head">
          <div><h1>Settings</h1><div class="sub">SK PLAYER LIBRARY · LOCAL ONLY</div></div>
          <button class="iconbtn" data-nav="library" aria-label="Close settings">${ic('close')}</button>
        </div>
        <div class="set-title">APPEARANCE</div>
        <div class="set-card">
          <div class="set-row"><span class="set-ico">${ic('display')}</span><span class="set-copy"><span class="set-name">Theme</span><span class="set-desc">Light and dark are both first-class</span></span>
            <span class="theme-opts">
              <button class="${s.theme === 'light' ? 'on' : ''}" data-set="theme" data-value="light" aria-pressed="${s.theme === 'light'}">Light</button>
              <button class="${s.theme === 'dark' ? 'on' : ''}" data-set="theme" data-value="dark" aria-pressed="${s.theme === 'dark'}">Dark</button>
            </span>
          </div>
          ${row('grid', 'Compact metadata', 'Tighter rows and fewer secondary labels', sw('compact'))}
        </div>
        <div class="set-title">PLAYBACK</div>
        <div class="set-card">
          ${row('play', 'Resume playback', 'Remember position across player and Library', sw('resume'))}
          ${row('next', 'Auto-play next', 'Continue to the next queued video', sw('autoplay'))}
          ${row('audio', 'Background audio', 'Keep playing with the screen off', sw('background'))}
          ${row('settings', 'Gesture HUD', 'Brightness, volume and seek feedback', sw('hud'))}
        </div>
        <div class="set-title">LIBRARY</div>
        <div class="set-card">
          ${row('refresh', 'Refresh library', 'Scan the device for new videos', `<span style="color:var(--muted)">${ic('chev', 'ic-sm')}</span>`)}
          ${row('plus', 'Open video file', 'Play a file straight from storage', `<span style="color:var(--muted)">${ic('chev', 'ic-sm')}</span>`)}
          ${row('trash', 'Clear playback history', 'Remove resume positions from this device', `<span style="color:var(--muted)">${ic('chev', 'ic-sm')}</span>`)}
          ${row('eye', 'Show hidden folders', 'Hidden folders stay out of the way', sw('showHidden'))}
        </div>
        ${s.settings.showHidden ? `<div class="set-card" style="margin-top:8px"><div class="set-row"><span class="set-ico">${ic('folder')}</span><span class="set-copy"><span class="set-name">${D.hiddenFolder.name}</span><span class="set-desc">${vcount(D.hiddenFolder.count)} · ${D.hiddenFolder.size}</span></span><button class="btn small ghost" data-action="noop">Show</button></div></div>` : ''}
        <div class="set-title">NETWORK</div>
        <div class="set-card">
          ${row('globe', 'Network stream', 'Play a copied video link', `<span style="color:var(--muted)">${ic('chev', 'ic-sm')}</span>`)}
        </div>
        <div class="set-title">ABOUT</div>
        <div class="set-card">
          <div class="set-about"><span class="logo">SK</span><span class="set-copy"><span class="set-name">SK Player</span><span class="set-desc">Version 4.2.0-preview · Offline local player</span></span></div>
          ${row('info', 'Privacy, terms & licences', 'Offline by design — no account, no tracking', `<span style="color:var(--muted)">${ic('chev', 'ic-sm')}</span>`)}
        </div>
        <div class="set-foot">SK PLAYER 4.2 · BUILT FOR LOCAL MEDIA · KARISHAN SIVAKUMAR</div>
      </div></div>`);
  }

  function components(s) {
    const swatchVars = ['bg', 'surface', 'surface-2', 'text', 'muted', 'accent', 'accent-2', 'danger', 'ok'];
    return shell('settings', '',
      `<div class="scroll"><div class="comp-wrap">
        <div class="settings-head"><div><h1>Components</h1><div class="sub">REUSABLE TOKENS & PRIMITIVES · CONCEPT ${s.concept.toUpperCase()} · ${s.theme.toUpperCase()}</div></div><button class="iconbtn" data-nav="library" aria-label="Close components">${ic('close')}</button></div>
        <div class="comp-card" style="margin-top:12px">
          <h3>Colour tokens</h3>
          <div class="swatches">${swatchVars.map(v => `<div class="swatch"><i style="background:var(--${v})"></i>${v}</div>`).join('')}</div>
        </div>
        <div class="comp-card">
          <h3>Typography</h3>
          <div style="font-family:var(--font-serif);font-size:24px;font-weight:600;line-height:1.1">Display / 24 serif</div>
          <div style="font-size:20px;font-weight:700;margin-top:4px">Title / 20 bold</div>
          <div style="font-size:14px;margin-top:4px">Body / 14 regular — video titles and rows</div>
          <div style="font-size:11.5px;color:var(--muted);margin-top:4px">Meta / 11.5 muted — resolution, size, age</div>
          <div style="font-family:var(--font-mono);font-size:11px;margin-top:4px">MONO / 0:18:42 · 1080p · 1.2 GB</div>
        </div>
        <div class="comp-card">
          <h3>Buttons & chips</h3>
          <div class="comp-row"><button class="btn primary">${ic('play', 'ic-sm')} Resume</button><button class="btn">Play from start</button><button class="btn ghost">Share</button><button class="btn danger">Delete</button></div>
          <div class="comp-row" style="margin-top:10px"><span class="pill accent">Continue</span><span class="pill amber">Resume</span><span class="pill new">New</span><span class="pill">1080p</span><span class="pill mono">42:18</span></div>
        </div>
        <div class="comp-card">
          <h3>Inputs & toggles</h3>
          <div class="field">${ic('search', 'ic-sm')}<input placeholder="Search videos, folders…" aria-label="Sample search field"></div>
          <div class="comp-row" style="margin-top:10px;justify-content:space-between"><span style="font-size:13px">Background audio</span><button class="switch" role="switch" aria-checked="true" data-toggle-switch="background" aria-label="Background audio"></button></div>
          <div class="comp-row" style="margin-top:8px;justify-content:space-between"><span style="font-size:13px">Resume playback</span><button class="switch" role="switch" aria-checked="false" data-toggle-switch="resume" aria-label="Resume playback"></button></div>
        </div>
        <div class="comp-card">
          <h3>Video row & progress</h3>
          ${videoRow(D.videos[0])}
          <div class="progress" style="margin-top:6px"><i style="width:62%"></i></div>
          <div style="display:flex;flex-wrap:wrap;gap:8px;margin-top:10px"><span class="pill">${ic('check', 'ic-sm')} Selected</span><span class="pill">48 px target</span><span class="pill amber">Overlay ≥ 11 px</span></div>
        </div>
        <div class="comp-card">
          <h3>Sheet & menu items</h3>
          <div style="border:1px solid var(--line);border-radius:12px;overflow:hidden;background:var(--surface)">
            <div class="menu-item"><span class="mi-icon">${ic('play')}</span><span>Resume<span class="mi-sub">23:36 left</span></span></div>
            <div class="menu-item"><span class="mi-icon">${ic('share')}</span><span>Share</span></div>
            <div class="menu-item danger"><span class="mi-icon">${ic('trash')}</span><span>Delete</span></div>
          </div>
        </div>
        <div class="comp-card"><h3>Touch & motion</h3><div class="comp-row"><span class="pill">Min 48 × 48</span><span class="pill">Focus visible</span><span class="pill">Reduced motion</span><span class="pill">AA ≥ 4.5:1</span></div></div>
      </div></div>`);
  }

  function playback(s) {
    const list = D.videos;
    const v = list[(s.playIndex || 0) % list.length];
    const total = v.secs;
    const pos = Math.round(total * (s.seek !== undefined ? s.seek : 0.44));
    const tabs = s.drawer ? `<div class="ptabs" role="menu" aria-label="Player menu">
        ${['Play', 'Display', 'Audio', 'Subtitle', 'Tools', 'Help'].map((x, i) => `<div class="mrow" role="menuitem">${x}<span>${['Play from beginning', 'Aspect · Fit', 'Stereo · Default', 'English · Off', 'Equalizer · Sleep', 'Shortcuts · About'][i]}</span></div>`).join('')}
      </div>` : '';
    return `<div class="player ${s.chrome === false ? 'chrome-hidden' : ''}" data-screen="playback">
      <div class="video" data-action="toggle-chrome" aria-label="Video surface">
        <div class="video-frame ${v.art}">
          <div class="vf-plane"></div>
          <div class="vf-caption"><small>${esc(v.folderName)} · ${v.res}</small><strong>${esc(v.title)}</strong></div>
        </div>
      </div>
      <div class="topband">
        <button class="pbtn back" data-action="exit-playback" aria-label="Back">${ic('back')}</button>
        <div class="ptitle">${esc(v.title)}</div>
        <button class="pbtn" data-action="noop" aria-label="Playlist, 4 items">${ic('playlist')}</button>
        <span class="decoder">HW</span>
        <button class="pbtn" data-action="toggle-drawer" aria-label="More options">${ic('more')}</button>
      </div>
      ${tabs}
      <div class="bottomband">
        <div class="seekrow">
          <span class="clock" data-action="noop">${fmt(pos)}</span>
          <div class="seek" data-seek="1" role="slider" aria-label="Seek" aria-valuemin="0" aria-valuemax="${total}" aria-valuenow="${pos}" aria-valuetext="${fmt(pos)}">
            <div class="track"><div class="buffer"></div><div class="fill" style="width:${Math.round((s.seek !== undefined ? s.seek : 0.44) * 100)}%"></div><div class="thumb" style="left:${Math.round((s.seek !== undefined ? s.seek : 0.44) * 100)}%"></div></div>
          </div>
          <span class="clock">${v.dur}</span>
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

  Object.assign(window.Screens, { selection, menus, settings, components, playback });
})();

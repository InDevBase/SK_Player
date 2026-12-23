/* SK Player 4.2 — locked B2 screens: Settings + subpages, Network + StreamBoost, Components. */
(function () {
  const D = window.SKData;
  const { esc, ic, iconbtn, topbar, shell, videoRowHTML, fmtSec, sortedFolders } = window.SKShared;

  const CATS = [
    { nav: 'appearance', icon: 'palette', title: 'Appearance', sub: s => `${paletteOf(s).name} · ${s.theme === 'light' ? 'Light' : 'Dark'}` },
    { nav: 'playback-settings', icon: 'play', title: 'Playback', sub: s => `Resume · Auto-play · Background ${s.settings.backgroundAudio ? 'on' : 'off'}` },
    { nav: 'library-settings', icon: 'folder', title: 'Library', sub: () => 'Refresh library · Playback history' },
    { nav: 'hidden', icon: 'hide', title: 'Hidden folders', sub: s => s.hidden.length ? `${s.hidden.length} hidden folder${s.hidden.length === 1 ? '' : 's'}` : 'None hidden' },
    { nav: 'about', icon: 'info', title: 'About', sub: () => 'Version 4.2.0-preview' },
  ];
  function paletteOf(s) { return D.paletteThemes.find(p => p.id === s.palette) || D.paletteThemes[0]; }

  // ── Settings: compact category list ───────────────────────────
  function settingsMain(s) {
    const top = topbar({ title: 'Settings', sub: 'SK Player library · local only' });
    const scroll = `<div class="scroll"><div class="settings-page">
      <div class="set-group-title" style="margin-top:6px">Preferences</div>
      <div class="cat-list">
        ${CATS.map(c => `<button class="cat-row" data-nav="${c.nav}">
          <span class="set-ico">${ic(c.icon)}</span>
          <span class="set-copy"><span class="set-name">${esc(c.title)}</span><span class="set-desc">${esc(c.sub(s))}</span></span>
          ${ic('chev', 'ic-sm set-chev')}
        </button>`).join('')}
      </div>
      <div class="settings-foot">SK PLAYER 4.2 · BUILT FOR LOCAL MEDIA<br>KARISHAN SIVAKUMAR</div>
    </div></div>`;
    return shell(s, 'settings', top, scroll);
  }

  function subTop(s, title, sub) {
    return topbar({ title, sub, back: 'back-to-settings', backLabel: 'Back to settings' });
  }

  // ── Appearance ────────────────────────────────────────────────
  function appearance(s) {
    const pal = paletteOf(s);
    const top = subTop(s, 'Appearance', 'Theme & colour');
    const scroll = `<div class="scroll"><div class="settings-page">
      <div class="set-group-title">Theme mode</div>
      <div class="set-card">
        <div class="set-row">
          <span class="set-ico">${ic('display')}</span>
          <span class="set-copy"><span class="set-name">Theme</span><span class="set-desc">Choose light or dark</span></span>
          <span class="theme-opts">
            <button class="${s.theme === 'light' ? 'on' : ''}" data-set-theme="light" aria-pressed="${s.theme === 'light'}">Light</button>
            <button class="${s.theme === 'dark' ? 'on' : ''}" data-set-theme="dark" aria-pressed="${s.theme === 'dark'}">Dark</button>
          </span>
        </div>
      </div>
      <div class="set-group-title">Colour theme</div>
      <div class="theme-grid">
        ${D.paletteThemes.map(p => `<button class="theme-card ${s.palette === p.id ? 'on' : ''}" data-set-palette="${p.id}" aria-pressed="${s.palette === p.id}" aria-label="${p.name} colour theme">
          <span class="theme-swatch" aria-hidden="true"><i style="background:${p.light}"></i><i style="background:${p.dark}"></i></span>
          <span class="theme-card-text"><strong>${esc(p.name)}</strong><span>${esc(p.desc)}</span></span>
          ${s.palette === p.id ? ic('check', 'ic-sm') : ''}
        </button>`).join('')}
      </div>
      <p class="theme-note">B2 Blue is the approved default. Additional colour themes change only the accent colours — layout, playback chrome and contrast rules stay the same. Current: ${esc(pal.name)} · ${s.theme === 'light' ? 'Light' : 'Dark'}.</p>
      <div class="set-card" style="margin-top:14px">
        <div class="set-row">
          <span class="set-copy"><span class="set-name">Accent preview</span><span class="set-desc">Primary and secondary action colours</span></span>
          <span class="palette-preview"><i style="background:var(--accent)"></i><i style="background:var(--accent-2)"></i><i style="background:var(--surface-2)"></i></span>
        </div>
      </div>
    </div></div>`;
    return shell(s, 'settings', top, scroll);
  }

  // ── Playback settings ─────────────────────────────────────────
  function playbackSettings(s) {
    const top = subTop(s, 'Playback', 'Player behaviour');
    const scroll = `<div class="scroll"><div class="settings-page">
      <div class="set-group-title">Playback</div>
      <div class="set-card">
        <div class="set-row">
          <span class="set-ico">${ic('play')}</span>
          <span class="set-copy"><span class="set-name">Resume Playback</span><span class="set-desc">Start from the saved position in the player</span></span>
          <button class="switch" role="switch" aria-checked="${s.settings.resumePlayback}" data-toggle-setting="resumePlayback" aria-label="Resume Playback"></button>
        </div>
        <div class="set-row">
          <span class="set-ico">${ic('next')}</span>
          <span class="set-copy"><span class="set-name">Auto Play Next</span><span class="set-desc">Continue to the next video in the queue</span></span>
          <button class="switch" role="switch" aria-checked="${s.settings.autoPlayNext}" data-toggle-setting="autoPlayNext" aria-label="Auto Play Next"></button>
        </div>
        <div class="set-row">
          <span class="set-ico">${ic('audio')}</span>
          <span class="set-copy"><span class="set-name">Background audio</span><span class="set-desc">Keep playing with the screen off</span></span>
          <button class="switch" role="switch" aria-checked="${s.settings.backgroundAudio}" data-toggle-setting="backgroundAudio" aria-label="Background audio"></button>
        </div>
      </div>
      <div class="set-group-title">In the player</div>
      <div class="set-card">
        <div class="set-row">
          <span class="set-ico">${ic('play')}</span>
          <span class="set-copy"><span class="set-name">Player controls</span><span class="set-desc">Speed, aspect ratio, subtitles, audio tracks, sync, equalizer, sleep timer and gestures stay in the player menu — the approved playback interface is unchanged.</span></span>
        </div>
      </div>
    </div></div>`;
    return shell(s, 'settings', top, scroll);
  }

  // ── Library settings ──────────────────────────────────────────
  function librarySettings(s) {
    const top = subTop(s, 'Library', 'Maintenance');
    const scroll = `<div class="scroll"><div class="settings-page">
      <div class="set-group-title">Library</div>
      <div class="set-card">
        <button class="set-row" data-action="refresh-library" aria-label="Refresh library">
          <span class="set-ico">${ic('refresh')}</span>
          <span class="set-copy"><span class="set-name">Refresh library</span><span class="set-desc">Scan the device for new videos${s.lastRefreshed ? ' · ' + esc(s.lastRefreshed) : ''}</span></span>
          ${ic('chev', 'ic-sm set-chev')}
        </button>
        <button class="set-row" data-action="open-clear-history" aria-label="Clear playback history">
          <span class="set-ico">${ic('trash')}</span>
          <span class="set-copy"><span class="set-name">Clear playback history</span><span class="set-desc">Remove resume positions and watched marks from this device</span></span>
          ${ic('chev', 'ic-sm set-chev')}
        </button>
      </div>
      <p class="theme-note">Video files are never touched by refreshes or history clearing.</p>
    </div></div>`;
    return shell(s, 'settings', top, scroll);
  }

  // ── Hidden folders recovery ───────────────────────────────────
  function hidden(s) {
    const top = subTop(s, 'Hidden folders', s.hidden.length ? `${s.hidden.length} hidden` : 'None hidden');
    let body;
    if (!s.hidden.length) {
      body = `<div class="empty"><div class="big-ic">${ic('hide')}</div><h3>No hidden folders</h3><p>Folders you hide from the Home context menu appear here so you can restore them at any time.</p></div>`;
    } else {
      body = `<div class="hidden-list">
        ${s.hidden.map(f => `<div class="hidden-row">
          <span class="folder-art"><img src="${f.cover}" alt=""></span>
          <span class="set-copy"><span class="set-name">${esc(f.name)}</span><span class="set-desc">${f.count} videos · ${f.size}</span></span>
          <button class="btn ghost small" data-unhide-folder="${f.id}">Show</button>
        </div>`).join('')}
      </div>
      <div class="set-card" style="margin-top:12px">
        <button class="set-row" data-action="unhide-all" aria-label="Unhide all folders">
          <span class="set-ico">${ic('eye')}</span>
          <span class="set-copy"><span class="set-name">Unhide all folders</span><span class="set-desc">Restore ${s.hidden.length} hidden folder${s.hidden.length === 1 ? '' : 's'} to Home</span></span>
          ${ic('chev', 'ic-sm set-chev')}
        </button>
      </div>`;
    }
    const scroll = `<div class="scroll"><div class="settings-page">
      <p class="theme-note" style="margin-top:2px">Hidden folders are hidden from Home only — files are not encrypted, moved or deleted. Restore any folder individually or all at once.</p>
      ${body}
    </div></div>`;
    return shell(s, 'settings', top, scroll);
  }

  // ── About ─────────────────────────────────────────────────────
  function about(s) {
    const top = subTop(s, 'About', 'SK Player 4.2');
    const scroll = `<div class="scroll"><div class="settings-page">
      <div class="set-card">
        <div class="set-row" style="padding:14px 12px">
          <span class="set-ico" style="width:42px;height:42px;border-radius:10px;font-weight:800;font-size:14px">SK</span>
          <span class="set-copy"><span class="set-name" style="font-size:15px">SK Player</span><span class="set-desc">Version 4.2.0-preview · Offline local player</span></span>
        </div>
        <button class="set-row" data-action="open-legal" aria-label="Privacy, terms and licences">
          <span class="set-ico">${ic('info')}</span>
          <span class="set-copy"><span class="set-name">Privacy, terms &amp; licences</span><span class="set-desc">Offline by design — no account, no tracking</span></span>
          ${ic('chev', 'ic-sm set-chev')}
        </button>
      </div>
      <div class="set-group-title">Local first</div>
      <div class="set-card">
        <div class="set-row"><span class="set-copy"><span class="set-name">No account, no analytics, no ads in playback</span><span class="set-desc">Library, resume history, hidden folders and appearance settings stay on this device.</span></span></div>
      </div>
      <div class="settings-foot">SK PLAYER 4.2 · BUILT FOR LOCAL MEDIA<br>KARISHAN SIVAKUMAR</div>
    </div></div>`;
    return shell(s, 'settings', top, scroll);
  }

  // ── Network Stream (flagship) + SK StreamBoost ────────────────
  function network(s) {
    const top = topbar({ title: 'Network', sub: 'Stream any link' });
    const recent = s.recentStreams;
    const favs = s.favourites || recent.filter(x => x.fav);
    const favUrls = new Set(favs.map(x => x.url));
    const premium = s.entitlement === 'premium';
    const boost = s.settings.streamBoost;
    const proExt = s.settings.streamBoostProExtended;
    const proDisk = s.settings.streamBoostProDiskCache;
    const hintClass = s.urlError ? 'url-hint error' : 'url-hint';
    const hintText = s.urlError || 'Type or paste a video or stream URL.';
    const streamRow = (st, withRemove) => {
      const isFav = favUrls.has(st.url);
      return `<div class="stream-row-wrap">
        <button class="stream-open" data-play-stream="${st.id}" aria-label="Play ${esc(st.title)}">
          <span class="stream-play">${ic('play')}</span>
          <span class="stream-text"><span class="stream-title">${esc(st.title)}</span><span class="stream-sub">${esc(st.host)} · ${esc(st.kind)} · ${esc(st.lastPlayed)}</span></span>
        </button>
        ${iconbtn(isFav ? 'starFilled' : 'star', isFav ? 'Remove from favourites' : 'Add to favourites', `data-toggle-fav="${st.id}"`, isFav ? 'star-on' : '')}
        ${withRemove ? iconbtn('close', `Remove ${st.title} from recent streams`, `data-remove-stream="${st.id}"`) : ''}
      </div>`;
    };
    const scroll = `<div class="scroll"><div class="network-scroll">
      <p class="network-intro">Stream HLS, DASH, RTSP or direct video links.</p>
      <div class="url-panel">
        <label class="url-label" for="streamInput">Stream URL</label>
        <div class="field">
          ${ic('link', 'ic-sm')}
          <input id="streamInput" type="url" inputmode="url" placeholder="https://example.com/stream.m3u8" aria-label="Stream URL" value="${esc(s.urlInput || '')}" autocomplete="off">
          ${s.urlInput ? iconbtn('close', 'Clear URL', 'data-action="clear-url"') : ''}
        </div>
        <div class="url-actions">
          <button class="btn primary" data-action="play-url">${ic('play', 'ic-sm')} Play</button>
          <button class="btn ghost" data-action="paste-url">${ic('paste', 'ic-sm')} Paste</button>
        </div>
        <div class="${hintClass}" id="urlHint" role="status">${esc(hintText)}</div>
      </div>

      <div class="boost-panel" aria-label="SK StreamBoost">
        <div class="boost-row">
          <span class="set-ico">${ic('zap')}</span>
          <span class="boost-copy">
            <span class="boost-title-row"><span class="boost-title">StreamBoost</span><span class="pill accent">Optional</span></span>
            <span class="boost-sub">Smart adaptive buffering · Auto reconnect</span>
            <span class="boost-status">${ic(boost ? 'shield' : 'wifi')}${boost ? 'On — adapts to the network and reconnects automatically.' : 'Standard streaming by default — efficient, never artificially slowed.'}</span>
          </span>
          <button class="switch" role="switch" aria-checked="${boost}" data-toggle-setting="streamBoost" aria-label="StreamBoost"></button>
        </div>
        <div class="boost-row">
          <span class="set-ico">${ic('shield')}</span>
          <span class="boost-copy">
            <span class="boost-title-row"><span class="boost-title">StreamBoost Pro</span><span class="pill pro">PRO</span></span>
            <span class="boost-sub">Extended buffering · Disk caching</span>
            <span class="boost-status">${ic(premium ? 'check' : 'lock')}${premium ? 'Premium entitlement active — advanced options unlocked.' : 'Requires the existing Premium entitlement.'}</span>
          </span>
          ${premium ? '' : `<button class="btn ghost small" data-open-pro>Details</button>`}
        </div>
        ${premium ? `<div class="boost-pro-more">
          <div class="set-row">
            <span class="set-ico">${ic('zap')}</span>
            <span class="set-copy"><span class="set-name">Extended buffering</span><span class="set-desc">Larger adaptive forward window</span></span>
            <button class="switch" role="switch" aria-checked="${proExt}" data-toggle-setting="streamBoostProExtended" aria-label="Extended buffering"></button>
          </div>
          <div class="set-row">
            <span class="set-ico">${ic('database')}</span>
            <span class="set-copy"><span class="set-name">Disk cache</span><span class="set-desc">Bounded cache for reconnects &amp; seek-backs</span></span>
            <button class="switch" role="switch" aria-checked="${proDisk}" data-toggle-setting="streamBoostProDiskCache" aria-label="Disk cache"></button>
          </div>
        </div>` : ''}
      </div>
      <p class="boost-fine">Runs only while playback is active; stops buffering when playback stops. Respects battery saver, mobile data, RAM and storage — free streaming is never degraded. Limits and pricing follow benchmarks; no zero-buffering guarantee.</p>

      <div class="network-cols">
        <div>
          <div class="section-head"><h2>Recent streams</h2>${recent.length ? `<button class="link" data-action="clear-recents">Clear</button>` : ''}</div>
          ${recent.length ? `<div class="stream-list">${recent.map(x => streamRow(x, true)).join('')}</div>` : `<div class="empty" style="padding:24px 12px"><div class="big-ic">${ic('clock')}</div><h3>No recent streams</h3><p>Streams you play appear here.</p></div>`}
        </div>
        <div>
          <div class="section-head"><h2>Favourites</h2></div>
          ${favs.length ? `<div class="stream-list">${favs.map(x => streamRow(x, false)).join('')}</div>` : `<div class="empty" style="padding:24px 12px"><div class="big-ic">${ic('star')}</div><h3>No favourites yet</h3><p>Tap the star next to a stream to keep it here.</p></div>`}
        </div>
      </div>
    </div></div>`;
    return shell(s, 'network', top, scroll);
  }

  // ── Lab components board (not part of app navigation) ─────────
  function components(s) {
    const top = topbar({ title: 'Components', sub: 'B2 · reusable primitives' });
    const swatchVars = ['bg', 'surface', 'surface-2', 'text', 'muted', 'accent', 'accent-2', 'danger', 'ok'];
    const scroll = `<div class="scroll"><div class="comp-wrap">
      <div class="comp-card"><h3>Colour tokens · ${paletteOf(s).name} · ${s.theme}</h3>
        <div class="swatches">${swatchVars.map(v => `<div class="swatch"><i style="background:var(--${v})"></i>${v}</div>`).join('')}</div>
      </div>
      <div class="comp-card"><h3>Typography</h3>
        <div class="type-display">Display / 24 bold</div>
        <div class="type-title">Title / 18 bold</div>
        <div class="type-body">Body / 14 regular — media titles and rows</div>
        <div class="type-meta">Meta / 11 muted — resolution, CC, size</div>
      </div>
      <div class="comp-card"><h3>Buttons &amp; chips</h3>
        <div class="comp-row"><button class="btn primary">${ic('play', 'ic-sm')} Play</button><button class="btn ghost">Paste</button><button class="btn ghost small">Select</button></div>
        <div class="comp-row" style="margin-top:10px"><span class="pill accent">Optional</span><span class="pill pro">PRO</span><span class="pill new">NEW</span><span class="pill">1080p · CC EN</span></div>
      </div>
      <div class="comp-card"><h3>Inputs &amp; switches</h3>
        <div class="field">${ic('link', 'ic-sm')}<input placeholder="https://example.com/stream.m3u8" aria-label="Sample URL"></div>
        <div class="comp-row" style="margin-top:10px;justify-content:space-between"><span style="font-size:13px">StreamBoost</span><button class="switch" role="switch" aria-checked="true" disabled aria-label="Sample StreamBoost switch"></button></div>
      </div>
      <div class="comp-card"><h3>Media row</h3>${videoRowHTML(s, s.videos[0])}</div>
      <div class="comp-card"><h3>Touch &amp; motion</h3>
        <div class="comp-row"><span class="pill">48 px targets</span><span class="pill">Focus visible</span><span class="pill">Reduced motion</span><span class="pill">AA text</span></div>
      </div>
      <p class="theme-note">Lab-only board. In the app, navigation is exactly Home, Network and Settings; no Components entry exists in the native app.</p>
    </div></div>`;
    return shell(s, 'home', top, scroll);
  }

  Object.assign(window.Screens, {
    settings: settingsMain,
    appearance,
    'playback-settings': playbackSettings,
    'library-settings': librarySettings,
    hidden,
    about,
    network,
    components,
  });
})();

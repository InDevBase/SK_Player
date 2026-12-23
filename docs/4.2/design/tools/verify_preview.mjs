#!/usr/bin/env node
// End-to-end interaction + responsive verification for the locked B2 design-lab preview.
// Uses only Node >= 22 built-ins (fetch + WebSocket) and the installed Chromium binary.
// Usage: node verify_preview.mjs --url "https://..." [--out report.json]
import { spawn } from 'node:child_process';
import { mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const args = process.argv.slice(2);
const arg = n => { const i = args.indexOf(n); return i >= 0 ? args[i + 1] : null; };
const URL_TO_TEST = arg('--url');
const OUT = arg('--out');
if (!URL_TO_TEST) { console.error('missing --url'); process.exit(2); }
const CHROME = process.env.CHROME_BIN || '/home/ubuntu/.cache/ms-playwright/chromium-1259/chrome-linux-arm64/chrome';
const PORT = 9300 + Math.floor(Math.random() * 500);
const profile = mkdtempSync(join(tmpdir(), 'sk-preview-verify-'));
const chrome = spawn(CHROME, ['--headless=new', '--no-sandbox', '--disable-gpu', '--hide-scrollbars',
  `--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`, '--window-size=1280,900', 'about:blank'], { stdio: 'ignore' });

const results = [];
const check = (name, ok, detail = '') => { results.push({ name, ok: !!ok, detail: String(detail).slice(0, 420) }); console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' — ' + detail : ''}`); };
const sleep = ms => new Promise(r => setTimeout(r, ms));

async function connect() {
  for (let i = 0; i < 80; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json();
      const page = list.find(t => t.type === 'page');
      if (page) return page.webSocketDebuggerUrl;
    } catch {}
    await sleep(150);
  }
  throw new Error('CDP not ready');
}

let ws, seq = 0; const pending = new Map(); const pageErrors = []; const externalRequests = new Set();
function send(method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = ++seq;
    pending.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params }));
  });
}
async function evalJS(body) {
  const r = await send('Runtime.evaluate', { expression: `(async () => { ${body} })()`, returnByValue: true, awaitPromise: true });
  if (r.exceptionDetails) throw new Error('JS: ' + (r.exceptionDetails.exception?.description || r.exceptionDetails.text));
  return r.result.value;
}
async function waitApp() {
  for (let i = 0; i < 60; i++) {
    const ready = await evalJS(`return document.readyState === 'complete' && !!document.querySelector('#device .screen, #device .player') && document.querySelectorAll('.studio-screens button').length >= 12`).catch(() => false);
    if (ready) return true;
    await sleep(120);
  }
  return false;
}
async function open(url) { await send('Page.navigate', { url }); return waitApp(); }
const click = sel => evalJS(`const el = document.querySelector(${JSON.stringify(sel)}); if (!el) throw new Error('missing selector ${sel}'); el.click(); return true;`);
const text = sel => evalJS(`const el = document.querySelector(${JSON.stringify(sel)}); return el ? el.textContent.replace(/\\s+/g,' ').trim() : null;`);
const screenIs = s => evalJS(`const el = document.querySelector('#device .screen, #device .player'); return el && (el.dataset.screen === ${JSON.stringify(s)} || !!el.closest('.screen[data-screen=${JSON.stringify(s)}]'));`);
const count = sel => evalJS(`return document.querySelectorAll(${JSON.stringify(sel)}).length;`);
const setInput = (sel, value) => evalJS(`const i = document.querySelector(${JSON.stringify(sel)}); if (!i) throw new Error('missing input'); i.value = ${JSON.stringify(value)}; i.dispatchEvent(new Event('input', { bubbles: true })); return true;`);

async function main() {
  ws = new WebSocket(await connect());
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  ws.onmessage = ev => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) { const p = pending.get(m.id); pending.delete(m.id); m.error ? p.reject(new Error(m.error.message)) : p.resolve(m.result); }
    else if (m.method === 'Runtime.exceptionThrown') pageErrors.push(m.params.exceptionDetails?.exception?.description || m.params.exceptionDetails?.text);
    else if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') pageErrors.push(m.params.args?.map(a => a.value).join(' '));
    else if (m.method === 'Network.requestWillBeSent') {
      const u = m.params.request.url;
      try { if (/^https?:/i.test(u) && new URL(u).hostname !== new URL(URL_TO_TEST).hostname) externalRequests.add(u); } catch {}
    }
  };
  await send('Page.enable'); await send('Runtime.enable'); await send('Network.enable');

  check('load preview', await open(URL_TO_TEST), URL_TO_TEST);
  check('no page JS errors on load', pageErrors.length === 0, pageErrors.join('; '));
  check('no external network requests', externalRequests.size === 0, [...externalRequests].join(', '));

  // ── Navigation shell + Home ──────────────────────────────────
  check('exactly three bottom tabs: Home, Network, Settings', await evalJS(`const tabs=[...document.querySelectorAll('#device .tabbar .tab')].map(t=>t.textContent.replace(/\\s+/g,' ').trim()); return tabs.length===3 && tabs.join('|')==='Home|Network|Settings';`));
  check('no Library page or duplicate nav tab', await evalJS(`return ![...document.querySelectorAll('#device .tabbar .tab, #device .rail-btn')].some(t => /library/i.test(t.textContent));`));
  check('Home shows device video folders only (4 folders)', (await screenIs('home')) && (await count('#device .folder-card')) === 4);
  const homeText = await text('#device .screen');
  check('Home removes Continue Watching, Recent Videos and mini-player', !/continue watching|recent videos|mini-player/i.test(homeText));
  check('folder thumbnail images are real and loaded', await evalJS(`const imgs=[...document.querySelectorAll('#device .folder-card-art img')]; return imgs.length===4 && imgs.every(i=>i.complete && i.naturalWidth>0);`));
  check('Home keeps SK logo, title, Search, Sort and View controls', await evalJS(`return !!document.querySelector('#device .topbar .brandmark') && document.querySelector('#device .topbar h1').textContent==='SK Player' && !!document.querySelector('#device [data-nav="search"]') && !!document.querySelector('#device [data-open-sort]') && !!document.querySelector('#device [data-action="toggle-view"]');`));
  check('folder count grammar ("1 video")', homeText.includes('1 video') && !homeText.includes('1 videos'));

  // View control
  await click('#device [data-action="toggle-view"]');
  check('View control switches folders to list layout', (await count('#device .folder-grid.list-view .folder-row')) === 4 && (await count('#device .folder-card')) === 0);
  await click('#device [data-action="toggle-view"]');
  check('View control returns to grid layout', (await count('#device .folder-card')) === 4);

  // Lab palette/theme/device controls
  await click('[data-lab="palette"][data-value="emerald"]');
  check('colour theme Emerald changes accent only', await evalJS(`return document.documentElement.dataset.palette==='emerald' && getComputedStyle(document.documentElement).getPropertyValue('--accent').trim().toLowerCase()==='#5eead4';`));
  await click('[data-lab="palette"][data-value="b2"]');
  check('default B2 Blue palette restores brand cyan', await evalJS(`return document.documentElement.dataset.palette==='b2' && getComputedStyle(document.documentElement).getPropertyValue('--accent').trim().toLowerCase()==='#43b5ff';`));
  await click('[data-lab="theme"][data-value="light"]');
  check('theme switches to light (white background)', await evalJS(`return document.documentElement.dataset.theme==='light' && getComputedStyle(document.documentElement).getPropertyValue('--bg').trim().toLowerCase()==='#ffffff';`));
  await click('[data-lab="theme"][data-value="dark"]');
  check('theme switches to dark (charcoal background)', await evalJS(`return document.documentElement.dataset.theme==='dark' && getComputedStyle(document.documentElement).getPropertyValue('--bg').trim().toLowerCase()==='#101418';`));
  await click('[data-lab="device"][data-value="tablet"]');
  check('tablet layout uses navigation rail and hides tab bar', await evalJS(`return document.documentElement.dataset.device==='tablet' && getComputedStyle(document.querySelector('#device .rail')).display==='flex' && getComputedStyle(document.querySelector('#device .tabbar')).display==='none';`));
  await click('[data-lab="device"][data-value="phone"]');
  check('phone layout restores bottom tabs', await evalJS(`return document.documentElement.dataset.device==='phone' && getComputedStyle(document.querySelector('#device .rail')).display==='none' && getComputedStyle(document.querySelector('#device .tabbar')).display==='flex';`));

  // ── Search ──────────────────────────────────────────────────
  await click('#device [data-nav="search"]');
  check('Search opens from Home control', await screenIs('search') && !!(await evalJS(`return !!document.querySelector('#searchInput')`)));
  check('Search empty prompt shown', (await text('#device .search-body')).includes('Search your library'));
  await setInput('#searchInput', 'signal');
  check('Search filters by title live', (await text('#device .search-body')).includes('Signal Lost · S02E04') && (await text('#device .search-body')).includes('2 results'));
  await setInput('#searchInput', 'zzzz');
  check('Search shows no-results state', (await text('#device .search-body')).includes('No matches'));
  await setInput('#searchInput', '');
  await click('#device [data-search-chip="Movies"]');
  check('Search chip filters by real folder name', (await evalJS(`return document.querySelector('#searchInput').value`)) === 'Movies' && (await text('#device .search-body')).includes('3 results'));
  await click('#device [data-action="search-back"]');
  check('Search back returns to Home', await screenIs('home'));

  // ── Global sort separate from item actions ──────────────────
  await click('#device [data-open-sort]');
  check('Sort opens dedicated global sort sheet', (await text('#device .sheet .sheet-title')) === 'Sort folders & videos' && (await count('#device .sheet [data-sort-option]')) === 5);
  check('Sort sheet contains no item actions', await evalJS(`const t=document.querySelector('#device .sheet').textContent; return !/Hide folder|Resume|Video details|Share/i.test(t);`));
  await click('#device [data-sort-option="Name A–Z"]');
  check('Sort applies to folders immediately', (await text('#device .folder-card-name')) === 'Camera' && (await count('#device .sheet')) === 0);
  await click('#device [data-open-sort]');
  await click('#device [data-sort-option="Newest first"]');
  check('Sort restores Newest first', (await text('#device .folder-card-name')) === 'Movies');

  // ── Folder screen + video context menu ──────────────────────
  await click('#device [data-open-folder="movies"]');
  check('Folder opens with real videos', (await screenIs('folder')) && (await text('#device .topbar h1')) === 'Movies' && (await count('#device .vrow')) === 3);
  const folderText = await text('#device .video-list');
  check('video rows prioritise title, duration, resolution, subtitles, resume & actions',
    folderText.includes('Monsoon Letters') && folderText.includes('42:18') && folderText.includes('1080p') &&
    folderText.includes('CC EN') && folderText.includes('1.2 GB') && folderText.includes('23:36 left') &&
    folderText.includes('EN, HI'));
  await click('#device [data-video-menu="v1"]');
  check('Video context menu uses approved B2 sheet styling', (await text('#device .sheet .sheet-title')) === 'Video options' && (await count('#device .sheet .mi-header')) === 1);
  const vMenuText = await text('#device .sheet');
  check('Video menu actions preserved (incl. Rename, Hide folder, Delete)', vMenuText.includes('Resume') && vMenuText.includes('Play from beginning') && vMenuText.includes('Video details') && vMenuText.includes('Share') && vMenuText.includes('Rename') && vMenuText.includes('Hide folder') && vMenuText.includes('Delete'));
  check('Video menu is separate from sort options', (await count('#device .sheet [data-sort-option]')) === 0 && !vMenuText.includes('Sort'));
  await click('#device [data-video-details="v1"]');
  check('Video details shows real metadata', (await text('#device .sheet')).includes('1080p') && (await text('#device .sheet')).includes('CC EN') && (await text('#device .sheet')).includes('42:18'));
  await click('#device [data-close-sheet]');
  check('Sheet closes back to Folder', (await count('#device .sheet')) === 0 && (await screenIs('folder')));

  // Rename / Hide folder / Delete from video context menu with safe confirmation
  await click('#device [data-video-menu="v3"]');
  await click('#device [data-rename-video="v3"]');
  check('Rename opens filename sheet', (await text('#device .sheet .sheet-title')) === 'Rename video' && (await evalJS(`return document.querySelector('#renameInput').value`)) === 'Atlas of Dust');
  await evalJS(`const i=document.querySelector('#renameInput'); i.value='Atlas of Dust IMAX'; return true;`);
  await click('#device [data-confirm-rename="v3"]');
  check('Rename updates the video title', (await count('#device .sheet')) === 0 && (await text('#device .video-list')).includes('Atlas of Dust IMAX'));
  await click('#device [data-video-menu="v2"]');
  await click('#device [data-delete-video="v2"]');
  check('Delete opens destructive confirmation', (await text('#device .sheet .sheet-title')) === 'Delete video?' && (await text('#device .sheet')).includes('cannot be undone'));
  await click('#device [data-close-sheet]');
  check('Cancel keeps the video', (await text('#device .video-list')).includes('Night Market'));
  await click('#device [data-video-menu="v3"]');
  await click('#device [data-delete-video="v3"]');
  await click('#device [data-confirm-delete="v3"]');
  check('Confirmed delete removes video and updates folder count', (await count('#device .vrow')) === 2 && !(await text('#device .video-list')).includes('Atlas of Dust') && (await text('#device .topbar .sub')).includes('2 videos'));
  await click('#device [data-video-menu="v2"]');
  await click('#device [data-hide-video-folder="v2"]');
  check('Hide folder from video menu is explicit and returns Home with Undo', (await screenIs('home')) && (await count('#device .folder-card')) === 3 && (await text('#device .snackbar')).includes('"Movies" hidden'));
  await click('#device [data-action="undo-hide"]');
  check('Undo restores folder hidden from video menu', (await count('#device .folder-card')) === 4);
  await click('#device [data-open-folder="movies"]');
  check('Folder reopens with remaining videos', (await screenIs('folder')) && (await count('#device .vrow')) === 2);

  // ── Local video playback (approved interface preserved) ─────
  await click('#device [data-play-video="v1"]');
  check('Folder video opens preserved player', (await screenIs('playback')) && (await text('#device .ptitle')) === 'Monsoon Letters');
  check('playback chrome preserved (6-slot transport, 2 clocks, drawer toggle)', await evalJS(`return document.querySelectorAll('#device .player .transport .slot').length===6 && document.querySelectorAll('#device .player .seekrow .clock').length===2 && !!document.querySelector('#device [data-action="toggle-drawer"]') && !!document.querySelector('#device [aria-label="Playlist"]');`));
  await click('#device [data-action="toggle-play"]');
  check('play/pause toggles', (await evalJS(`return document.querySelector('#device [data-action="toggle-play"]').getAttribute('aria-label')`)) === 'Play');
  await click('#device .video');
  check('tap video hides chrome', await evalJS(`return document.querySelector('#device .player').classList.contains('chrome-hidden')`));
  await click('#device .video');
  check('second tap restores chrome', await evalJS(`return !document.querySelector('#device .player').classList.contains('chrome-hidden')`));
  await click('#device [data-action="toggle-drawer"]');
  check('overflow opens 6-row player drawer', (await count('#device .ptabs .mrow')) === 6);
  await click('#device [data-action="next"]');
  check('next changes queue item', (await text('#device .ptitle')) === 'Night Market');
  await click('#device [data-action="prev"]');
  check('previous returns to first item', (await text('#device .ptitle')) === 'Monsoon Letters');
  await evalJS(`const el = document.querySelector('#device [data-seek]'); const r = el.getBoundingClientRect(); el.dispatchEvent(new MouseEvent('click', { bubbles: true, clientX: r.left + r.width * 0.75, clientY: r.top + r.height / 2 })); return true;`);
  check('seek bar click updates fill to 75%', (await evalJS(`return document.querySelector('#device .seek .fill').style.width`)) === '75%');
  await click('#device [data-action="exit-playback"]');
  check('back exits playback to Folder', await screenIs('folder'));
  await click('#device [data-action="folder-back"]');
  check('Back to folders returns Home', await screenIs('home'));

  // ── Folder context menu: three-dot + long-press, explicit hide ──
  await click('#device [data-folder-menu="series"]');
  check('Folder three-dot opens folder context menu', (await text('#device .sheet .sheet-title')) === 'Folder options' && (await text('#device .sheet')).includes('Open folder') && (await text('#device .sheet')).includes('Hide folder'));
  check('opening menu does not auto-hide the folder', (await count('#device .folder-card')) === 4);
  await click('#device [data-close-sheet]');
  await evalJS(`const el=document.querySelector('#device [data-open-folder="downloads"]'); el.dispatchEvent(new PointerEvent('pointerdown',{bubbles:true,clientX:20,clientY:20,pointerType:'touch',button:0})); await new Promise(r=>setTimeout(r, 650)); return true;`);
  check('Long press opens the same folder context menu', (await text('#device .sheet .sheet-title')) === 'Folder options' && (await text('#device .sheet')).includes('Downloads'));
  check('Long press never hides automatically', (await count('#device .folder-card')) === 4);
  await click('#device [data-hide-folder="downloads"]');
  check('Hide folder is explicit from the context menu', (await count('#device .folder-card')) === 3 && (await text('#device .snackbar')).includes('"Downloads" hidden'));
  await click('#device [data-action="undo-hide"]');
  check('Undo restores the hidden folder', (await count('#device .folder-card')) === 4);

  // Hide via menu + Settings hidden-folder recovery
  await click('#device [data-folder-menu="series"]');
  await click('#device [data-hide-folder="series"]');
  check('folder hidden from Home via explicit action', (await count('#device .folder-card')) === 3);
  await click('#device [data-tab="settings"]');
  check('Settings shows compact categories', await evalJS(`const t=document.querySelector('#device .screen').textContent; return ['Appearance','Playback','Library','Hidden folders','About'].every(x=>t.includes(x)) && !/Open video file|Show hidden folders|Network stream/i.test(t);`));
  await click('#device [data-nav="hidden"]');
  check('Hidden folders page retains recovery', (await text('#device .settings-page')).includes('Series') && (await text('#device .settings-page')).includes('Show'));
  await click('#device [data-unhide-folder="series"]');
  check('Show restores a folder from Hidden folders', await evalJS(`const t=document.querySelector('#device .settings-page').textContent; return !t.includes('Series') && t.includes('Private');`), await text('#device .settings-page'));
  await click('#device [data-action="back-to-settings"]');
  await click('#device [data-tab="home"]');
  check('Home shows restored folder again (still-hiding Private stays hidden)', (await count('#device .folder-card')) === 4 && (await text('#device .home-scroll')).includes('Series') && !(await text('#device .home-scroll')).includes('Private'));
  await click('#device [data-folder-menu="camera"]');
  await click('#device [data-hide-folder="camera"]');
  await click('#device [data-tab="settings"]');
  await click('#device [data-nav="hidden"]');
  await click('#device [data-action="unhide-all"]');
  check('Unhide all folders restores everything', (await text('#device .settings-page')).includes('No hidden folders'));
  await click('#device [data-action="back-to-settings"]');
  await click('#device [data-tab="home"]');
  check('Unhide all restores every folder to Home (incl. sampled Private)', (await count('#device .folder-card')) === 5 && (await text('#device .home-scroll')).includes('Private'), `cards=${await count('#device .folder-card')}`);

  // ── Settings subpages ───────────────────────────────────────
  await click('#device [data-tab="settings"]');
  check('Settings main page has no Open Video File, metadata toggles or global Show Hidden toggle', await evalJS(`const t=document.querySelector('#device .screen').textContent; return !/Open video file|Compact metadata|Show hidden folders/i.test(t);`));
  await click('#device [data-nav="appearance"]');
  check('Appearance has 4 colour themes with B2 Blue default selected', (await count('#device .theme-card')) === 4 && (await evalJS(`return document.querySelector('#device .theme-card.on').textContent.includes('B2 Blue')`)));
  await click('#device [data-set-theme="light"]');
  check('Appearance switches to light theme', await evalJS(`return document.documentElement.dataset.theme==='light'`));
  await click('#device [data-set-palette="emerald"]');
  check('Appearance applies Emerald palette live', await evalJS(`return document.documentElement.dataset.palette==='emerald' && getComputedStyle(document.documentElement).getPropertyValue('--accent').trim().toLowerCase()==='#0f766e'`));
  await click('#device [data-set-palette="b2"]');
  await click('#device [data-set-theme="dark"]');
  check('Appearance restores B2 Blue / Dark', await evalJS(`return document.documentElement.dataset.palette==='b2' && document.documentElement.dataset.theme==='dark'`));
  await click('#device [data-action="back-to-settings"]');
  await click('#device [data-nav="playback-settings"]');
  check('Playback settings restore Resume Playback and Auto Play Next controls', await evalJS(`return document.querySelector('#device [data-toggle-setting="resumePlayback"]').getAttribute('aria-checked')==='true' && document.querySelector('#device [data-toggle-setting="autoPlayNext"]').getAttribute('aria-checked')==='true' && !!document.querySelector('#device [data-toggle-setting="backgroundAudio"]');`));
  await click('#device [data-toggle-setting="resumePlayback"]');
  check('Resume Playback toggles off', (await evalJS(`return document.querySelector('#device [data-toggle-setting="resumePlayback"]').getAttribute('aria-checked')`)) === 'false');
  await click('#device [data-toggle-setting="resumePlayback"]');
  await click('#device [data-toggle-setting="autoPlayNext"]');
  check('Auto Play Next toggles off', (await evalJS(`return document.querySelector('#device [data-toggle-setting="autoPlayNext"]').getAttribute('aria-checked')`)) === 'false');
  await click('#device [data-toggle-setting="autoPlayNext"]');
  await click('#device [data-toggle-setting="backgroundAudio"]');
  check('Playback settings background audio toggle works', (await evalJS(`return document.querySelector('#device [data-toggle-setting="backgroundAudio"]').getAttribute('aria-checked')`)) === 'false');
  await click('#device [data-toggle-setting="backgroundAudio"]');
  await click('#device [data-action="back-to-settings"]');
  await click('#device [data-nav="library-settings"]');
  check('Library settings has Refresh and Clear history, no Open video file', await evalJS(`const t=document.querySelector('#device .settings-page').textContent; return t.includes('Refresh library') && t.includes('Clear playback history') && !/Open video file/i.test(t);`));
  await click('#device [data-action="open-clear-history"]');
  check('Clear history requires confirmation', (await text('#device .sheet .sheet-title')) === 'Clear playback history?');
  await click('#device [data-confirm-clear-history]');
  check('Clear history confirmation completes', (await count('#device .sheet')) === 0);
  await click('#device [data-action="back-to-settings"]');
  await click('#device [data-nav="about"]');
  check('About shows 4.2.0-preview', (await text('#device .settings-page')).includes('Version 4.2.0-preview'));
  await click('#device [data-action="open-legal"]');
  check('About opens Privacy, terms & licences', (await text('#device .sheet')).includes('Privacy, terms & licences'));
  await click('#device [data-close-sheet]');
  await click('#device [data-action="back-to-settings"]');
  await click('#device [data-tab="network"]');

  // ── Network + StreamBoost ────────────────────────────────────
  check('Network tab is a dedicated page with URL input, Paste, Play', (await screenIs('network')) && !!(await evalJS(`return !!document.querySelector('#streamInput') && !!document.querySelector('#device [data-action="paste-url"]') && !!document.querySelector('#device [data-action="play-url"]')`)));
  check('Network has Recent streams and Favourites', (await count('#device .stream-list')) >= 2 && (await text('#device .screen')).includes('Recent streams') && (await text('#device .screen')).includes('Favourites'));
  await setInput('#streamInput', 'not a url');
  await click('#device [data-action="play-url"]');
  check('Network validates malformed URL', (await text('#device #urlHint')).includes('Enter a valid http(s) or rtsp URL') && (await screenIs('network')));
  await click('#device [data-action="paste-url"]');
  check('Paste fills the URL field', (await evalJS(`return document.querySelector('#streamInput').value`)).startsWith('https://test-streams.mux.dev/'));
  await click('#device [data-action="play-url"]');
  check('Network Play opens preserved playback interface', (await screenIs('playback')) && (await text('#device .ptitle')) === 'Mux HLS Test Stream' && (await count('#device .player .transport .slot')) === 6, `screen=${await screenIs('playback')} title=${await text('#device .ptitle')} slots=${await count('#device .player .transport .slot')} hint=${await text('#device #urlHint')}`);
  await click('#device [data-action="exit-playback"]');
  check('Back from network playback returns to Network', await screenIs('network'));
  check('Played stream appears in Recent streams', (await text('#device .stream-list')).includes('Mux HLS Test Stream'));
  await click('#device [data-toggle-fav="s2"]');
  const favCount1 = await count('#device .network-cols > div:nth-child(2) .stream-row-wrap');
  check('Favourite toggle adds a stream to Favourites', favCount1 === 2, `${favCount1} favourites`);
  await click('#device [data-toggle-fav="s2"]');
  const favCount2 = await count('#device .network-cols > div:nth-child(2) .stream-row-wrap');
  check('Favourite toggle removes it again', favCount2 === 1);
  await click('#device [data-remove-stream="s2"]');
  check('Recent stream remove works', !(await text('#device .network-cols > div:nth-child(1)')).includes('Tears of Steel'));
  await click('#device [data-action="clear-recents"]');
  check('Clear recents keeps favourites intact', (await text('#device .network-cols > div:nth-child(1)')).includes('No recent streams') && (await text('#device .network-cols > div:nth-child(2)')).includes('Mux HLS Test Stream'));
  await click('#device .network-cols > div:nth-child(2) [data-play-stream="s1"]');
  check('Favourite stream plays from Favourites', (await screenIs('playback')));
  await click('#device [data-action="exit-playback"]');
  check('Played favourite returns to recents list', (await text('#device .network-cols > div:nth-child(1)')).includes('Mux HLS Test Stream'));

  // StreamBoost standard default + optional toggle
  check('StreamBoost is optional and off by default (efficient standard streaming)', (await evalJS(`return document.querySelector('#device [data-toggle-setting="streamBoost"]').getAttribute('aria-checked')==='false'`)) && (await text('#device .boost-panel')).includes('Standard streaming by default'));
  await click('#device [data-toggle-setting="streamBoost"]');
  check('StreamBoost toggle enables adaptive buffering + auto reconnect', (await evalJS(`return document.querySelector('#device [data-toggle-setting="streamBoost"]').getAttribute('aria-checked')==='true'`)) && (await text('#device .boost-panel')).includes('adapts to the network and reconnects automatically'));
  await click('#device [data-toggle-setting="streamBoost"]');
  check('StreamBoost can be switched off again', (await evalJS(`return document.querySelector('#device [data-toggle-setting="streamBoost"]').getAttribute('aria-checked')==='false'`)));
  check('Free entitlement keeps Pro locked behind existing Premium entitlement', (await text('#device .boost-panel')).includes('Requires the existing Premium entitlement') && (await count('#device [data-toggle-setting="streamBoostProExtended"]')) === 0);
  await click('#device [data-open-pro]');
  const proText = await text('#device .sheet');
  check('StreamBoost Pro sheet explains architecture without pricing or zero-buffer promise',
    proText.includes('Extended buffering') && proText.includes('Disk cache') && proText.includes('active Premium entitlement') &&
    proText.includes('stops buffering when playback stops') && proText.includes('not finalised') && proText.includes('benchmarks') &&
    proText.includes('cannot guarantee zero buffering') &&
    !/\$\s?\d|€\s?\d|₹\s?\d|price\s*[:=]/i.test(proText), proText.slice(0,240));
  check('Pro sheet has no internal class names in user-facing copy', !/MonetizationBridge|Entitlement\.ACTIVE/.test(proText));
  await click('#device [data-close-sheet]');
  await click('[data-lab="entitlement"][data-value="premium"]');
  check('Premium entitlement unlocks Pro options', (await text('#device .boost-panel')).includes('Premium entitlement active') && (await count('#device [data-toggle-setting="streamBoostProExtended"]')) === 1 && (await count('#device [data-toggle-setting="streamBoostProDiskCache"]')) === 1);
  await click('#device [data-toggle-setting="streamBoostProExtended"]');
  await click('#device [data-toggle-setting="streamBoostProDiskCache"]');
  check('Pro extended buffering and disk cache toggles work', await evalJS(`return document.querySelector('#device [data-toggle-setting="streamBoostProExtended"]').getAttribute('aria-checked')==='true' && document.querySelector('#device [data-toggle-setting="streamBoostProDiskCache"]').getAttribute('aria-checked')==='true';`));
  await click('[data-lab="entitlement"][data-value="free"]');
  check('Free entitlement relocks Pro cleanly', (await count('#device [data-toggle-setting="streamBoostProExtended"]')) === 0 && (await text('#device .boost-panel')).includes('Requires the existing Premium entitlement'));

  // ── Components lab + clear history check ─────────────────────
  await click('.studio-screens [data-screen="components"]');
  check('Components board renders reusable primitives', (await count('#device .comp-card')) >= 6);
  await click('#device [data-tab="home"]');
  await click('#device [data-open-folder="movies"]');
  const cleanList = await text('#device .video-list');
  check('Cleared playback history removed resume progress', cleanList !== null && !cleanList.includes('left'), cleanList === null ? `screen=${await screenIs('home')}/${await screenIs('folder')} body=${(await text('#device'))?.slice(0,160)}` : cleanList.slice(0,120));
  await click('#device [data-action="folder-back"]');
  check('returned Home before mobile checks', await screenIs('home'));

  // ── Mobile responsiveness (360×640 and 320×568) ───────────────
  for (const [w, h] of [[360, 640], [320, 568]]) {
    await send('Emulation.setDeviceMetricsOverride', { width: w, height: h, deviceScaleFactor: 2, mobile: true });
    check(`mobile ${w}×${h} reloads`, await open(URL_TO_TEST));
    const m = await evalJS(`const d=document.documentElement, dev=document.querySelector('#device'), bar=document.querySelector('.studio-bar'), shell=document.querySelector('#deviceShell'); const r=shell.getBoundingClientRect(); return { sw:d.scrollWidth, iw:innerWidth, barH:bar.getBoundingClientRect().height, devW:dev.getBoundingClientRect().width, devH:dev.getBoundingClientRect().height, bottom:r.bottom, vh:innerHeight, tabDisplay:getComputedStyle(document.querySelector('#device .tabbar')).display, notesDisplay:getComputedStyle(document.querySelector('.notes')).display };`);
    check(`mobile ${w}×${h} no horizontal page overflow`, m.sw <= m.iw + 1, `scrollWidth=${m.sw} innerWidth=${m.iw}`);
    check(`mobile ${w}×${h} device fills space below compact lab bar`, m.devW <= w + 1 && m.devW >= w - 2 && m.bottom <= m.vh + 1 && m.barH > 0, `dev=${m.devW}×${m.devH} bar=${m.barH}`);
    check(`mobile ${w}×${h} keeps 3 reachable tabs and hides background notes`, m.tabDisplay === 'flex' && m.notesDisplay === 'none' && (await count('#device .tabbar .tab')) === 3);
    check(`mobile ${w}×${h} Home folder grid fits`, (await count('#device .folder-card')) === 4 && (await evalJS(`return document.documentElement.scrollWidth<=innerWidth+1;`)));
    await click('#device [data-tab="network"]');
    const netFit = await evalJS(`const i=document.querySelector('#streamInput').getBoundingClientRect(); return { r:i.right, iw:innerWidth, sw:document.documentElement.scrollWidth };`);
    check(`mobile ${w}×${h} Network URL input and StreamBoost fit`, netFit.r <= netFit.iw && netFit.sw <= netFit.iw + 1, `inputRight=${Math.round(netFit.r)}/${netFit.iw}`);
    await click('#device [data-tab="settings"]');
    check(`mobile ${w}×${h} Settings categories fit`, (await count('#device .cat-row')) === 5 && (await evalJS(`return document.documentElement.scrollWidth<=innerWidth+1;`)));
    await click('#device [data-nav="appearance"]');
    check(`mobile ${w}×${h} Appearance theme cards fit`, (await count('#device .theme-card')) === 4 && (await evalJS(`return document.documentElement.scrollWidth<=innerWidth+1;`)));
    await click('#device [data-action="back-to-settings"]');
    await click('#device [data-tab="home"]');
    await click('#device [data-nav="search"]');
    await setInput('#searchInput', 'monsoon');
    check(`mobile ${w}×${h} search interaction works`, (await text('#device .search-body')).includes('Monsoon Letters'));
    await click('#device [data-action="search-back"]');
    await click('[data-lab="device"][data-value="tablet"]');
    const t = await evalJS(`const dev=document.querySelector('#device'); const note=document.querySelector('#scaledNote'); const r=dev.getBoundingClientRect(); return { tf:dev.style.transform, noteHidden:note.hidden, right:r.right, iw:innerWidth, sw:document.documentElement.scrollWidth };`);
    check(`mobile ${w}×${h} tablet layout scales to fit`, t.noteHidden === false && (t.tf.startsWith('scale(') || t.tf.includes('matrix')) && t.right <= t.iw + 2 && t.sw <= t.iw + 2);
    await click('[data-lab="device"][data-value="phone"]');
  }
  check('no page JS errors after interaction + mobile suites', pageErrors.length === 0, pageErrors.join('; '));
  check('no external requests across full suite', externalRequests.size === 0, [...externalRequests].join(', '));

  const passed = results.filter(r => r.ok).length;
  const report = { url: URL_TO_TEST, timestamp: new Date().toISOString(), total: results.length, passed, failed: results.length - passed, pageErrors, externalRequests: [...externalRequests], results };
  console.log(`\nSUMMARY ${passed}/${results.length} passed`);
  if (OUT) writeFileSync(OUT, JSON.stringify(report, null, 2));
  chrome.kill('SIGTERM');
  process.exit(passed === results.length ? 0 : 1);
}
main().catch(err => { console.error('FATAL', err); chrome.kill('SIGTERM'); process.exit(2); });

#!/usr/bin/env node
// End-to-end interaction + responsive verification for the SK Player 4.2 design-lab preview.
// Uses only Node >= 22 built-ins (global fetch + WebSocket) and the installed Chromium binary.
// Usage: node verify_preview.mjs --url "https://sk-preview.140-245-240-222.sslip.io/" [--out report.json]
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
const check = (name, ok, detail = '') => { results.push({ name, ok: !!ok, detail: String(detail).slice(0, 400) }); console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ' — ' + detail : ''}`); };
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
  const r = await send('Runtime.evaluate', { expression: `(() => { ${body} })()`, returnByValue: true, awaitPromise: true });
  if (r.exceptionDetails) throw new Error('JS: ' + (r.exceptionDetails.exception?.description || r.exceptionDetails.text));
  return r.result.value;
}
async function waitApp() {
  for (let i = 0; i < 60; i++) {
    const ready = await evalJS(`return document.readyState === 'complete' && !!document.querySelector('#device .screen, #device .player') && document.querySelectorAll('.studio-screens button').length === 9`).catch(() => false);
    if (ready) return true;
    await sleep(120);
  }
  return false;
}
async function open(url) { await send('Page.navigate', { url }); return waitApp(); }
const click = sel => evalJS(`const el = document.querySelector(${JSON.stringify(sel)}); if (!el) throw new Error('missing selector ${sel}'); el.click(); return true;`);
const text = sel => evalJS(`const el = document.querySelector(${JSON.stringify(sel)}); return el ? el.textContent.replace(/\\s+/g,' ').trim() : null;`);
const screenIs = s => evalJS(`const el = document.querySelector('#device .screen, #device .player'); return el && (el.dataset.screen === ${JSON.stringify(s)} || !!el.closest('.screen[data-screen=${JSON.stringify(s)}]'));`);

async function main() {
  const wsUrl = await connect();
  ws = new WebSocket(wsUrl);
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  ws.onmessage = ev => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) { const p = pending.get(m.id); pending.delete(m.id); m.error ? p.reject(new Error(m.error.message)) : p.resolve(m.result); }
    else if (m.method === 'Runtime.exceptionThrown') pageErrors.push(m.params.exceptionDetails?.exception?.description || m.params.exceptionDetails?.text);
    else if (m.method === 'Runtime.consoleAPICalled' && m.params.type === 'error') pageErrors.push(m.params.args?.map(a => a.value).join(' '));
    else if (m.method === 'Network.requestWillBeSent') { const u = m.params.request.url; try { if (/^https?:/i.test(u) && new URL(u).hostname !== new URL(URL_TO_TEST).hostname) externalRequests.add(u); } catch {} }
  };
  await send('Page.enable'); await send('Runtime.enable'); await send('Network.enable');

  // ── Desktop / interaction suite ──
  check('load preview', await open(URL_TO_TEST), URL_TO_TEST);
  check('no page JS errors on load', pageErrors.length === 0, pageErrors.join('; '));
  check('no external network requests or credential exposure', externalRequests.size === 0, [...externalRequests].join(', '));

  // Concept switching (default landing is refined B2)
  check('default landing is Concept B2', await evalJS(`return document.documentElement.dataset.concept === 'b2' && !!document.querySelector('#device .b2-home')`));
  check('B2 uses real loaded video thumbnails', await evalJS(`const imgs = [...document.querySelectorAll('#device .b2-home img.art-img, #device .b2-home img.folder-img')]; return imgs.length >= 6 && imgs.every(i => i.complete && i.naturalWidth > 0 && getComputedStyle(i).display !== 'none');`));
  const b2HomeText = await text('#device .b2-home');
  check('B2 home prioritizes titles, duration, resolution, subtitles, resume and play', b2HomeText.includes('Monsoon Letters') && b2HomeText.includes('42:18') && b2HomeText.includes('1080p') && b2HomeText.includes('CC') && b2HomeText.includes('23:36 left') && (await evalJS(`return document.querySelectorAll('#device .b2-home .b2-card-play').length >= 3 && !!document.querySelector('#device .b2-thumb-play')`)));
  check('B2 mini-player present with playback + dismiss controls', await evalJS(`return !!document.querySelector('#device .b2-miniplayer .b2-mini-play') && !!document.querySelector('#device .b2-mini-close') && !!document.querySelector('#device .b2-mini-thumb[data-nav="playback"]')`));
  await click('[data-set="concept"][data-value="a"]');
  check('switch B2 → A', await evalJS(`return document.documentElement.dataset.concept === 'a' && !!document.querySelector('#device .a-hero')`));
  await click('[data-set="concept"][data-value="b"]');
  check('switch A → B (original kept)', await evalJS(`return document.documentElement.dataset.concept === 'b' && !!document.querySelector('#device .b-masthead')`));
  await click('[data-set="concept"][data-value="c"]');
  check('switch B → C', await evalJS(`return document.documentElement.dataset.concept === 'c' && !!document.querySelector('#device .c-strip')`));
  await click('[data-set="concept"][data-value="b2"]');
  check('switch C → B2', await evalJS(`return document.documentElement.dataset.concept === 'b2' && !!document.querySelector('#device .b2-home')`));

  // Theme switching
  await click('[data-set="theme"][data-value="light"]');
  check('switch theme dark → light (B2 white/blue)', await evalJS(`return document.documentElement.dataset.theme === 'light' && getComputedStyle(document.documentElement).getPropertyValue('--bg').trim().toLowerCase() === '#ffffff' && getComputedStyle(document.documentElement).getPropertyValue('--accent').trim().toLowerCase() === '#1768f5'`));
  await click('[data-set="theme"][data-value="dark"]');
  check('switch theme light → dark (B2 charcoal/cyan)', await evalJS(`return document.documentElement.dataset.theme === 'dark' && getComputedStyle(document.documentElement).getPropertyValue('--bg').trim().toLowerCase() === '#101418' && getComputedStyle(document.documentElement).getPropertyValue('--accent').trim().toLowerCase() === '#43b5ff'`));

  // Device switching
  await click('[data-set="device"][data-value="tablet"]');
  check('switch phone → tablet layout', await evalJS(`return document.documentElement.dataset.device === 'tablet' && getComputedStyle(document.querySelector('#device .rail')).display === 'flex' && getComputedStyle(document.querySelector('#device .tabbar')).display === 'none'`));
  await click('[data-set="device"][data-value="phone"]');
  check('switch tablet → phone layout', await evalJS(`return document.documentElement.dataset.device === 'phone' && getComputedStyle(document.querySelector('#device .rail')).display === 'none' && getComputedStyle(document.querySelector('#device .tabbar')).display === 'flex'`));

  // Navigation: Home → Library → Folder
  await click('.studio-screens [data-screen="library"]');
  check('nav Home → Library', (await screenIs('library')) && (await text('#device .topbar h1')) === 'Library');
  await click('#device [data-open-folder="movies"]');
  check('open folder Movies', (await screenIs('folder')) && (await text('#device .topbar h1')) === 'Movies' && (await text('#device .topbar .sub')).includes('3 videos'));

  // Folder keeps sort/search actions
  check('folder exposes Sort and Search actions', await evalJS(`return !!document.querySelector('#device [data-nav="menus"][data-menu-tab="sort"]') && !!document.querySelector('#device [data-nav="search"]') && !!document.querySelector('#device [data-nav="settings"]')`));
  await click('#device [data-nav="menus"][data-menu-tab="sort"]');
  check('open Sort menu from folder', (await screenIs('menus')) && (await text('#device .mtab.on')).startsWith('Sort'));
  await click('#device [data-sort-option="Duration"]');
  check('select sort option Duration', (await text('#device .mtab.on')).includes('Duration'));
  await click('.studio-screens [data-screen="library"]');
  check('sort label reflected in Library', /duration/i.test(await text('#device .lib-head .count')));
  await click('#device [data-nav="menus"][data-menu-tab="sort"]');
  await click('#device [data-menu-tab="video"]');
  check('video options menu shows resume/details/delete', await evalJS(`const t = document.querySelector('#device .msheet-body').textContent; return t.includes('Resume') && t.includes('Play from beginning') && t.includes('Video details') && t.includes('Delete');`));
  await click('#device [data-action="close-menu"]');
  check('close menu returns to Library', await screenIs('library'));

  // Search interactions
  await click('.studio-screens [data-screen="search"]');
  check('nav → Search', await screenIs('search'));
  check('search empty state shown', (await text('#device #searchResults')).includes('Search your library'));
  await evalJS(`const i = document.querySelector('#searchInput'); i.value = 'signal'; i.dispatchEvent(new Event('input', { bubbles: true })); return true;`);
  const searchSignal = await text('#device #searchResults');
  check('search filters live for "signal"', searchSignal.includes('Signal Lost') && searchSignal.includes('2 RESULTS'), searchSignal.slice(0, 80));
  await evalJS(`const i = document.querySelector('#searchInput'); i.value = 'zzzz'; i.dispatchEvent(new Event('input', { bubbles: true })); return true;`);
  check('search no-results state', (await text('#device #searchResults')).includes('No matches'));
  await evalJS(`const i = document.querySelector('#searchInput'); i.value = ''; i.dispatchEvent(new Event('input', { bubbles: true })); return true;`);
  await click('#device [data-search-chip="monsoon"]');
  check('recent-search chip filters results', (await text('#device #searchResults')).includes('Monsoon Letters') && (await evalJS(`return document.querySelector('#searchInput').value === 'monsoon'`)));
  await click('#device [data-nav="library"]');

  // Selection mode
  await click('.studio-screens [data-screen="selection"]');
  check('selection opens with 2 selected', (await text('#device .topbar h1')) === '2 selected');
  await click('#device [data-toggle-select="v3"]');
  check('toggle video checkbox → 3 selected', (await text('#device .topbar h1')) === '3 selected' && (await text('#device .selbar .selcount')) === '3 selected');
  await click('#device [data-toggle-select="movies"]');
  check('toggle folder checkbox → 4 selected', (await text('#device .selbar .selcount')) === '4 selected');
  await click('#device [data-select-all]');
  check('select-all selects 5 items', (await text('#device .selbar .selcount')) === '5 selected');
  await click('#device [data-select-all]');
  check('clear selection disables toolbar', (await text('#device .selbar .selcount')) === '0 selected' && (await evalJS(`return document.querySelector('#device [aria-label="Play selected"]').disabled === true`)));
  await click('#device [data-toggle-select="v1"]');
  check('single item selection enables toolbar', (await text('#device .selbar .selcount')) === '1 selected' && (await evalJS(`return document.querySelector('#device [aria-label="Play selected"]').disabled === false`)));
  check('Hide action is explicit in selection bar', await evalJS(`return !!document.querySelector('#device [aria-label="Hide selected"]')`));

  // Settings
  await click('.studio-screens [data-screen="settings"]');
  const settingsText = await text('#device .settings-wrap');
  check('Settings shows 4.2.0-preview version', settingsText.includes('Version 4.2.0-preview'));
  check('Settings includes all sections', ['APPEARANCE', 'PLAYBACK', 'LIBRARY', 'NETWORK', 'ABOUT'].every(x => settingsText.includes(x)));
  await click('#device [data-toggle-switch="showHidden"]');
  check('Show hidden folders toggle works', (await evalJS(`return document.querySelector('#device [data-toggle-switch="showHidden"]').getAttribute('aria-checked') === 'true'`)) && (await text('#device .settings-wrap')).includes('Private'));
  await click('#device [data-toggle-switch="background"]');
  check('Background audio toggle works', (await evalJS(`return document.querySelector('#device [data-toggle-switch="background"]').getAttribute('aria-checked') === 'false'`)));
  await click('#device .theme-opts [data-value="light"]');
  check('Settings theme switch works', await evalJS(`return document.documentElement.dataset.theme === 'light'`));
  await click('[data-set="theme"][data-value="dark"]');

  // Components screen
  await click('.studio-screens [data-screen="components"]');
  check('Components board renders primitives', await evalJS(`return document.querySelectorAll('#device .comp-card').length >= 6 && document.querySelector('#device .comp-wrap').textContent.includes('Colour tokens')`));

  // B2 mini-player dismissal + restore through playback
  await click('.studio-screens [data-screen="library"]');
  check('B2 mini-player persists on Library', await evalJS(`return !!document.querySelector('#device .b2-miniplayer')`));
  await click('#device .b2-mini-close');
  check('B2 mini-player can be dismissed', await evalJS(`return !document.querySelector('#device .b2-miniplayer')`));
  await click('.studio-screens [data-screen="home"]');
  await click('#device .b2-row-play, #device .b2-thumb-btn');
  check('B2 thumbnail play action opens player and restores mini-player state', (await screenIs('playback')));
  await click('#device [data-action="exit-playback"]');
  check('B2 mini-player restored after playback exit', await evalJS(`return !!document.querySelector('#device .b2-miniplayer')`));

  // Playback (preserved approved interface)
  await click('.studio-screens [data-screen="playback"]');
  check('playback opens with approved chrome', await evalJS(`return !!document.querySelector('#device .player .topband') && document.querySelectorAll('#device .player .transport .slot').length === 6 && document.querySelectorAll('#device .player .seekrow .clock').length === 2`));
  check('playback has 196px-style drawer toggle and playlist', await evalJS(`return !!document.querySelector('#device [data-action="toggle-drawer"]') && !!document.querySelector('#device [aria-label="Playlist, 4 items"]')`));
  await click('#device [data-action="toggle-play"]');
  check('play/pause toggles aria-label', (await evalJS(`return document.querySelector('#device [data-action="toggle-play"]').getAttribute('aria-label')`)) === 'Play');
  await click('#device .video');
  check('tap video hides chrome', await evalJS(`return document.querySelector('#device .player').classList.contains('chrome-hidden')`));
  await click('#device .video');
  check('second tap restores chrome', await evalJS(`return !document.querySelector('#device .player').classList.contains('chrome-hidden')`));
  await click('#device [data-action="toggle-drawer"]');
  check('overflow opens 6-row player drawer', await evalJS(`return document.querySelectorAll('#device .ptabs .mrow').length === 6`));
  await click('#device [data-action="next"]');
  check('next changes title and keeps player state', (await text('#device .ptitle')) === 'Night Market');
  await evalJS(`const el = document.querySelector('#device [data-seek]'); const r = el.getBoundingClientRect(); el.dispatchEvent(new MouseEvent('click', { bubbles: true, clientX: r.left + r.width * 0.75, clientY: r.top + r.height / 2 })); return true;`);
  check('seek bar click updates fill to 75%', (await evalJS(`return document.querySelector('#device .seek .fill').style.width`)) === '75%');
  await click('#device [data-action="exit-playback"]');
  check('back exits playback to Home', await screenIs('home'));

  // ── Mobile responsiveness (360×640 and 320×568) ──
  for (const [w, h] of [[360, 640], [320, 568]]) {
    await send('Emulation.setDeviceMetricsOverride', { width: w, height: h, deviceScaleFactor: 2, mobile: true });
    check(`mobile ${w}×${h} page reloads`, await open(URL_TO_TEST));
    const m = await evalJS(`const d = document.documentElement, dev = document.querySelector('#device'), bar = document.querySelector('.studio-bar'), shell = document.querySelector('#deviceShell'); const r = shell.getBoundingClientRect(); return { sw: d.scrollWidth, iw: window.innerWidth, barH: bar.getBoundingClientRect().height, devW: dev.getBoundingClientRect().width, devH: dev.getBoundingClientRect().height, shellTop: r.top, shellBottom: r.bottom, vh: window.innerHeight, tabDisplay: getComputedStyle(document.querySelector('#device .tabbar')).display, notesDisplay: getComputedStyle(document.querySelector('.notes')).display };`);
    check(`mobile ${w}×${h} no horizontal page overflow`, m.sw <= m.iw + 1, `scrollWidth=${m.sw} innerWidth=${m.iw}`);
    check(`mobile ${w}×${h} phone fills stage below controls`, m.devW <= w + 1 && m.devW >= w - 2 && m.shellBottom <= m.vh + 1 && m.barH > 0, `dev=${m.devW}×${m.devH} bar=${m.barH} bottom=${m.shellBottom}/${m.vh}`);
    check(`mobile ${w}×${h} hides background notes and keeps bottom tabs`, m.notesDisplay === 'none' && m.tabDisplay === 'flex');
    const res = await evalJS(`const ok = []; document.querySelectorAll('.studio-screens button').forEach(b => { const r = b.getBoundingClientRect(); if (r.width > 0 && r.height > 0) ok.push(b.dataset.screen); }); return ok.length;`);
    check(`mobile ${w}×${h} screen controls reachable`, res === 9, `${res} controls`);
    // interactions still work on mobile
    await click('.studio-screens [data-screen="search"]');
    await evalJS(`const i = document.querySelector('#searchInput'); i.value = 'monsoon'; i.dispatchEvent(new Event('input', { bubbles: true })); return true;`);
    check(`mobile ${w}×${h} search interaction works`, (await text('#device #searchResults')).includes('Monsoon Letters'));
    // tablet layout scales to fit on narrow screens
    await click('[data-set="device"][data-value="tablet"]');
    const t = await evalJS(`const dev = document.querySelector('#device'); const note = document.querySelector('#scaledNote'); const r = dev.getBoundingClientRect(); return { tf: dev.style.transform, noteHidden: note.hidden, noteText: note.textContent, right: r.right, iw: window.innerWidth, sw: document.documentElement.scrollWidth };`);
    check(`mobile ${w}×${h} tablet layout scales to fit`, t.noteHidden === false && (t.tf.startsWith('scale(') || t.tf.includes('matrix')) && t.right <= t.iw + 2 && t.sw <= t.iw + 2, `${t.noteText} right=${t.right.toFixed(1)}/${t.iw}`);
    await click('[data-set="device"][data-value="phone"]');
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

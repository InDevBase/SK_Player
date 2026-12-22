#!/usr/bin/env node
// Single-browser layout overflow audit for the SK Player 4.2 design lab.
// Baseline 108 states + 54 small-screen states (320×568) + 70 host-page checks = 232.
import { spawn } from 'node:child_process';
import { mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const CHROME = process.env.CHROME_BIN || '/home/ubuntu/.cache/ms-playwright/chromium-1259/chrome-linux-arm64/chrome';
const fileUrl = q => `file://${ROOT}/prototypes/index.html?${q}`;
const PAGE = fileUrl('about:blank').replace(/\?.*$/, '');
const PORT = 9800 + Math.floor(Math.random() * 150);
const profile = mkdtempSync(join(tmpdir(), 'sk-audit-'));
const chrome = spawn(CHROME, ['--headless=new', '--no-sandbox', '--disable-gpu', '--hide-scrollbars',
  `--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`, '--window-size=1280,900', 'about:blank'], { stdio: 'ignore' });
const sleep = ms => new Promise(r => setTimeout(r, ms));
let ws, seq = 0; const pending = new Map();
const send = (method, params = {}) => new Promise((res, rej) => { const id = ++seq; pending.set(id, { res, rej }); ws.send(JSON.stringify({ id, method, params })); });
async function evaluate(body) {
  const r = await send('Runtime.evaluate', { expression: `(() => { ${body} })()`, returnByValue: true, awaitPromise: true });
  if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description || r.exceptionDetails.text);
  return r.result.value;
}
async function getWS() {
  for (let i = 0; i < 80; i++) {
    try { const list = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json(); const p = list.find(t => t.type === 'page'); if (p) return p.webSocketDebuggerUrl; } catch {}
    await sleep(120);
  }
  throw new Error('CDP not ready');
}
const specs = [];
for (const c of ['a', 'b', 'c']) for (const t of ['light', 'dark']) for (const d of ['phone', 'tablet']) {
  const [w, h] = d === 'phone' ? [390, 844] : [1180, 820];
  for (const s of ['home', 'library', 'folder', 'search', 'selection', 'menus', 'settings', 'components', 'playback']) {
    let q = `concept=${c}&theme=${t}&device=${d}&screen=${s}&embed=1&audit=1`;
    if (s === 'search') q += '&q=signal'; if (s === 'settings') q += '&hidden=1';
    specs.push({ group: 'baseline', label: `${c}/${t}/${d}/${s}`, url: fileUrl(q), w, h });
  }
}
for (const c of ['a', 'b', 'c']) for (const t of ['light', 'dark']) for (const s of ['home', 'library', 'folder', 'search', 'selection', 'menus', 'settings', 'components', 'playback']) {
  let q = `concept=${c}&theme=${t}&device=phone&screen=${s}&embed=1&audit=1`;
  if (s === 'search') q += '&q=signal'; if (s === 'settings') q += '&hidden=1';
  specs.push({ group: 'small-320', label: `${c}/${t}/${s}`, url: fileUrl(q), w: 320, h: 568 });
}
for (const [w, h] of [[360, 640], [320, 568], [390, 844], [768, 900], [1024, 800], [1280, 900], [1440, 900]]) {
  for (const dev of ['phone', 'tablet']) for (const s of ['home', 'library', 'selection', 'menus', 'settings']) {
    specs.push({ group: 'host', label: `${w}x${h} ${dev}/${s}`, url: fileUrl(`concept=a&theme=dark&device=${dev}&screen=${s}&audit=1`), w, h });
  }
}

async function main() {
  ws = new WebSocket(await getWS());
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  ws.onmessage = ev => { const m = JSON.parse(ev.data); if (m.id && pending.has(m.id)) { const p = pending.get(m.id); pending.delete(m.id); m.error ? p.rej(new Error(m.error.message)) : p.res(m.result); } };
  await send('Page.enable'); await send('Runtime.enable');
  let pass = 0; const issues = [];
  let lastW = 0, lastH = 0;
  for (const sp of specs) {
    if (sp.w !== lastW || sp.h !== lastH) { await send('Emulation.setDeviceMetricsOverride', { width: sp.w, height: sp.h, deviceScaleFactor: 1, mobile: false }); lastW = sp.w; lastH = sp.h; }
    await send('Page.navigate', { url: sp.url });
    let txt = null;
    for (let i = 0; i < 40; i++) {
      txt = await evaluate(`const el = document.querySelector('#audit-result'); return el ? el.textContent : null;`).catch(() => null);
      if (txt) break;
      await sleep(50);
    }
    if (txt && txt.trim().endsWith('[]')) pass++;
    else { issues.push({ ...sp, audit: txt || 'NO_AUDIT' }); if (issues.length === 1) { const env = await evaluate(`return { iw: window.innerWidth, ih: window.innerHeight, cw: document.documentElement.clientWidth, sw: document.documentElement.scrollWidth, dpr: window.devicePixelRatio, screenW: screen.width, visual: window.visualViewport && window.visualViewport.width }`); console.log('DEBUG_ENV', JSON.stringify(env), 'spec', sp.w, sp.h, sp.label); } }
  }
  console.log('== SK Player 4.2 design-lab layout audit ==');
  console.log('baseline states (3 concepts × 2 themes × 2 devices × 9 screens): 108');
  console.log('small-screen states (3 concepts × 2 themes × 9 screens @ 320×568): 54');
  console.log('host pages (7 viewports × 2 devices × 5 screens): 70');
  console.log(`total: ${specs.length}  pass: ${pass}  issues: ${issues.length}`);
  for (const it of issues.slice(0, 20)) console.log('ISSUE', it.label, '=>', it.audit.slice(0, 300));
  chrome.kill('SIGTERM');
  process.exit(issues.length ? 1 : 0);
}
main().catch(err => { console.error('FATAL', err); chrome.kill('SIGTERM'); process.exit(2); });

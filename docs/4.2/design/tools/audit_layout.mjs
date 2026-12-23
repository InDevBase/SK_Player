#!/usr/bin/env node
// Single-browser layout overflow audit for the locked B2 design lab.
import { spawn } from 'node:child_process';
import { mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const CHROME = process.env.CHROME_BIN || '/home/ubuntu/.cache/ms-playwright/chromium-1259/chrome-linux-arm64/chrome';
const fileUrl = q => `file://${ROOT}/prototypes/index.html?${q}`;
const PORT = 9800 + Math.floor(Math.random() * 150);
const profile = mkdtempSync(join(tmpdir(), 'sk-audit-'));
const chrome = spawn(CHROME, ['--headless=new', '--no-sandbox', '--disable-gpu', '--hide-scrollbars',
  `--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`, '--window-size=1280,900', 'about:blank'], { stdio: 'ignore' });
const sleep = ms => new Promise(r => setTimeout(r, ms));
let ws, seq = 0; const pending = new Map();
const send = (method, params = {}) => new Promise((res, rej) => { const id = ++seq; pending.set(id, { res, rej }); ws.send(JSON.stringify({ id, method, params })); });
async function evaluate(body) {
  const r = await send('Runtime.evaluate', { expression: `(async () => { ${body} })()`, returnByValue: true, awaitPromise: true });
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
const SCREENS = ['home', 'folder', 'search', 'folder-menu', 'video-menu', 'sort', 'settings', 'appearance', 'playback-settings', 'library-settings', 'hidden', 'about', 'network', 'pro', 'components', 'playback'];
const PALETTES = ['b2', 'emerald', 'violet', 'amber'];
const specs = [];
// 256 baseline states: 4 palettes × 2 themes × 2 devices × 16 screens
for (const p of PALETTES) for (const t of ['light', 'dark']) for (const d of ['phone', 'tablet']) {
  const [w, h] = d === 'phone' ? [390, 844] : [1180, 820];
  for (const s of SCREENS) specs.push({ group: 'baseline', label: `${p}/${t}/${d}/${s}`, url: fileUrl(`screen=${s}&palette=${p}&theme=${t}&device=${d}&embed=1&audit=1`), w, h });
}
// 8 premium-entitlement states (b2 × themes × devices × network/pro)
for (const t of ['light', 'dark']) for (const d of ['phone', 'tablet']) {
  const [w, h] = d === 'phone' ? [390, 844] : [1180, 820];
  for (const s of ['network', 'pro']) specs.push({ group: 'premium', label: `premium/${t}/${d}/${s}`, url: fileUrl(`screen=${s}&palette=b2&theme=${t}&device=${d}&entitlement=premium&embed=1&audit=1`), w, h });
}
// 34 small-screen states (320×568): b2 themes × 16 screens + 2 premium
for (const t of ['light', 'dark']) {
  for (const s of SCREENS) specs.push({ group: 'small', label: `small/${t}/${s}`, url: fileUrl(`screen=${s}&palette=b2&theme=${t}&device=phone&embed=1&audit=1`), w: 320, h: 568 });
  for (const s of ['network', 'pro']) specs.push({ group: 'small', label: `small/${t}/${s}/premium`, url: fileUrl(`screen=${s}&palette=b2&theme=${t}&device=phone&entitlement=premium&embed=1&audit=1`), w: 320, h: 568 });
}
// 84 host-page states: 7 viewports × 6 screens × 2 devices
for (const [w, h] of [[360, 640], [320, 568], [390, 844], [768, 900], [1024, 800], [1280, 900], [1440, 900]]) {
  for (const s of ['home', 'folder', 'settings', 'appearance', 'network', 'pro']) for (const d of ['phone', 'tablet']) {
    specs.push({ group: 'host', label: `host/${w}x${h}/${d}/${s}`, url: fileUrl(`screen=${s}&palette=b2&theme=dark&device=${d}&audit=1`), w, h });
  }
}

async function main() {
  ws = new WebSocket(await getWS());
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  ws.onmessage = ev => { const m = JSON.parse(ev.data); if (m.id && pending.has(m.id)) { const p = pending.get(m.id); pending.delete(m.id); m.error ? p.rej(new Error(m.error.message)) : p.res(m.result); } };
  await send('Page.enable'); await send('Runtime.enable');
  let pass = 0; const issues = []; const groups = {};
  let lastW = 0, lastH = 0;
  for (const sp of specs) {
    groups[sp.group] = (groups[sp.group] || 0) + 1;
    if (sp.w !== lastW || sp.h !== lastH) { await send('Emulation.setDeviceMetricsOverride', { width: sp.w, height: sp.h, deviceScaleFactor: 1, mobile: false }); lastW = sp.w; lastH = sp.h; }
    await send('Page.navigate', { url: sp.url });
    let txt = null;
    for (let i = 0; i < 40; i++) {
      txt = await evaluate(`const el = document.querySelector('#audit-result'); return el ? el.textContent : null;`).catch(() => null);
      if (txt) break;
      await sleep(50);
    }
    if (txt && txt.trim().endsWith('[]')) pass++;
    else issues.push({ ...sp, audit: txt || 'NO_AUDIT' });
  }
  console.log('== SK Player 4.2 B2 design-lab layout audit ==');
  console.log(`baseline (4 palettes × 2 themes × 2 devices × 16 screens): ${groups.baseline}`);
  console.log(`premium entitlement (b2 × 2 themes × 2 devices × network/pro): ${groups.premium}`);
  console.log(`small-screen 320×568 (b2 × 2 themes × 16 screens + premium): ${groups.small}`);
  console.log(`host pages (7 viewports × 6 screens × 2 devices): ${groups.host}`);
  console.log(`total: ${specs.length}  pass: ${pass}  issues: ${issues.length}`);
  for (const it of issues.slice(0, 20)) console.log('ISSUE', it.label, '=>', it.audit.slice(0, 300));
  chrome.kill('SIGTERM');
  process.exit(issues.length ? 1 : 0);
}
main().catch(err => { console.error('FATAL', err); chrome.kill('SIGTERM'); process.exit(2); });

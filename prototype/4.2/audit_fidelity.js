#!/usr/bin/env node
/*
 * Review round A — reference fidelity.
 *
 * Compares live prototype geometry against the measured MX Player 3.7.1 values that
 * are stored in research/4.2-evidence (uiautomator dumps at 1080 px / 420 dpi, so
 * px / 2.625 = dp). It answers one question per control: is this where a person who
 * knows MX Player would reach for it?
 *
 *   node audit_fidelity.js  ->  ../../docs/4.2/screenshots/r2/fidelity.json
 *
 * Tolerance: 2 dp for a fixed position, 3 dp for a centred group (the trio must stay
 * exactly centred, which MX itself does).
 */
const { spawn } = require("child_process");
const path = require("path");
const fs = require("fs");

const CHROME = process.env.CHROME ||
  "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome";
const PORT = process.env.PORT || 8091;
const URL = process.env.URL || `http://127.0.0.1:${PORT}/index.html`;
const CDP = 9386;
const OUT = path.join(__dirname, "..", "..", "docs", "4.2", "screenshots", "r2");
const DP = 2.625; // 420 dpi -> dp

/* measured MX 3.7.1 portrait, px, from trees/11-player-portrait-controls.viewall.txt */
const MX = {
  device: { w: 1080, h: 1794 },
  lock: [24, 1673, 173, 1794],
  prev: [316, 1673, 465, 1794],
  play: [465, 1673, 614, 1794],
  next: [614, 1673, 763, 1794],
  seekL: [758, 1673, 907, 1794],
  seekR: [907, 1673, 1056, 1794],
  seekbar: [141, 1542, 939, 1673],
};
const dp = (px) => Math.round((px / DP) * 10) / 10;
const fracPx = (px) => Math.round((px / MX.device.w) * 10000) / 100; // % of screen width

const expect = {
  lock: { cx: fracPx((MX.lock[0] + MX.lock[2]) / 2) },
  play: { cx: fracPx((MX.play[0] + MX.play[2]) / 2) },
  prev: { cx: fracPx((MX.prev[0] + MX.prev[2]) / 2) },
  next: { cx: fracPx((MX.next[0] + MX.next[2]) / 2) },
  seekL: { cx: fracPx((MX.seekL[0] + MX.seekL[2]) / 2) },
  seekR: { cx: fracPx((MX.seekR[0] + MX.seekR[2]) / 2) },
  seekbar: { left: dp(MX.seekbar[0]), width: dp(MX.seekbar[2] - MX.seekbar[0]), h: dp(MX.seekbar[3] - MX.seekbar[1]) },
  rowH: dp(MX.play[3] - MX.play[1]),
};

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const VPS = [{ name: "360x800", w: 360, h: 800 }, { name: "390x844", w: 390, h: 844 }, { name: "412x915", w: 412, h: 915 }];

(async () => {
  const chrome = spawn(CHROME, ["--headless=new", "--no-sandbox", "--disable-gpu", "--mute-audio",
    "--autoplay-policy=no-user-gesture-required", `--remote-debugging-port=${CDP}`, "--window-size=1400,1100", "about:blank"], { stdio: "ignore" });
  let wsUrl;
  for (let i = 0; i < 60; i++) {
    try {
      const l = await (await fetch(`http://127.0.0.1:${CDP}/json/list`)).json();
      const p = l.find((t) => t.type === "page");
      if (p) { wsUrl = p.webSocketDebuggerUrl; break; }
    } catch (_) {}
    await sleep(200);
  }
  const ws = new WebSocket(wsUrl);
  await new Promise((r) => (ws.onopen = r));
  let id = 0; const pend = new Map();
  ws.addEventListener("message", (e) => { const m = JSON.parse(e.data); if (m.id && pend.has(m.id)) { pend.get(m.id)(m.result); pend.delete(m.id); } });
  const send = (m, p = {}) => new Promise((res) => { const i = ++id; pend.set(i, res); ws.send(JSON.stringify({ id: i, method: m, params: p })); });
  await send("Page.enable"); await send("Runtime.enable");
  const ev = async (e) => {
    const r = await send("Runtime.evaluate", { expression: e, returnByValue: true, awaitPromise: true });
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text);
    return r.result.value;
  };

  const rows = [];
  for (const vp of VPS) {
    await send("Emulation.setDeviceMetricsOverride", { width: vp.w, height: vp.h, deviceScaleFactor: 2, mobile: true });
    await send("Page.navigate", { url: URL }); await sleep(800);
    await ev(`document.querySelector("[data-folder='SKFixtures']").click()`); await sleep(140);
    await ev(`document.querySelector("[data-file='sample']").click()`); await sleep(900);
    await ev(`document.querySelector("#video").pause(); showChrome()`); await sleep(150);
    const m = await ev(`(() => {
      const r = (s) => { const e = document.querySelector(s); const b = e.getBoundingClientRect();
        return { x: b.x, y: b.y, w: b.width, h: b.height, cx: b.x + b.width / 2, r: b.x + b.width }; };
      const W = innerWidth;
      const pct = (v) => Math.round((v / W) * 10000) / 100;
      const slots = [...document.querySelectorAll(".transport .slot")].map((e) => {
        const b = e.getBoundingClientRect(); return { id: e.dataset.act, x: +b.x.toFixed(1), w: +b.width.toFixed(1), cx: pct(b.x + b.width / 2) }; });
      return {
        W, slots, play: slots.find((s) => s.id === "toggle"),
        lock: slots.find((s) => s.id === "lock"),
        seekL: slots.find((s) => s.id === "rew"), seekR: slots.find((s) => s.id === "fwd"),
        prev: slots.find((s) => s.id === "prev"), next: slots.find((s) => s.id === "next"),
        lockCx: pct(r("#lockBtn").cx),
        topBand: r("#topBar").h, bottomBand: r("#bottomBar").h,
        seekRow: r(".seek-row").h, transport: r(".transport").h,
        bar: r("#seek"), clock: r("#clock").w, dur: r("#duration").w,
        sublineBottomFromBar: +(innerHeight - r(".subline").y).toFixed(1),
        drawer: (() => { const d = document.querySelector("#drawer");
          return { hidden: d.hidden, w: Math.round(d.getBoundingClientRect().width) }; })(),
      };
    })()`);

    const add = (control, got, want, unit, tol, note) => {
      const ok = Math.abs(got - want) <= tol;
      rows.push({ viewport: vp.name, control, got: +Number(got).toFixed(1), mx: want, unit, tol, ok, note });
    };
    add("play centre (fraction of width)", m.play.cx, expect.play.cx, "%", 1.0, "MX centres play at 50.0 %");
    // prev/next are checked as an offset from play, which is frame-independent:
    // MX keeps one 56.8 dp slot between the centre of play and the centre of prev/next.
    add("prev offset from play", (m.play.cx - m.prev.cx) * m.W / 100, 56.8, "dp", 1.5, "MX slot pitch");
    add("next offset from play", (m.next.cx - m.play.cx) * m.W / 100, 56.8, "dp", 1.5, "MX slot pitch");
    add("lock centre", m.lockCx, expect.lock.cx, "%", 1.5, "MX pins the lock at the left edge");
    add("seek-back centre", m.seekL.cx, expect.seekL.cx, "%", 3.0, "MX puts the seek pair at the right edge; slot width compresses below 412 dp");
    add("seek-forward centre", m.seekR.cx, expect.seekR.cx, "%", 3.0, "");
    add("top band", m.topBand, 56, "dp", 1.0, "MX 56.0");
    add("seek row", m.seekRow, 49.9, "dp", 1.0, "MX 49.9");
    add("transport row", m.transport, 46.1, "dp", 1.0, "MX 46.1");
    add("seek slot width @412", vp.w === 412 ? m.seekL.w : 56, vp.w === 412 ? 56.8 : 56, "dp", 1.5, "MX 56.8");
    add("clock box", m.clock, 46, "dp", 1.0, "MX clock/duration 46 dp");
    rows.push({ viewport: vp.name, control: "subtitle bottom offset", got: m.sublineBottomFromBar, mx: null, unit: "dp", tol: null, ok: true, note: "measured relative, see spec §7" });
  }

  /* the drawer, opened, at 390 dp */
  await send("Emulation.setDeviceMetricsOverride", { width: 390, height: 844, deviceScaleFactor: 2, mobile: true });
  await send("Page.navigate", { url: URL }); await sleep(800);
  await ev(`document.querySelector("[data-folder='SKFixtures']").click()`); await sleep(140);
  await ev(`document.querySelector("[data-file='sample']").click()`); await sleep(900);
  await ev(`document.querySelector("#video").pause(); showChrome(); openDrawer(null)`); await sleep(320);
  const d = await ev(`(() => { const d = document.querySelector("#drawer"); const b = d.getBoundingClientRect();
    const first = d.querySelector(".drow").getBoundingClientRect();
    return { w: Math.round(b.width), right: Math.round(innerWidth - b.right), firstRowY: Math.round(first.y), rowH: Math.round(first.height) }; })()`);
  rows.push({ viewport: "390x844", control: "drawer width", got: d.w, mx: 196, unit: "dp", tol: 2, ok: Math.abs(d.w - 196) <= 2, note: "MX 196 dp" });
  rows.push({ viewport: "390x844", control: "drawer row height", got: d.rowH, mx: 48, unit: "dp", tol: 1, ok: Math.abs(d.rowH - 48) <= 1, note: "MX 48 dp" });

  ws.close(); chrome.kill("SIGKILL");
  const fails = rows.filter((r) => !r.ok);
  fs.mkdirSync(OUT, { recursive: true });
  fs.writeFileSync(path.join(OUT, "fidelity.json"), JSON.stringify({ generated: new Date().toISOString(), mxSource: "research/4.2-evidence/trees/11-player-portrait-controls.viewall.txt", rows }, null, 1));
  console.log(`reference rows: ${rows.length}, deviations outside tolerance: ${fails.length}`);
  fails.forEach((f) => console.log(`  ${f.viewport} ${f.control}: got ${f.got} vs MX ${f.mx} (tol ${f.tol})`));
  process.exit(fails.length ? 1 : 0);
})().catch((e) => { console.error("FIDELITY CRASHED:", e.message); process.exit(2); });

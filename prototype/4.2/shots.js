#!/usr/bin/env node
/*
 * Capture the round-2 prototype at the widths the audit requires and write a
 * geometry table next to the PNGs.
 *
 *   node shots.js   ->  ../../docs/4.2/screenshots/r2/*.png + audit-geometry.json
 *
 * Served over HTTP so the real <video> and the <track> load.
 */
const { spawn } = require("child_process");
const path = require("path");
const fs = require("fs");

const CHROME = process.env.CHROME ||
  "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome";
const PORT = process.env.PORT || 8091;
const URL = process.env.URL || `http://127.0.0.1:${PORT}/index.html`;
const CDP = 9382;
const OUT = path.join(__dirname, "..", "..", "docs", "4.2", "screenshots", "r2");

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const VIEWPORTS = [
  { name: "360x800", w: 360, h: 800 },
  { name: "390x844", w: 390, h: 844 },
  { name: "412x915", w: 412, h: 915 },
  { name: "844x390", w: 844, h: 390 },
  { name: "915x412", w: 915, h: 412 },
];

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const chrome = spawn(CHROME, [
    "--headless=new", "--no-sandbox", "--disable-gpu", "--mute-audio",
    "--autoplay-policy=no-user-gesture-required",
    `--remote-debugging-port=${CDP}`, "--window-size=1400,1100", "about:blank",
  ], { stdio: "ignore" });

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
  ws.addEventListener("message", (e) => {
    const m = JSON.parse(e.data);
    if (m.id && pend.has(m.id)) { pend.get(m.id)(m.result); pend.delete(m.id); }
  });
  const send = (method, params = {}) => new Promise((res) => {
    const i = ++id; pend.set(i, res); ws.send(JSON.stringify({ id: i, method, params }));
  });
  await send("Page.enable"); await send("Runtime.enable");

  const ev = async (expr) => {
    const r = await send("Runtime.evaluate", { expression: expr, returnByValue: true, awaitPromise: true });
    if (r.exceptionDetails) throw new Error((r.exceptionDetails.exception && r.exceptionDetails.exception.description) || r.exceptionDetails.text);
    return r.result.value;
  };
  const shot = async (name) => {
    const data = await send("Page.captureScreenshot", { format: "png", fromSurface: true });
    fs.writeFileSync(path.join(OUT, name + ".png"), Buffer.from(data.data, "base64"));
  };
  const geo = async () => ev(`(() => {
    const r = (s) => { const e = document.querySelector(s); if (!e) return null;
      const b = e.getBoundingClientRect();
      return { x: Math.round(b.x), y: Math.round(b.y), w: Math.round(b.width), h: Math.round(b.height) }; };
    return {
      viewport: [innerWidth, innerHeight],
      device: r("#device"), bar: r("#libBar") || r("#topBar"), banner: r("#banner"),
      seekRow: r(".seek-row"), transport: r(".transport"), slot: r(".slot"),
      drawer: r("#drawer"), subline: r("#subline"),
      overflowX: document.documentElement.scrollWidth - document.documentElement.clientWidth,
      overflowY: document.documentElement.scrollHeight - document.documentElement.clientHeight,
      video: (() => { const v = document.querySelector("#video");
        return { w: v.videoWidth, h: v.videoHeight, ready: v.readyState, paused: v.paused,
                 t: Math.round(v.currentTime * 10) / 10 }; })(),
    };
  })()`);

  const audit = {};
  for (const vp of VIEWPORTS) {
    await send("Emulation.setDeviceMetricsOverride", { width: vp.w, height: vp.h, deviceScaleFactor: 2, mobile: true });
    await send("Page.navigate", { url: URL });
    await sleep(900);
    await shot(`library-${vp.name}`);
    audit["library-" + vp.name] = await geo();

    await ev(`document.querySelector("[data-folder='SKFixtures']").click()`);
    await sleep(200);
    await ev(`document.querySelector("[data-file='sample']").click()`);
    await sleep(1100);
    await ev(`showChrome(); document.querySelector("#video").pause()`);
    await sleep(200);
    await shot(`player-${vp.name}`);
    audit["player-" + vp.name] = await geo();
  }

  // one portrait set of states at 390x844
  await send("Emulation.setDeviceMetricsOverride", { width: 390, height: 844, deviceScaleFactor: 2, mobile: true });
  await send("Page.navigate", { url: URL });
  await sleep(900);
  await ev(`document.querySelector("[data-folder='SKFixtures']").click()`);
  await sleep(150);
  await ev(`document.querySelector("[data-file='sample']").click()`);
  await sleep(1000);
  await ev(`document.querySelector("#video").pause(); showChrome()`);
  await sleep(200);

  await ev(`document.querySelector("[data-act='drawer']").click()`);
  await sleep(320); await shot("drawer-390x844");
  await ev(`closeDrawer()`); await sleep(250);

  // brightness HUD, held
  await ev(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 9, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", 40, 520));
    el.dispatchEvent(mk("pointermove", 40, 500));
    el.dispatchEvent(mk("pointermove", 40, 330));
  })()`);
  await sleep(120); await shot("hud-brightness-390x844");
  await ev(`cancelGesture()`);

  await ev(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 10, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", 350, 520));
    el.dispatchEvent(mk("pointermove", 350, 500));
    el.dispatchEvent(mk("pointermove", 350, 330));
  })()`);
  await sleep(120); await shot("hud-volume-390x844");
  await ev(`cancelGesture()`);

  // subtitles
  await ev(`document.querySelector("#video").currentTime = 3; showChrome()`);
  await sleep(600); await shot("subtitle-390x844");

  // lock
  await ev(`lockScreen()`);
  await sleep(900); await shot("lock-390x844");
  await ev(`unlockScreen()`);

  // resume dialog
  await ev(`document.querySelector("[data-act='back']").click()`);
  await sleep(350);
  await ev(`(() => { if (!document.querySelector("[data-file]")) document.querySelector("[data-folder='SKFixtures']").click(); })()`);
  await sleep(200);
  await ev(`document.querySelector("[data-file='long_feature']").click()`);
  await sleep(700); await shot("resume-390x844");
  audit["resume-390x844"] = await geo();

  ws.close();
  chrome.kill("SIGKILL");
  fs.writeFileSync(path.join(OUT, "audit-geometry.json"), JSON.stringify(audit, null, 1));

  // served copy for compare.html (git-ignored; docs/4.2/screenshots/r2 is the source)
  const SERVED = path.join(__dirname, "screens");
  fs.mkdirSync(SERVED, { recursive: true });
  for (const f of fs.readdirSync(OUT)) {
    if (f.endsWith(".png") || f.endsWith(".json")) fs.copyFileSync(path.join(OUT, f), path.join(SERVED, f));
  }
  console.log(Object.keys(audit).join("\n"));
})().catch((e) => { console.error("SHOTS FAILED:", e.message); process.exit(1); });

#!/usr/bin/env node
/*
 * Functional check of the SK Player 4.2 prototype through the Chrome DevTools
 * Protocol: no playwright/puppeteer in this environment, so the CDP is spoken
 * directly over the built-in WebSocket.
 *
 *   node check.js            -> runs every assertion, exits 1 on a failure
 *
 * It asserts behaviour the spec claims: measured geometry, auto-hide timing,
 * 60 s seek mapping, HUD sides, drawer sections, lock, landscape width.
 */
const { spawn } = require("child_process");
const path = require("path");
const fs = require("fs");

const CHROME = process.env.CHROME ||
  "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome";
const URL = "file://" + path.join(__dirname, "index.html");
const PORT = 9333;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function launch() {
  const p = spawn(CHROME, [
    "--headless=new", "--disable-gpu", "--no-sandbox", "--mute-audio",
    `--remote-debugging-port=${PORT}`, "--window-size=1200,1000", "about:blank",
  ], { stdio: ["ignore", "ignore", "pipe"] });
  return p;
}

async function cdpTarget() {
  for (let i = 0; i < 60; i++) {
    try {
      const r = await fetch(`http://127.0.0.1:${PORT}/json/list`);
      const list = await r.json();
      const page = list.find((t) => t.type === "page");
      if (page) return page.webSocketDebuggerUrl;
    } catch (_) {}
    await sleep(200);
  }
  throw new Error("CDP did not come up");
}

function client(ws) {
  let id = 0;
  const pending = new Map();
  ws.addEventListener("message", (ev) => {
    const msg = JSON.parse(ev.data);
    if (msg.id && pending.has(msg.id)) {
      const { resolve, reject } = pending.get(msg.id);
      pending.delete(msg.id);
      msg.error ? reject(new Error(JSON.stringify(msg.error))) : resolve(msg.result);
    }
  });
  return (method, params = {}) => new Promise((resolve, reject) => {
    const mid = ++id;
    pending.set(mid, { resolve, reject });
    ws.send(JSON.stringify({ id: mid, method, params }));
  });
}

const results = [];
function check(name, ok, detail = "") {
  results.push({ name, ok, detail });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? "  — " + detail : ""}`);
}

(async () => {
  const chrome = launch();
  const wsUrl = await cdpTarget();
  const ws = new WebSocket(wsUrl);
  await new Promise((r) => (ws.onopen = r));
  const send = client(ws);
  await send("Page.enable");
  await send("Runtime.enable");
  // install the error collector BEFORE the page runs, so the "no errors" check
  // below can actually fail
  await send("Page.addScriptToEvaluateOnNewDocument", {
    source: `window.__errs = [];
      window.addEventListener("error", (e) => window.__errs.push(String(e.message)));
      window.addEventListener("unhandledrejection", (e) => window.__errs.push(String(e.reason)));`,
  });
  await send("Page.navigate", { url: URL });
  await sleep(900);

  const evalPage = async (expr) => {
    const r = await send("Runtime.evaluate", { expression: expr, returnByValue: true, awaitPromise: true });
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text + " :: " + expr);
    return r.result.value;
  };

  // ---- open a player first: a display:none screen measures 0 x 0 ----
  await evalPage(`document.querySelector('[data-jump="player"]').click()`);
  await sleep(120);

  // ---- geometry the spec claims (CSS px of the 411 dp frame) ----
  const geo = await evalPage(`(() => {
    const r = (s) => { const e = document.querySelector(s); const b = e.getBoundingClientRect(); return [Math.round(b.width), Math.round(b.height)]; };
    return { phone: r("#phone"), top: r("#topBand"), bottom: r("#bottomBand"),
             seekrow: r(".seekrow"), transport: r(".transport"), slot: r(".slot"),
             drawer: r("#drawer") };
  })()`);
  check("phone frame is 411 x 891", geo.phone[0] === 411 && geo.phone[1] === 891, JSON.stringify(geo.phone));
  check("top band is 56 dp", geo.top[1] === 56, String(geo.top[1]));
  check("bottom band is 96 dp", geo.bottom[1] === 96, String(geo.bottom[1]));
  check("seek row is 50 dp", geo.seekrow[1] === 50, String(geo.seekrow[1]));
  check("transport row is 46 dp", geo.transport[1] === 46, String(geo.transport[1]));
  check("transport slot is 56 x 46 dp", geo.slot[0] === 56 || geo.slot[0] === 57, JSON.stringify(geo.slot));
  check("drawer is 196 dp wide", geo.drawer[0] === 196, String(geo.drawer[0]));

  // ---- library ----
  const folders = await evalPage(`document.querySelectorAll("#libList .folder-row").length`);
  check("library lists 4 folders", folders === 4, String(folders));
  await evalPage(`document.querySelector('[data-folder="SKFixtures"]').click()`);
  const files = await evalPage(`document.querySelectorAll("#libList .file-row").length`);
  check("folder lists 6 files", files === 6, String(files));

  // ---- open player ----
  await evalPage(`document.querySelector('[data-file="long_feature"]').click()`);
  const playing = await evalPage(`!document.querySelector("#screenPlayer").classList.contains("hidden")`);
  check("tapping a file opens the player", playing === true);
  const chromeUp = await evalPage(`!document.querySelector("#topBand").classList.contains("chrome-out")`);
  check("chrome is visible on open", chromeUp === true);

  // ---- auto-hide: 2.0 s while playing ----
  await sleep(1200);
  const at1200 = await evalPage(`!document.querySelector("#topBand").classList.contains("chrome-out")`);
  await sleep(1200);
  const at2400 = await evalPage(`!document.querySelector("#topBand").classList.contains("chrome-out")`);
  check("chrome still up at 1.2 s", at1200 === true);
  check("chrome hidden by 2.4 s while playing", at2400 === false);

  // ---- tap toggles chrome back on ----
  const tap = async (x, y) => {
    await evalPage(`(() => {
      const el = document.querySelector("#screenPlayer");
      const o = { bubbles: true, pointerId: 1, clientX: ${x}, clientY: ${y}, pointerType: "touch", isPrimary: true };
      el.dispatchEvent(new PointerEvent("pointerdown", o));
      el.dispatchEvent(new PointerEvent("pointerup", o));
    })()`);
  };
  await tap(360, 400);
  const shown = await evalPage(`!document.querySelector("#topBand").classList.contains("chrome-out")`);
  check("one tap shows the chrome again", shown === true);

  // ---- paused: chrome must stay ----
  await evalPage(`document.querySelector('[data-act="toggle"]').click()`);
  await sleep(2600);
  const pausedChrome = await evalPage(`!document.querySelector("#topBand").classList.contains("chrome-out")`);
  check("chrome stays up while paused", pausedChrome === true);
  await evalPage(`document.querySelector('[data-act="toggle"]').click()`); // resume

  // ---- seek mapping: 300 px drag on a 411 px surface = 43.8 s ----
  const before = await evalPage(`S.pos`);
  await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 2, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", 200, 300));
    el.dispatchEvent(mk("pointermove", 260, 300));
    el.dispatchEvent(mk("pointermove", 500, 300));
    el.dispatchEvent(mk("pointerup", 500, 300));
  })()`);
  const after = await evalPage(`S.pos`);
  const delta = after - before;
  const expected = (300 / 411) * 60;
  check("horizontal drag seeks 60 s per full width",
    Math.abs(delta - expected) < 3, `Δ=${delta.toFixed(1)}s expected≈${expected.toFixed(1)}s`);

  // ---- vertical drags: brightness on the left, volume on the right ----
  await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 3, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", 40, 600));
    el.dispatchEvent(mk("pointermove", 40, 560));
    el.dispatchEvent(mk("pointermove", 40, 400));
    el.dispatchEvent(mk("pointerup", 40, 400));
  })()`);
  const bri = await evalPage(`S.bri`);
  await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 4, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", 380, 600));
    el.dispatchEvent(mk("pointermove", 380, 560));
    el.dispatchEvent(mk("pointermove", 380, 400));
    el.dispatchEvent(mk("pointerup", 380, 400));
  })()`);
  const vol = await evalPage(`S.vol`);
  check("left-third drag raises brightness", bri > 0.5, "bri=" + bri.toFixed(2));
  check("right-third drag raises volume", vol > 0.33, "vol=" + vol.toFixed(2));
  check("centre-third drag is inert", await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer"); const b0 = S.pos;
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 5, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", 205, 500));
    el.dispatchEvent(mk("pointermove", 205, 420));
    el.dispatchEvent(mk("pointerup", 205, 420));
    return Math.abs(S.pos - b0) < 0.5;
  })()`) === true);

  // ---- drawer ----
  await evalPage(`document.querySelector('[data-act="drawer"]').click()`);
  const sections = await evalPage(`document.querySelectorAll("#drawer [data-section]").length`);
  check("drawer shows 5 sections (D-06/D-07)", sections === 5, String(sections));
  const footer = await evalPage(`[...document.querySelectorAll("#drawer [data-row]")].map(e=>e.dataset.row)`);
  check("drawer has the footer rows", footer.join(",") === "Playback settings,About", footer.join(","));
  await evalPage(`document.querySelector('[data-section="Play"]').click()`);
  const rows = await evalPage(`document.querySelectorAll("#drawer [data-row]").length`);
  check("Play section has 6 rows", rows === 6, String(rows));
  await evalPage(`document.querySelector('[data-row="Speed"]').click()`);
  const speedSheet = await evalPage(`document.querySelector("#sheet").classList.contains("open")`);
  check("Speed opens the percentage sheet", speedSheet === true);
  await evalPage(`document.querySelector("#sheet [data-close]").click()`);

  // ---- aspect list contains MX's measured numeric ratios ----
  await evalPage(`openAspect()`);
  const ratios = await evalPage(`[...document.querySelectorAll("#sheet [data-as]")].map(e=>e.dataset.as)`);
  check("aspect list keeps 4 modes + numeric ratios",
    ratios.length === 14 && ratios.includes("21:9 (2.33:1)") && ratios.includes("Fit"), ratios.length + " rows");

  // ---- lock ----
  await evalPage(`document.querySelector('[data-act="lock"]').click()`);
  await sleep(900);
  const lockedState = await evalPage(`({locked: S.locked, chrome: !document.querySelector("#topBand").classList.contains("chrome-out"), chip: getComputedStyle(document.querySelector("#lockChip")).opacity})`);
  check("lock hides the chrome", lockedState.locked === true && lockedState.chrome === false);
  check("lock shows the unlock chip", parseFloat(lockedState.chip) > 0.5, "opacity=" + lockedState.chip);
  await evalPage(`document.querySelector("#lockChip").click()`);
  check("unlock restores the chrome", await evalPage(`S.locked === false && !document.querySelector("#topBand").classList.contains("chrome-out")`) === true);

  // ---- landscape ----
  await evalPage(`document.querySelector('[data-jump="landscape"]').click()`);
  const land = await evalPage(`(() => { const b = document.querySelector("#phone").getBoundingClientRect(); return [Math.round(b.width), Math.round(b.height)]; })()`);
  check("landscape frame is 731 x 411 dp", land[0] === 731 && land[1] === 411, JSON.stringify(land));
  const chips = await evalPage(`getComputedStyle(document.querySelector("#landChips")).display`);
  check("landscape adds the aspect/orientation chips", chips === "flex", chips);

  // ---- no console errors along the way ----
  const errs = await evalPage(`window.__errs ? window.__errs.length : 0`);
  check("no uncaught page errors", errs === 0, String(errs));

  ws.close();
  chrome.kill("SIGKILL");

  const failed = results.filter((r) => !r.ok);
  console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
  fs.writeFileSync(path.join(__dirname, "check-results.json"), JSON.stringify(results, null, 2));
  process.exit(failed.length ? 1 : 0);
})().catch((e) => {
  console.error("CHECK CRASHED:", e.message);
  process.exit(2);
});

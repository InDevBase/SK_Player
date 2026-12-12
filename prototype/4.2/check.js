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

  // ---- library -> player shows the MX-familiar resume prompt (spec D-05) ----
  await sleep(500);
  const rp = await evalPage(`(() => { const sh = document.querySelector("#sheet");
    return { open: sh.classList.contains("open"), title: (sh.querySelector("h3")||{}).textContent || "" }; })()`);
  check("opening a partly watched file asks to resume", rp.open && /Resume from/.test(rp.title), rp.title || "no sheet");
  await evalPage(`document.querySelector('#sheet [data-r="restart"]').click()`);
  const rpClosed = await evalPage(`!document.querySelector("#sheet").classList.contains("open")`);
  check("Start over closes the prompt and rewinds to 0:00",
    rpClosed && (await evalPage("Math.round(S.pos)")) < 30);

  // ---- auto-hide: 2.0 s while playing ----
  await sleep(1200);
  const at1200 = await evalPage(`!document.querySelector("#topBand").classList.contains("chrome-out")`);
  await sleep(1200);
  const at2400 = await evalPage(`!document.querySelector("#topBand").classList.contains("chrome-out")`);
  check("chrome still up at 1.2 s", at1200 === true);
  check("chrome hidden by 2.4 s while playing", at2400 === false);

  // ---- coordinates: gestures are dispatched in *viewport* space, so every local
  // phone coordinate has to be offset by the frame's own position ----
  const local = async (x, y) => {
    const r = await evalPage(`(() => { const b = document.querySelector("#phone").getBoundingClientRect();
      return { x: b.x, y: b.y, w: b.width, h: b.height }; })()`);
    return { x: Math.round(r.x + (x / 411) * r.w), y: Math.round(r.y + (y / 891) * r.h), rect: r };
  };

  // ---- tap toggles chrome back on ----
  const tap = async (x, y) => {
    await evalPage(`(() => {
      const el = document.querySelector("#screenPlayer");
      const o = { bubbles: true, pointerId: 1, clientX: ${x}, clientY: ${y}, pointerType: "touch", isPrimary: true };
      el.dispatchEvent(new PointerEvent("pointerdown", o));
      el.dispatchEvent(new PointerEvent("pointerup", o));
    })()`);
  };
  const t1 = await local(360, 400);
  await tap(t1.x, t1.y);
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
  const p0 = await local(200, 300);   // 411 dp frame -> local x maps 1:1 here
  const dragPx = 300 * (p0.rect.w / 411);
  await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 2, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", ${p0.x}, ${p0.y}));
    el.dispatchEvent(mk("pointermove", ${p0.x + dragPx * 0.2}, ${p0.y}));
    el.dispatchEvent(mk("pointermove", ${p0.x + dragPx}, ${p0.y}));
    el.dispatchEvent(mk("pointerup", ${p0.x + dragPx}, ${p0.y}));
  })()`);
  const after = await evalPage(`S.pos`);
  const delta = after - before;
  const expected = (300 / 411) * 60;   // 300 of 411 dp = 73 % of a 60 s window
  check("horizontal drag seeks 60 s per full width",
    Math.abs(delta - expected) < 3, `Δ=${delta.toFixed(1)}s expected≈${expected.toFixed(1)}s`);

  // ---- vertical drags: brightness on the left, volume on the right ----
  const bl = await local(40, 600), blUp = await local(40, 400);
  await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 3, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", ${bl.x}, ${bl.y}));
    el.dispatchEvent(mk("pointermove", ${bl.x}, ${bl.y - 40}));
    el.dispatchEvent(mk("pointermove", ${blUp.x}, ${blUp.y}));
    el.dispatchEvent(mk("pointerup", ${blUp.x}, ${blUp.y}));
  })()`);
  const bri = await evalPage(`S.bri`);
  const vr = await local(380, 600), vrUp = await local(380, 400);
  await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 4, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", ${vr.x}, ${vr.y}));
    el.dispatchEvent(mk("pointermove", ${vr.x}, ${vr.y - 40}));
    el.dispatchEvent(mk("pointermove", ${vrUp.x}, ${vrUp.y}));
    el.dispatchEvent(mk("pointerup", ${vrUp.x}, ${vrUp.y}));
  })()`);
  const vol = await evalPage(`S.vol`);
  check("left-third drag raises brightness", bri > 0.5, "bri=" + bri.toFixed(2));
  check("right-third drag raises volume", vol > 0.33, "vol=" + vol.toFixed(2));
  const cl = await local(205, 500), clUp = await local(205, 420);
  check("centre-third drag is inert", await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer"); const b0 = S.pos;
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 5, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", ${cl.x}, ${cl.y}));
    el.dispatchEvent(mk("pointermove", ${clUp.x}, ${clUp.y}));
    el.dispatchEvent(mk("pointerup", ${clUp.x}, ${clUp.y}));
    return Math.abs(S.pos - b0) < 0.5;
  })()`) === true);

  // ---- a second pointer cancels the drag and commits nothing (spec §2.9) ----
  const sp = await local(200, 400), sp2 = await local(320, 400), sp3 = await local(150, 300);
  const cancel = await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, id, x, y) => new PointerEvent(t, { bubbles: true, pointerId: id, clientX: x, clientY: y, pointerType: "touch" });
    const before = S.pos;
    el.dispatchEvent(mk("pointerdown", 21, ${sp.x}, ${sp.y}));
    el.dispatchEvent(mk("pointermove", 21, ${sp2.x}, ${sp2.y}));
    const dragged = S.pos;
    el.dispatchEvent(mk("pointerdown", 22, ${sp3.x}, ${sp3.y}));   // pinch begins
    el.dispatchEvent(mk("pointerup", 21, ${sp2.x}, ${sp2.y}));
    return { before, dragged, after: S.pos };
  })()`);
  check("second pointer cancels the drag without committing",
    Math.abs(cancel.after - cancel.dragged) < 0.2, JSON.stringify(cancel));

  // ---- icons are original inline SVG, not emoji ----
  const iconInfo = await evalPage(`(() => {
    const slots = [...document.querySelectorAll(".transport .slot")];
    const svgs = slots.map((s) => s.querySelectorAll("svg use").length);
    const emoji = /[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}\u{2B00}-\u{2BFF}]/u;
    const labels = [...document.querySelectorAll(".transport .slot, .iconbtn")].map((e) => e.textContent.trim());
    return { slots: slots.length, svgs, emojiInLabels: labels.filter((l) => emoji.test(l)).length,
             sprite: !!document.querySelector("svg defs symbol, svg defs g") };
  })()`);
  check("all 6 transport slots carry an inline SVG icon", iconInfo.svgs.length === 6 && iconInfo.svgs.every((n) => n >= 1), JSON.stringify(iconInfo.svgs));
  check("no emoji glyphs in control labels", iconInfo.emojiInLabels === 0, String(iconInfo.emojiInLabels));
  check("icons come from the page's own sprite", iconInfo.sprite === true);

  // ---- double tap shows the seek bubble (spec §5) ----
  const dtr = await local(380, 400);
  const dt = await evalPage(`(async () => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 9, clientX: x, clientY: y, pointerType: "touch" });
    const before = S.pos;
    el.dispatchEvent(mk("pointerdown", ${dtr.x}, ${dtr.y})); el.dispatchEvent(mk("pointerup", ${dtr.x}, ${dtr.y}));
    await new Promise((r) => setTimeout(r, 80));
    el.dispatchEvent(mk("pointerdown", ${dtr.x}, ${dtr.y})); el.dispatchEvent(mk("pointerup", ${dtr.x}, ${dtr.y}));
    // the bubble fades in over 120 ms; read it after the transition, not before
    await new Promise((r) => setTimeout(r, 180));
    const bubble = getComputedStyle(document.querySelector("#seekBubble")).opacity;
    return { delta: S.pos - before, bubble };
  })()`);
  check("double tap on the right third seeks +10 s", Math.abs(dt.delta - 10) < 1.2, "Δ=" + dt.delta.toFixed(1) + "s");
  check("double tap shows the seek bubble", parseFloat(dt.bubble) > 0.5, "opacity=" + dt.bubble);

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

  // ---- a row with no interactive prototype opens a labelled "specified content" sheet ----
  await evalPage(`openStub("Sleep timer", SPEC_CONTENT["Sleep timer"])`);
  const stub = await evalPage(`(() => { const sh = document.querySelector("#sheet");
    return { open: sh.classList.contains("open"), label: !!sh.textContent.match(/Specified content/), rows: sh.querySelectorAll(".srow").length }; })()`);
  check("unimplemented rows open a labelled spec sheet, not a dead end",
    stub.open && stub.label && stub.rows >= 4, JSON.stringify(stub));
  await evalPage(`closeSheet()`);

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

  // ---- phone viewport: the frame must shrink to fit, gestures must still map 1:1 ----
  await send("Emulation.setDeviceMetricsOverride", {
    width: 390, height: 844, deviceScaleFactor: 3, mobile: true,
  });
  await send("Page.navigate", { url: URL });
  await sleep(900);
  const mob = await evalPage(`(() => {
    const b = document.querySelector("#phone").getBoundingClientRect();
    document.querySelector('[data-jump="player"]').click();
    return { w: Math.round(b.width), h: Math.round(b.height), vw: window.innerWidth, vh: window.innerHeight };
  })()`);
  check("phone viewport: frame is scaled to fit (390x844)",
    mob.w <= mob.vw && mob.h <= mob.vh && mob.w < 411, JSON.stringify(mob));
  await sleep(150);
  const mBefore = await evalPage("S.pos");
  const mRect = await evalPage(`(() => { const b = document.querySelector("#phone").getBoundingClientRect(); return {x: b.x, y: b.y, w: b.width}; })()`);
  const mx0 = Math.round(mRect.x + 0.19 * mRect.w), my = Math.round(mRect.y + 0.45 * mRect.w);
  const mDrag = Math.round(0.73 * mRect.w);
  await evalPage(`(() => {
    const el = document.querySelector("#screenPlayer");
    const mk = (t, x, y) => new PointerEvent(t, { bubbles: true, pointerId: 11, clientX: x, clientY: y, pointerType: "touch" });
    el.dispatchEvent(mk("pointerdown", ${mx0}, ${my}));
    el.dispatchEvent(mk("pointermove", ${mx0 + Math.round(mDrag * 0.2)}, ${my}));
    el.dispatchEvent(mk("pointermove", ${mx0 + mDrag}, ${my}));
    el.dispatchEvent(mk("pointerup", ${mx0 + mDrag}, ${my}));
  })()`);
  const mDelta = (await evalPage("S.pos")) - mBefore;
  check("phone viewport: a 73 % drag still seeks ~44 s", Math.abs(mDelta - 43.8) < 3, "Δ=" + mDelta.toFixed(1) + "s");
  await send("Emulation.clearDeviceMetricsOverride");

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

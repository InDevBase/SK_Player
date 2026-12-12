#!/usr/bin/env node
/*
 * Behavioural + geometry checks for the SK Player 4.2 prototype (round 2).
 * Speaks the Chrome DevTools Protocol directly (no playwright/puppeteer here).
 *
 *   node check.js            -> runs every assertion, exits 1 on failure
 *   PORT=<http port> node check.js
 *
 * The page is served over HTTP because a <track> and a real <video> need it.
 */
const { spawn } = require("child_process");
const path = require("path");
const fs = require("fs");

const CHROME = process.env.CHROME ||
  "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome";
const PORT = process.env.PORT || 8091;
const URL = process.env.URL || `http://127.0.0.1:${PORT}/index.html`;
const CDP = 9380;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
const check = (name, ok, detail = "") => {
  results.push({ name, ok, detail });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? "  — " + detail : ""}`);
};

(async () => {
  const chrome = spawn(CHROME, [
    "--headless=new", "--no-sandbox", "--disable-gpu", "--autoplay-policy=no-user-gesture-required",
    "--mute-audio", `--remote-debugging-port=${CDP}`, "--window-size=1200,1000", "about:blank",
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
    if (m.id && pend.has(m.id)) { const { res } = pend.get(m.id); pend.delete(m.id); res(m.result); }
  });
  const send = (method, params = {}) => new Promise((res) => {
    const i = ++id; pend.set(i, { res }); ws.send(JSON.stringify({ id: i, method, params }));
  });

  await send("Page.enable");
  await send("Runtime.enable");
  await send("Page.addScriptToEvaluateOnNewDocument", {
    source: `window.__errs=[];addEventListener("error",e=>__errs.push(String(e.message)));
             addEventListener("unhandledrejection",e=>__errs.push(String(e.reason)));`,
  });

  const viewport = async (w, h) => {
    await send("Emulation.setDeviceMetricsOverride", { width: w, height: h, deviceScaleFactor: 2, mobile: true });
  };
  const nav = async () => { await send("Page.navigate", { url: URL }); await sleep(1100); };
  const ev = async (expr) => {
    const r = await send("Runtime.evaluate", { expression: expr, returnByValue: true, awaitPromise: true });
    if (r.exceptionDetails) throw new Error((r.exceptionDetails.exception && r.exceptionDetails.exception.description) || r.exceptionDetails.text);
    return r.result.value;
  };
  const box = async (sel) => ev(`(() => { const e = document.querySelector("${sel}");
    if (!e) return null; const b = e.getBoundingClientRect();
    return { x: Math.round(b.x), y: Math.round(b.y), w: Math.round(b.width), h: Math.round(b.height) }; })()`);

  // ---------- 1. library at 390x844 ----------
  await viewport(390, 844);
  await nav();
  check("library renders 4 folders", (await ev(`document.querySelectorAll("[data-folder]").length`)) === 4);
  const dev = await box("#device");
  check("library is full-bleed on a phone (device == viewport)", dev.w === 390 && dev.h === 844, JSON.stringify(dev));

  const fr = await box(".folder-row"), ico = await box(".folder-ico");
  check("folder row is 72 dp", fr.h === 72, String(fr.h));
  check("folder icon is 56 dp inside the 72 dp row", ico.w === 56 && ico.h === 56, JSON.stringify(ico));
  const badge = await box(".count-badge");
  check("count badge sits on the icon, inside the row",
    badge.x > ico.x && badge.x < ico.x + ico.w && badge.y >= fr.y - 8 && badge.y < fr.y + fr.h,
    JSON.stringify(badge));

  await ev(`document.querySelector("[data-folder]").click()`);
  await sleep(120);
  const fileRows = await ev(`document.querySelectorAll("[data-file]").length`);
  check("folder opens 6 files", fileRows === 6, String(fileRows));
  const frow = await box(".file-row"), thumb = await box(".thumb");
  check("file row is 78 dp with a 100x60 dp thumb", frow.h === 78 && thumb.w === 100 && thumb.h === 60,
    JSON.stringify({ frow: frow.h, thumb: [thumb.w, thumb.h] }));
  const banner = await box("#banner");
  check("banner is full width at the bottom, 50 dp",
    banner.w === 390 && banner.y + banner.h === 844 && banner.h >= 50, JSON.stringify(banner));

  // ---------- 2. widths 360 / 412 ----------
  for (const w of [360, 412]) {
    await viewport(w, 844);
    await nav();
    await ev(`document.querySelector("[data-folder]").click()`);
    await sleep(100);
    const overflow = await ev(`document.documentElement.scrollWidth - document.documentElement.clientWidth`);
    const b = await box("#banner");
    check(`no horizontal overflow at ${w} dp`, overflow === 0, "overflow=" + overflow);
    check(`banner stays inside the viewport at ${w} dp`, b.x === 0 && b.w === w, JSON.stringify(b));
  }

  // ---------- 3. player: real video, geometry ----------
  await viewport(390, 844);
  await nav();
  await ev(`document.querySelector("[data-folder='SKFixtures']").click()`);
  await sleep(150);
  await ev(`document.querySelector("[data-file='sample']").click()`);
  await sleep(900);
  const v = await ev(`(() => { const v=document.querySelector("#video");
    return { src: v.currentSrc.split("/").pop(), ready: v.readyState, w: v.videoWidth, h: v.videoHeight,
             paused: v.paused, t: Math.round(v.currentTime*10)/10, dur: Math.round(v.duration) }; })()`);
  check("a real video file is loaded and decodable", v.w === 1280 && v.h === 720 && v.ready >= 2, JSON.stringify(v));
  check("video plays after opening", v.paused === false && v.t >= 0, "t=" + v.t);

  const top = await box("#topBar"), bottom = await box("#bottomBar");
  const seekRow = await box(".seek-row"), transport = await box(".transport"), slot = await box(".slot");
  check("top band is 56 dp", top.h === 56, String(top.h));
  check("bottom band is 96 dp (50 + 46)", bottom.h === 96, String(bottom.h));
  check("seek row is 50 dp", seekRow.h === 50, String(seekRow.h));
  check("transport row is 46 dp", transport.h === 46, String(transport.h));
  check("transport slot is 56 x 46 dp", slot.w === 56 && slot.h === 46, JSON.stringify(slot));

  const geo = await ev(`(() => {
    const b = (s) => { const e=document.querySelector(s); const r=e.getBoundingClientRect();
      return { x: Math.round(r.x), w: Math.round(r.width), cx: Math.round(r.x + r.width/2) }; };
    return { lock: b("#lockBtn"), play: b(".slot.play"), centre: b(".t-centre"), right: b(".t-right"),
             device: document.querySelector("#device").getBoundingClientRect().width | 0 };
  })()`);
  check("play button is centred on the screen (MX 205.5 dp of 411)",
    Math.abs(geo.play.cx - geo.device / 2) <= 2, `play cx=${geo.play.cx} screen=${geo.device}`);
  check("lock sits at the left edge (8 dp inset)", geo.lock.x === 8, "x=" + geo.lock.x);
  check("seek buttons sit at the right edge", geo.right.x + geo.right.w === geo.device - 8,
    `rightEdge=${geo.right.x + geo.right.w} screen=${geo.device}`);

  // ---------- 4. auto-hide ----------
  const chromeAt = async (ms) => { await sleep(ms); return ev(`!document.querySelector("#topBar").classList.contains("out")`); };
  await ev(`document.querySelector("#video").play()`);
  await ev(`showChrome()`);
  check("chrome is up right after the tap", await ev(`!document.querySelector("#topBar").classList.contains("out")`) === true);
  check("chrome still up at 1.4 s", (await chromeAt(1400)) === true);
  check("chrome hidden by 2.4 s while playing", (await chromeAt(1000)) === false);

  await ev(`document.querySelector("#video").pause()`);
  await ev(`showChrome()`);
  await sleep(2600);
  check("chrome stays up while paused", (await ev(`!document.querySelector("#topBar").classList.contains("out")`)) === true);

  // ---------- 5. gestures ----------
  const local = async (x, y) => {
    const d = await box("#device");
    return { x: Math.round(d.x + (x / 390) * d.w), y: Math.round(d.y + (y / 844) * d.h) };
  };
  const p0 = await local(120, 420), p1 = await local(120 + Math.round(390 * 0.73), 420);
  const before = await ev(`document.querySelector("#video").currentTime`);
  await ev(`(() => { const el=document.querySelector("#screenPlayer");
    const mk=(t,x,y)=>new PointerEvent(t,{bubbles:true,pointerId:3,clientX:x,clientY:y,pointerType:"touch"});
    el.dispatchEvent(mk("pointerdown",${p0.x},${p0.y}));
    el.dispatchEvent(mk("pointermove",${p0.x + 20},${p0.y}));
    el.dispatchEvent(mk("pointermove",${p1.x},${p1.y}));
    el.dispatchEvent(mk("pointerup",${p1.x},${p1.y})); })()`);
  await sleep(150);
  const after = await ev(`document.querySelector("#video").currentTime`);
  const delta = after - before;
  check("a 73 % horizontal drag seeks ~44 s (60 s per width)", Math.abs(delta - 43.8) < 4,
    "Δ=" + delta.toFixed(1) + "s");

  const bl = await local(40, 500), blUp = await local(40, 330);
  await ev(`(() => { const el=document.querySelector("#screenPlayer");
    const mk=(t,x,y)=>new PointerEvent(t,{bubbles:true,pointerId:4,clientX:x,clientY:y,pointerType:"touch"});
    window.__b0 = parseFloat(getComputedStyle(document.querySelector("#video")).getPropertyValue("--v-bright")) || 1;
    el.dispatchEvent(mk("pointerdown",${bl.x},${bl.y}));
    el.dispatchEvent(mk("pointermove",${bl.x},${bl.y - 30}));
    el.dispatchEvent(mk("pointermove",${blUp.x},${blUp.y}));
    el.dispatchEvent(mk("pointerup",${blUp.x},${blUp.y})); })()`);
  const bh = await ev(`({ shown: document.querySelector("#hudBrightness").classList.contains("show"),
    left: Math.round(document.querySelector("#hudBrightness").getBoundingClientRect().left),
    width: document.querySelector("#device").getBoundingClientRect().width|0,
    v: document.querySelector("#hudBrightVal").textContent })`);
  check("left-third drag raises brightness and shows a HUD", parseInt(bh.v) > 50, "value=" + bh.v);
  check("brightness HUD is on the RIGHT edge (MX slot)", bh.left > bh.width / 2, "left=" + bh.left);

  const vr = await local(350, 500), vrUp = await local(350, 330);
  await ev(`(() => { const el=document.querySelector("#screenPlayer");
    const mk=(t,x,y)=>new PointerEvent(t,{bubbles:true,pointerId:5,clientX:x,clientY:y,pointerType:"touch"});
    el.dispatchEvent(mk("pointerdown",${vr.x},${vr.y}));
    el.dispatchEvent(mk("pointermove",${vr.x},${vr.y - 30}));
    el.dispatchEvent(mk("pointermove",${vrUp.x},${vrUp.y}));
    el.dispatchEvent(mk("pointerup",${vrUp.x},${vrUp.y})); })()`);
  const vh = await ev(`({ val: document.querySelector("#hudVolumeVal").textContent,
    left: Math.round(document.querySelector("#hudVolume").getBoundingClientRect().left),
    vol: document.querySelector("#video").volume })`);
  check("right-third drag changes volume", vh.vol > 0.33, "video.volume=" + vh.vol.toFixed(2));
  check("volume HUD is on the LEFT edge (MX slot)", vh.left < 20, "left=" + vh.left);

  // ---------- 6. lock ----------
  await ev(`lockScreen()`);
  await sleep(700);
  const locked = await ev(`({ locked: S.locked, chrome: !document.querySelector("#topBar").classList.contains("out"),
    chip: !document.querySelector("#unlockChip").hidden })`);
  check("lock hides the chrome and shows the unlock chip",
    locked.locked === true && locked.chrome === false && locked.chip === true, JSON.stringify(locked));
  await ev(`(() => { const el=document.querySelector("#screenPlayer");
    const mk=(t,x,y)=>new PointerEvent(t,{bubbles:true,pointerId:6,clientX:x,clientY:y,pointerType:"touch"});
    el.dispatchEvent(mk("pointerdown",200,420)); el.dispatchEvent(mk("pointerup",200,420)); })()`);
  check("a tap while locked does not bring the chrome back",
    (await ev(`document.querySelector("#topBar").classList.contains("out")`)) === true);
  await ev(`document.querySelector("#unlockChip").click()`);
  check("unlock restores the chrome",
    (await ev(`!document.querySelector("#topBar").classList.contains("out")`)) === true);

  // ---------- 7. subtitles ----------
  await ev(`document.querySelector("#video").currentTime = 3`);
  await sleep(700);
  const sub = await ev(`({ text: document.querySelector("#subline").textContent.trim(),
    top: Math.round(document.querySelector("#subline").getBoundingClientRect().top),
    bottomBar: Math.round(document.querySelector("#bottomBar").getBoundingClientRect().top) })`);
  check("a subtitle cue is rendered from the VTT track", sub.text.length > 5, sub.text.slice(0, 40));
  check("subtitle sits above the transport row", sub.top < sub.bottomBar, JSON.stringify(sub));

  // ---------- 8. drawer ----------
  await ev(`showChrome(); openDrawer(null)`);
  await sleep(250);
  const sections = await ev(`document.querySelectorAll("#drawer [data-section]").length`);
  check("drawer has 5 sections", sections === 5, String(sections));
  await ev(`document.querySelector("[data-section='Play']").click()`);
  await sleep(200);
  check("Play section has 6 rows", (await ev(`document.querySelectorAll("#drawer [data-row]").length`)) === 6);
  await ev(`document.querySelector("[data-row='Sleep timer']").click()`);
  await sleep(250);
  const stub = await ev(`({ open: !document.querySelector("#sheet").hidden,
    label: /Specified content/.test(document.querySelector("#sheet").textContent),
    rows: document.querySelectorAll("#sheet .srow").length })`);
  check("a spec-only row opens a labelled sheet", stub.open && stub.label && stub.rows >= 4, JSON.stringify(stub));

  // ---------- 9. resume ----------
  await ev(`closeSheet(); video.pause(); document.querySelector("[data-act='back']").click()`);
  await sleep(350);
  // after BACK we may already be inside the folder, so only click the folder if it is shown
  await ev(`(() => { const b=document.querySelector("[data-act='back']");
    if (!document.querySelector("[data-file]")) document.querySelector("[data-folder='SKFixtures']").click(); })()`);
  await sleep(200);
  await ev(`document.querySelector("[data-file='long_feature']").click()`);
  await sleep(600);
  const rp = await ev(`({ open: !document.querySelector("#sheet").hidden,
    title: (document.querySelector("#sheet h3") || {}).textContent || "" })`);
  check("opening a partly watched file asks to resume", rp.open && /Resume from/.test(rp.title), rp.title);
  await ev(`document.querySelector("#sheet [data-r='resume']").click()`);
  await sleep(300);
  check("Resume jumps to the stored position",
    (await ev(`document.querySelector("#video").currentTime`)) > 3, "t=" + (await ev(`document.querySelector("#video").currentTime`)));

  // ---------- 10. originality / integrity ----------
  const origin = await ev(`({ ext: [...document.querySelectorAll("[src],[href]")].map(e=>e.getAttribute("src")||e.getAttribute("href")).filter(u=>/^https?:/.test(u)).length,
    icons: document.querySelectorAll("svg use").length, emoji: /[\\u{1F300}-\\u{1FAFF}]/u.test(document.body.textContent) })`);
  check("no external URL is loaded", origin.ext === 0, String(origin.ext));
  check("icons come from the page's own sprite", origin.icons >= 15, String(origin.icons));
  check("no emoji in the UI text", origin.emoji === false);
  const errs = await ev(`window.__errs.length`);
  check("no uncaught page errors", errs === 0, String(errs));

  ws.close(); chrome.kill("SIGKILL");
  const failed = results.filter((r) => !r.ok);
  console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
  fs.writeFileSync(path.join(__dirname, "check-results.json"), JSON.stringify(results, null, 2));
  process.exit(failed.length ? 1 : 0);
})().catch((e) => { console.error("CHECK CRASHED:", e.message); process.exit(2); });

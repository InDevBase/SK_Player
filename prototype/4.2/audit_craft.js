#!/usr/bin/env node
/*
 * Review round B — interaction craft and accessibility.
 *
 * A different lens from round A (which only asks "is it where MX puts it"). This one
 * asks whether the thing is usable: contrast, accessible names, slider semantics,
 * visible focus, reduced motion, 130 % text scaling, and landscape composition.
 *
 *   node audit_craft.js  ->  ../../docs/4.2/screenshots/r2/craft.json
 *   exit 1 when a P0/P1 finding survives
 */
const { spawn } = require("child_process");
const path = require("path");
const fs = require("fs");

const CHROME = process.env.CHROME ||
  "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome";
const PORT = process.env.PORT || 8091;
const URL = process.env.URL || `http://127.0.0.1:${PORT}/index.html`;
// cache-bust: python http.server answers 304 and we would measure the previous app.js
const BUST = () => `${URL}?v=${Date.now()}`;
const CDP = 9388;
const OUT = path.join(__dirname, "..", "..", "docs", "4.2", "screenshots", "r2");

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const findings = [];
const add = (sev, area, msg, evidence) => findings.push({ sev, area, msg, evidence });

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

  await send("Emulation.setDeviceMetricsOverride", { width: 390, height: 844, deviceScaleFactor: 2, mobile: true });
  await send("Page.navigate", { url: BUST() }); await sleep(800);

  /* ---------- contrast, measured from the computed styles ---------- */
  const contrast = await ev(`(() => {
    const lum = (c) => { const [r,g,b] = c.match(/\\d+(\\.\\d+)?/g).slice(0,3).map(Number).map((v) => {
      v /= 255; return v <= 0.03928 ? v/12.92 : Math.pow((v+0.055)/1.055, 2.4); });
      return 0.2126*r + 0.7152*g + 0.0722*b; };
    const ratio = (a, b) => { const l1 = lum(a), l2 = lum(b); const hi = Math.max(l1,l2), lo = Math.min(l1,l2);
      return Math.round(((hi + 0.05) / (lo + 0.05)) * 100) / 100; };
    const bgOf = (e) => { let n = e; while (n) { const c = getComputedStyle(n).backgroundColor;
      if (c && !/rgba\\(0, 0, 0, 0\\)/.test(c)) return c; n = n.parentElement; } return "rgb(6,13,24)"; };
    const pick = (sel, label) => { const e = document.querySelector(sel); if (!e) return null;
      const s = getComputedStyle(e);
      return { label, fg: s.color, bg: bgOf(e), size: parseFloat(s.fontSize), weight: s.fontWeight,
               ratio: ratio(s.color, bgOf(e)) }; };
    return [pick(".folder-name","folder name"), pick(".folder-count","folder count"),
            pick(".file-name","file name"), pick(".chip","chip"), pick(".appbar-title","library title"),
            pick("#banner","banner"), pick("#clock","clock"), pick(".srow","sheet row")].filter(Boolean);
  })()`);
  contrast.forEach((c) => {
    const large = c.size >= 18.66 || (c.size >= 14 && +c.weight >= 700);
    const need = large ? 3 : 4.5;
    if (c.ratio < need) add("P1", "contrast", `${c.label} is ${c.ratio}:1, needs ${need}:1`, c);
  });

  /* ---------- accessible names ---------- */
  const unnamed = await ev(`(() => {
    const out = [];
    document.querySelectorAll("button, [role='button'], [role='slider']").forEach((e) => {
      if (!e.checkVisibility()) return;
      const name = (e.getAttribute("aria-label") || e.getAttribute("title") || e.textContent || "").trim();
      if (!name) out.push(e.className || e.id || e.tagName);
    });
    return out;
  })()`);
  if (unnamed.length) add("P1", "a11y", "controls without an accessible name", unnamed);

  /* ---------- slider semantics ---------- */
  await ev(`document.querySelector("[data-folder='SKFixtures']").click()`); await sleep(140);
  await ev(`document.querySelector("[data-file='sample']").click()`); await sleep(900);
  await ev(`document.querySelector("#video").pause(); document.querySelector("#video").currentTime = 30; showChrome()`); await sleep(800);
  const slider = await ev(`(() => { const s = document.querySelector("#seek");
    return { role: s.getAttribute("role"), now: s.getAttribute("aria-valuenow"),
             max: s.getAttribute("aria-valuemax"), text: s.getAttribute("aria-valuetext"),
             label: s.getAttribute("aria-label") }; })()`);
  if (slider.role !== "slider") add("P1", "a11y", "seek bar is not exposed as a slider", slider);
  if (!slider.now || Math.abs(+slider.now - 30) > 2) add("P1", "a11y", "seek bar aria-valuenow does not follow the position", slider);
  if (!slider.max) add("P2", "a11y", "seek bar has no aria-valuemax", slider);

  /* ---------- visible focus ---------- */
  // walk in with the keyboard so :focus-visible applies, exactly like a TalkBack/keyboard user
  for (let i = 0; i < 24; i++) {
    await send("Input.dispatchKeyEvent", { type: "keyDown", key: "Tab", code: "Tab", windowsVirtualKeyCode: 9 });
    await send("Input.dispatchKeyEvent", { type: "keyUp", key: "Tab", code: "Tab", windowsVirtualKeyCode: 9 });
    const onSlot = await ev(`!!(document.activeElement && document.activeElement.classList && document.activeElement.classList.contains("slot"))`);
    if (onSlot) break;
  }
  const focus = await ev(`(() => {
    const b = document.activeElement || document.body;
    const s = getComputedStyle(b);
    const out = { active: (b.className || b.tagName) + "", outline: s.outlineStyle + " " + s.outlineWidth, shadow: s.boxShadow };
    b.blur(); return out; })()`);
  if (/none 0px|none 0/.test(focus.outline) && (!focus.shadow || focus.shadow === "none")) {
    add("P1", "a11y", "no visible focus indicator on transport controls", focus);
  }

  /* ---------- reduced motion ---------- */
  await send("Emulation.setEmulatedMedia", { features: [{ name: "prefers-reduced-motion", value: "reduce" }] });
  await ev(`showChrome(); openDrawer(null)`); await sleep(60);
  const motion = await ev(`(() => { const d = document.querySelector("#drawer");
    const s = getComputedStyle(d); return { transition: s.transitionDuration, animate: s.animationName }; })()`);
  if (parseFloat(motion.transition) > 0.05) add("P2", "motion", "drawer still animates under prefers-reduced-motion", motion);
  await ev(`closeDrawer()`);
  await send("Emulation.setEmulatedMedia", { features: [] });

  /* ---------- 130 % text scale ---------- */
  await send("Page.navigate", { url: BUST() }); await sleep(800);
  await ev(`document.documentElement.style.fontSize = "130%"`);
  await sleep(200);
  const scaled = await ev(`(() => {
    const clipped = [];
    document.querySelectorAll(".folder-name, .file-name, .appbar-title, #banner").forEach((e) => {
      if (e.scrollWidth > e.clientWidth + 1) clipped.push(e.textContent.trim().slice(0, 24));
    });
    const bar = document.querySelector("#libBar") || document.querySelector(".appbar");
    const row = document.querySelector(".folder-row").getBoundingClientRect();
    const name = document.querySelector(".folder-name").getBoundingClientRect();
    return { clipped, barH: Math.round(bar.getBoundingClientRect().height),
             rowH: Math.round(row.height), textInside: name.bottom <= row.bottom && name.top >= row.top }; })()`);
  if (scaled.clipped.length) add("P2", "text-scale", "text clips at 130 % font scale", scaled.clipped);
  if (!scaled.textInside) add("P1", "text-scale", "row text leaves its row at 130 % font scale", scaled);
  await ev(`document.documentElement.style.fontSize = ""`);

  /* ---------- landscape composition ---------- */
  await send("Emulation.setDeviceMetricsOverride", { width: 844, height: 390, deviceScaleFactor: 2, mobile: true });
  await send("Page.navigate", { url: BUST() }); await sleep(800);
  await ev(`document.querySelector("[data-folder='SKFixtures']").click()`); await sleep(140);
  await ev(`document.querySelector("[data-file='sample']").click()`); await sleep(900);
  await ev(`document.querySelector("#video").pause(); document.querySelector("#video").currentTime = 3; showChrome()`); await sleep(600);
  const land = await ev(`(() => {
    const r = (s) => { const e = document.querySelector(s); const b = e.getBoundingClientRect();
      return { x: Math.round(b.x), y: Math.round(b.y), w: Math.round(b.width), h: Math.round(b.height) }; };
    const sub = document.querySelector("#subline");
    const hasText = sub.textContent.trim().length > 0;
    const video = document.querySelector("#video").getBoundingClientRect();
    return { video: { y: Math.round(video.y), h: Math.round(video.height) },
             sub: hasText ? r("#subline") : null, top: r("#topBar"), bottom: r("#bottomBar"),
             overflowY: document.documentElement.scrollHeight - document.documentElement.clientHeight,
             transport: r(".transport") }; })()`);
  if (land.overflowY > 0) add("P1", "landscape", "landscape page scrolls", land);
  if (land.sub && land.sub.y + land.sub.h > land.bottom.y) add("P1", "landscape", "subtitle overlaps the bottom band in landscape", land);
  if (land.bottom.y + land.bottom.h > 390) add("P1", "landscape", "bottom band leaves the viewport in landscape", land);
  if (land.video.h < 200) add("P2", "landscape", "video area is squeezed in landscape", land);

  /* ---------- state coverage: every chrome state reachable ---------- */
  const states = await ev(`(() => {
    const seen = {};
    seen["chrome up"] = !document.querySelector("#topBar").classList.contains("out");
    lockScreen(); seen["locked"] = S.locked && document.querySelector("#topBar").classList.contains("out");
    unlockScreen(); seen["unlocked"] = !S.locked;
    openDrawer(null); seen["drawer"] = !document.querySelector("#drawer").hidden;
    closeDrawer(); openSpeed(); seen["speed sheet"] = !document.querySelector("#sheet").hidden;
    closeSheet(); return seen; })()`);
  Object.entries(states).forEach(([k, v]) => { if (!v) add("P1", "states", `state not reachable: ${k}`); });

  ws.close(); chrome.kill("SIGKILL");
  const counts = ["P0", "P1", "P2", "P3"].reduce((a, s) => (a[s] = findings.filter((f) => f.sev === s).length, a), {});
  fs.mkdirSync(OUT, { recursive: true });
  fs.writeFileSync(path.join(OUT, "craft.json"), JSON.stringify({ round: "B", generated: new Date().toISOString(), contrast, slider, focus, motion, scaled, landscape: land, counts, findings }, null, 1));
  console.log(JSON.stringify(counts));
  findings.forEach((f) => console.log(`${f.sev} ${f.area}: ${f.msg} ${JSON.stringify(f.evidence).slice(0, 220)}`));
  process.exit(findings.some((f) => f.sev === "P0" || f.sev === "P1") ? 1 : 0);
})().catch((e) => { console.error("CRAFT CRASHED:", e.message); process.exit(2); });

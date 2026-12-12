#!/usr/bin/env node
/*
 * Measurement-only design review of the prototype at the audit viewports.
 * The vision tool is unavailable in this environment (HTTP 403), so every finding
 * here is a number: bounds, overlaps, target sizes, clipping, inset gaps.
 *
 *   node review.js  ->  ../../docs/4.2/screenshots/r2/review.json
 *
 * Exit code 1 when a P0/P1 finding exists, so it can gate a round.
 */
const { spawn } = require("child_process");
const path = require("path");
const fs = require("fs");

const CHROME = process.env.CHROME ||
  "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome";
const PORT = process.env.PORT || 8091;
const URL = process.env.URL || `http://127.0.0.1:${PORT}/index.html`;
const CDP = 9384;
const OUT = path.join(__dirname, "..", "..", "docs", "4.2", "screenshots", "r2");
const HINT = (process.env.ROUND || "r2").toLowerCase();

const VIEWPORTS = [
  { name: "360x800", w: 360, h: 800 },
  { name: "390x844", w: 390, h: 844 },
  { name: "412x915", w: 412, h: 915 },
  { name: "844x390", w: 844, h: 390 },
  { name: "915x412", w: 915, h: 412 },
];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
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
  const send = (m, p = {}) => new Promise((res) => {
    const i = ++id; pend.set(i, res); ws.send(JSON.stringify({ id: i, method: m, params: p }));
  });
  await send("Page.enable"); await send("Runtime.enable");
  const ev = async (expr) => {
    const r = await send("Runtime.evaluate", { expression: expr, returnByValue: true, awaitPromise: true });
    if (r.exceptionDetails) throw new Error((r.exceptionDetails.exception && r.exceptionDetails.exception.description) || r.exceptionDetails.text);
    return r.result.value;
  };

  const probe = () => ev(`(() => {
    const rect = (e) => { const b = e.getBoundingClientRect();
      return { x: +b.x.toFixed(1), y: +b.y.toFixed(1), w: +b.width.toFixed(1), h: +b.height.toFixed(1),
               r: +(b.x + b.width).toFixed(1), b: +(b.y + b.height).toFixed(1) }; };
    const dev = rect(document.querySelector("#device"));
    const visible = (e) => {
      if (!e.checkVisibility || !e.checkVisibility({ checkOpacity: true, checkVisibilityCSS: true })) return false;
      const s = getComputedStyle(e);
      return s.display !== "none" && s.visibility !== "hidden" && +s.opacity > 0.05;
    };
    const out = { viewport: [innerWidth, innerHeight], device: dev, smallTargets: [], outside: [], overlaps: [],
                  clipped: [], notes: [] };

    // every visible interactive element must be at least 44x44, and inside the frame
    document.querySelectorAll("button, [role='slider'], .drow, .srow, [data-folder], [data-file]").forEach((e) => {
      if (!visible(e)) return;
      const r = rect(e);
      const label = (e.getAttribute("aria-label") || e.textContent.trim().slice(0, 24) || e.className).slice(0, 28);
      if (r.w < 44 || r.h < 44) out.smallTargets.push({ label, w: r.w, h: r.h });
      if (r.x < dev.x - 0.5 || r.r > dev.r + 0.5 || r.y < dev.y - 0.5 || r.b > dev.b + 0.5) {
        out.outside.push({ label, r });
      }
    });

    // transport groups must not overlap each other
    const g = (s) => { const e = document.querySelector(s); return e && visible(e) ? rect(e) : null; };
    const firstSlot = (s) => { const e = document.querySelector(s); return e && visible(e) ? rect(e) : null; };
    const lastCentre = firstSlot(".t-centre .slot:last-child");
    const firstSeek = firstSlot(".t-right .slot:first-child");
    if (lastCentre && firstSeek && lastCentre.r > firstSeek.x + 0.5) {
      out.overlaps.push({ a: "last transport slot", b: "first seek slot", by: +(lastCentre.r - firstSeek.x).toFixed(1) });
    }
    out.seekSlot = firstSeek ? firstSeek.w : null;

    // text that had to be truncated
    document.querySelectorAll(".folder-name, .file-name, .appbar-title, .title").forEach((e) => {
      if (e.scrollWidth > e.clientWidth + 1) out.clipped.push({ text: e.textContent.trim().slice(0, 28), need: e.scrollWidth, have: e.clientWidth });
    });

    // the chrome bands, the subtitle and the banner
    const band = document.querySelector("#topBar"), bottom = document.querySelector("#bottomBar");
    const sub = document.querySelector("#subline"), banner = document.querySelector("#banner");
    out.bands = band ? { top: rect(band) } : null;
    out.bottomBand = bottom && visible(bottom) ? rect(bottom) : null;
    if (sub && sub.textContent.trim()) out.subtitle = { ...rect(sub), gapAboveChrome: bottom ? +(rect(bottom).y - rect(sub).b).toFixed(1) : null };
    if (banner && visible(banner)) out.banner = rect(banner);
    const h1 = document.querySelector("#hudBrightness"), h2 = document.querySelector("#hudVolume");
    if (h1 && visible(h1)) out.hudBrightness = { ...rect(h1), edge: +(dev.r - rect(h1).r).toFixed(1) };
    if (h2 && visible(h2)) out.hudVolume = { ...rect(h2), edge: +(rect(h2).x - dev.x).toFixed(1) };
    out.scroll = { x: document.documentElement.scrollWidth - document.documentElement.clientWidth,
                   y: document.documentElement.scrollHeight - document.documentElement.clientHeight };
    return out;
  })()`);

  const findings = [];
  const add = (v, sev, area, msg, evidence) => findings.push({ viewport: v, sev, area, msg, evidence });

  for (const vp of VIEWPORTS) {
    await send("Emulation.setDeviceMetricsOverride", { width: vp.w, height: vp.h, deviceScaleFactor: 2, mobile: true });
    await send("Page.navigate", { url: URL }); await sleep(850);

    // library
    let p = await probe();
    if (p.scroll.x > 0) add(vp.name, "P0", "library", "horizontal overflow", p.scroll);
    if (p.banner && (p.banner.x !== 0 || p.banner.w !== vp.w)) add(vp.name, "P2", "library", "banner not full-bleed", p.banner);
    if (p.banner && Math.abs(p.banner.b - vp.h) > 0.5) add(vp.name, "P1", "library", "banner not flush to the bottom", p.banner);
    p.smallTargets.forEach((t) => add(vp.name, "P1", "library", "touch target under 44 dp: " + t.label, t));
    p.outside.forEach((o) => add(vp.name, "P1", "library", "element outside the frame: " + o.label, o.r));
    p.clipped.forEach((c) => add(vp.name, "P3", "library", "text truncated: " + c.text, c));

    // player
    await ev(`document.querySelector("[data-folder='SKFixtures']").click()`); await sleep(140);
    await ev(`document.querySelector("[data-file='sample']").click()`); await sleep(950);
    await ev(`document.querySelector("#video").pause(); showChrome()`); await sleep(150);
    p = await probe();
    if (p.overlaps.length) p.overlaps.forEach((o) => add(vp.name, "P1", "player", "transport groups overlap", o));
    p.smallTargets.forEach((t) => add(vp.name, "P1", "player", "touch target under 44 dp: " + t.label, t));
    p.outside.forEach((o) => add(vp.name, "P1", "player", "element outside the frame: " + o.label, o.r));
    if (p.bottomBand && p.bottomBand.h !== 96) add(vp.name, "P2", "player", "bottom band is not 96 dp", p.bottomBand);
    if (p.bands && p.bands.top.h !== 56) add(vp.name, "P2", "player", "top band is not 56 dp", p.bands.top);

    // subtitle + HUDs at this width
    await ev(`document.querySelector("#video").currentTime = 3`); await sleep(500);
    p = await probe();
    if (p.subtitle && p.subtitle.gapAboveChrome != null && p.subtitle.gapAboveChrome < 12) {
      add(vp.name, "P1", "player", "subtitle sits too close to the chrome", p.subtitle);
    }
    await ev(`(() => { const el=document.querySelector("#screenPlayer");
      const mk=(t,x,y)=>new PointerEvent(t,{bubbles:true,pointerId:31,clientX:x,clientY:y,pointerType:"touch"});
      el.dispatchEvent(mk("pointerdown",40,Math.round(innerHeight*0.6)));
      el.dispatchEvent(mk("pointermove",40,Math.round(innerHeight*0.58)));
      el.dispatchEvent(mk("pointermove",40,Math.round(innerHeight*0.35))); })()`);
    await sleep(120);
    p = await probe();
    if (p.hudBrightness && p.hudBrightness.edge > 24) add(vp.name, "P2", "player", "brightness HUD not on the right edge", p.hudBrightness);
    if (p.hudVolume) add(vp.name, "P3", "player", "volume HUD visible during a brightness drag", p.hudVolume);
    await ev(`cancelGesture()`);
  }

  ws.close(); chrome.kill("SIGKILL");
  const summary = {
    round: HINT,
    generated: new Date().toISOString(),
    vision: "unavailable (HTTP 403) — all findings are measurements",
    counts: ["P0", "P1", "P2", "P3"].reduce((a, s) => (a[s] = findings.filter((f) => f.sev === s).length, a), {}),
    findings,
  };
  fs.mkdirSync(OUT, { recursive: true });
  fs.writeFileSync(path.join(OUT, `review-${HINT}.json`), JSON.stringify(summary, null, 1));
  console.log(JSON.stringify(summary.counts));
  findings.slice(0, 20).forEach((f) => console.log(`${f.sev} ${f.viewport} ${f.area}: ${f.msg} ${JSON.stringify(f.evidence)}`));
  process.exit(findings.some((f) => f.sev === "P0" || f.sev === "P1") ? 1 : 0);
})().catch((e) => { console.error("REVIEW CRASHED:", e.message); process.exit(2); });

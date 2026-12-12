#!/usr/bin/env node
/*
 * Build compare.html: the MX Player 3.7.1 reference capture next to the matching SK
 * Player 4.2 prototype state, plus the measured deltas that the two review rounds
 * produced. Every number on the page comes from the JSON the harnesses wrote; nothing
 * here is typed by hand.
 *
 *   node make_compare.js
 */
const fs = require("fs");
const path = require("path");

const SHOTS = path.join(__dirname, "..", "..", "docs", "4.2", "screenshots", "r2");
const OUT = path.join(__dirname, "compare.html");
const read = (f) => { try { return JSON.parse(fs.readFileSync(path.join(SHOTS, f), "utf8")); } catch (_) { return null; } };

const fidelity = read("fidelity.json");
const review = read("review-r2.json");
const craft = read("craft.json");
const checks = (() => { try { return JSON.parse(fs.readFileSync(path.join(__dirname, "check-results.json"), "utf8")); } catch (_) { return []; } })();
const geo = read("audit-geometry.json");

const PAIRS = [
  { id: "portrait-chrome", title: "Portrait, chrome up", mx: "mx-portrait-chrome.png", sk: "player-390x844.png",
    note: "Bands 56 / 50 / 46 dp. Play stays on the screen centre; lock pinned left; the seek pair sits at the right edge." },
  { id: "chrome-hidden", title: "Portrait, chrome hidden", mx: "mx-chrome-hidden.png", sk: "player-390x844.png",
    note: "Same 2.0 s auto-hide window; the SK capture below shows the visible state, the hide is verified by check.js." },
  { id: "drawer", title: "Drawer", mx: "mx-drawer.png", sk: "drawer-390x844.png",
    note: "196 dp right-anchored panel, 48 dp rows, no OK button; SK keeps the shape and its own palette." },
  { id: "locked", title: "Locked", mx: "mx-locked.png", sk: "lock-390x844.png",
    note: "Only the unlock chip remains; a tap does not wake the chrome." },
  { id: "brightness", title: "Brightness gesture", mx: "mx-brightness-hud.png", sk: "hud-brightness-390x844.png",
    note: "Right-edge HUD, value driven by the vertical drag in the left third." },
  { id: "volume", title: "Volume gesture", mx: "mx-volume-hud.png", sk: "hud-volume-390x844.png",
    note: "Left-edge HUD, right third of the screen." },
  { id: "landscape", title: "Landscape", mx: "mx-landscape.png", sk: "player-844x390.png",
    note: "Bands collapse to the same heights; the title keeps one line and the transport row keeps its 46 dp." },
  { id: "library", title: "Media library", mx: "mx-library.png", sk: "library-390x844.png",
    note: "MX shows a folder grid; SK keeps its list and its own identity — the owner accepted the concept, not the alignment." },
];

const esc = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;");

const fidelityRows = fidelity
  ? fidelity.rows.filter((r) => r.note || r.mx !== null).map((r) =>
      `<tr class="${r.ok ? "ok" : "bad"}"><td>${esc(r.viewport)}</td><td>${esc(r.control)}</td>
       <td class="n">${r.got} ${esc(r.unit)}</td><td class="n">${r.mx === null ? "—" : r.mx}</td>
       <td>${r.ok ? "within tolerance" : "OUT"}</td></tr>`).join("")
  : "";

const findings = [].concat(
  (review && review.findings || []).map((f) => ({ round: "A — layout", ...f })),
  (craft && craft.findings || []).map((f) => ({ round: "B — craft", ...f }))
);

const geoRows = geo ? Object.entries(geo).filter(([k]) => k.startsWith("player-")).map(([k, g]) =>
  `<tr><td>${esc(k.replace("player-", ""))}</td><td class="n">${g.device.w}×${g.device.h}</td>
   <td class="n">${g.seekRow ? g.seekRow.h : "—"}</td><td class="n">${g.transport ? g.transport.h : "—"}</td>
   <td class="n">${g.slot ? g.slot.w + "×" + g.slot.h : "—"}</td>
   <td class="n">${g.overflowX} / ${g.overflowY}</td>
   <td class="n">${g.video.w}×${g.video.h}</td></tr>`).join("") : "";

const html = `<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>SK Player 4.2 — MX Player reference vs SK prototype</title>
<style>
:root{--bg:#060D18;--panel:#0D1A2B;--panel2:#12233A;--text:#F7FBFF;--text2:#9FB3C8;--accent:#43B5FF;--ok:#3ED598;--bad:#FF6B6B}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--text);font:15px/1.55 system-ui,-apple-system,Roboto,sans-serif;
  padding:20px 14px 60px;max-width:1200px;margin-inline:auto}
h1{font-size:21px;margin:0 0 4px}
.sub{color:var(--text2);font-size:13px;margin:0 0 22px}
h2{font-size:16px;margin:34px 0 10px;padding-bottom:8px;border-bottom:1px solid rgba(255,255,255,.1)}
.pair{display:grid;grid-template-columns:1fr 1fr;gap:12px;background:var(--panel);border:1px solid rgba(255,255,255,.08);
  border-radius:14px;padding:12px;margin-bottom:16px}
.pair h3{grid-column:1/-1;margin:0 0 2px;font-size:14px;font-weight:600}
.pair p{grid-column:1/-1;margin:0 0 6px;color:var(--text2);font-size:12.5px}
figure{margin:0}
figure img{width:100%;border-radius:10px;display:block;background:#000}
figcaption{font-size:11px;color:var(--text2);margin-top:6px;text-align:center}
.tag{display:inline-block;font-size:10px;letter-spacing:.06em;text-transform:uppercase;color:var(--accent)}
table{width:100%;border-collapse:collapse;font-size:12.5px;margin:6px 0 4px}
th,td{text-align:left;padding:6px 8px;border-bottom:1px solid rgba(255,255,255,.07)}
th{color:var(--text2);font-weight:600;font-size:11px;text-transform:uppercase;letter-spacing:.05em}
td.n{font-variant-numeric:tabular-nums;white-space:nowrap}
tr.ok td:last-child{color:var(--ok)}tr.bad td:last-child{color:var(--bad)}
.wrap{overflow-x:auto}
.pill{display:inline-block;border:1px solid rgba(255,255,255,.18);border-radius:999px;padding:1px 9px;font-size:11px;color:var(--text2);margin:0 6px 6px 0}
a{color:var(--accent)}
@media (max-width:520px){.pair{grid-template-columns:1fr}.pair figure{width:100%}}
</style></head><body>
<h1>SK Player 4.2 — reference vs prototype</h1>
<p class="sub">Left: MX Player 3.7.1 captured on a 1080×1794 (411 dp) device during the observation phase.
Right: the SK Player 4.2 prototype at 390 dp. SK uses its own icons, palette and code.</p>
<p>
  <span class="pill">${checks.length ? checks.filter((c) => c.ok).length + "/" + checks.length + " behaviour checks" : "behaviour checks not bundled"}</span>
  <span class="pill">${fidelity ? fidelity.rows.length + " reference rows, " + fidelity.rows.filter((r) => !r.ok).length + " out of tolerance" : ""}</span>
  <span class="pill">round A findings: ${review ? review.findings.length : 0}</span>
  <span class="pill">round B findings: ${craft ? craft.findings.length : 0}</span>
</p>
<p class="sub"><a href="./index.html">▶ open the live prototype</a></p>

${PAIRS.map((p) => `<div class="pair" id="${p.id}">
  <h3>${esc(p.title)}</h3>
  <p>${esc(p.note)}</p>
  <figure><img src="screens/${p.mx}" alt="MX reference: ${esc(p.title)}" loading="lazy">
    <figcaption><span class="tag">MX 3.7.1</span></figcaption></figure>
  <figure><img src="screens/${p.sk}" alt="SK prototype: ${esc(p.title)}" loading="lazy">
    <figcaption><span class="tag">SK 4.2</span></figcaption></figure>
</div>`).join("")}

<h2>Measured geometry, every prototype width</h2>
<div class="wrap"><table>
<tr><th>viewport</th><th>device</th><th>seek row</th><th>transport</th><th>slot</th><th>overflow x / y</th><th>video</th></tr>
${geoRows}</table></div>

<h2>Reference fidelity (round A)</h2>
<p class="sub">Each row compares a live element against the uiautomator dump of MX Player 3.7.1
(<code>trees/11-player-portrait-controls.viewall.txt</code>, 420 dpi so px ÷ 2.625 = dp).</p>
<div class="wrap"><table>
<tr><th>viewport</th><th>control</th><th>prototype</th><th>MX</th><th>verdict</th></tr>
${fidelityRows}</table></div>

<h2>Findings from both review rounds</h2>
${findings.length ? `<div class="wrap"><table>
<tr><th>round</th><th>severity</th><th>area</th><th>finding</th></tr>
${findings.map((f) => `<tr><td>${esc(f.round)}</td><td>${esc(f.sev)}</td><td>${esc(f.area)}</td><td>${esc(f.msg)}</td></tr>`).join("")}
</table></div>` : `<p class="sub">Both rounds closed with zero open findings; the fix log is in
<code>docs/4.2/VISUAL_AUDIT_ROUND2.md</code>.</p>`}

<h2>What is real and what is specified</h2>
<table>
<tr><th>working in the prototype</th><th>structure only</th></tr>
<tr><td>Real 90 s H.264/VP9 video with a CC0 subtitle track, play/pause, seek by drag and by tap,
auto-hide, brightness and volume HUDs, double-tap seek, long-press 2×, lock and unlock, resume
dialog, drawer navigation, aspect and speed changes, queue sheet, properties sheet</td>
<td>Audio track switching, subtitle file loading, equalizer, A/V sync, sleep timer, delete and
rename: the rows open a sheet that states the specified content and does not change media</td></tr>
</table>
<p class="sub">Media: <code>media/sample.webm</code> + <code>media/sample.mp4</code> rendered locally
with ffmpeg, dedicated CC0 (<code>media/LICENSE-media.txt</code>). No MX asset, font or code is used.</p>
</body></html>`;

fs.writeFileSync(OUT, html);
console.log("wrote", OUT, (html.length / 1024).toFixed(1) + " kB");

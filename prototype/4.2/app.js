/* SK Player 4.2 prototype — original interaction code */
"use strict";
/* ------------------------------------------------------------------
   SK Player 4.2 interaction prototype.
   Numbers marked [M] are measured on MX Player 3.7.1 (see research/);
   the rest are the SK 4.2 spec values.
------------------------------------------------------------------ */
const $ = (s) => document.querySelector(s);

const S = {
  pos: 7,                 // seconds
  dur: 1200,              // 20:00 fixture
  playing: true,
  chrome: true,
  locked: false,
  bri: 0.5,
  vol: 0.33,
  speed: 1,
  holdSpeed: false,
  aspect: "Fit",
  drawerSection: null,    // remembered, like MX [M]
  screen: "library",
  folder: null,
  showRemaining: false,
};

const SEEK_WINDOW = 60;   // [M] full width = 60 s, duration independent
const AUTOHIDE_MS = 2000; // [M] 1.9-2.15 s while playing
const DBL_MS = 280;
const SLOP = 8;

let hideTimer = null, holdTimer = null, lastTap = null, drag = null;

/* ---------- formatting ---------- */
const fmt = (s) => {
  s = Math.max(0, Math.round(s));
  const m = Math.floor(s / 60), r = s % 60;
  return m + ":" + String(r).padStart(2, "0");
};
const pct = (v) => Math.round(v * 100) + "%";

/* ---------- library data ---------- */
const LIB = [
  { name: "SKFixtures", count: 9 },
  { name: "Movies", count: 24 },
  { name: "Download", count: 3 },
  { name: "Camera", count: 12 },
];
const FILES = [
  { name: "long_feature", dur: "20:00", chips: ["SRT"], res: "720p", resume: 0.09, neu: true },
  { name: "feature_small", dur: "01:30", chips: ["SRT"], res: "720p", resume: 0 },
  { name: "Portrait", dur: "00:20", chips: [], res: "720p", resume: 0 },
  { name: "clip_6", dur: "00:28", chips: [], res: "360p", resume: 0.4 },
  { name: "clip_5", dur: "00:25", chips: [], res: "360p", resume: 0 },
  { name: "clip_4", dur: "00:22", chips: [], res: "360p", resume: 0 },
];

/* ---------- render ---------- */
function renderLibrary() {
  const list = $("#libList");
  $("#libTitle").textContent = S.folder || "Library";
  if (!S.folder) {
    list.innerHTML = LIB.map((f) => `
      <div class="folder-row" data-folder="${f.name}">
        <div class="folder-ico"><svg class="ic" viewBox="0 0 24 24" aria-hidden="true" style="width:30px;height:30px;color:#43B5FF">
            <path d="M3 7.5 a1.5 1.5 0 0 1 1.5 -1.5 h4.2 l2 2.4 h7.8 a1.5 1.5 0 0 1 1.5 1.5 v8.6 a1.5 1.5 0 0 1 -1.5 1.5 h-14 a1.5 1.5 0 0 1 -1.5 -1.5 Z"
                  fill="rgba(67,181,255,.14)" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"/></svg>
          <span class="count-badge">${f.count}</span></div>
        <div>
          <div class="folder-name">${f.name}</div>
          <div class="folder-sub">${f.count} videos</div>
        </div>
      </div>`).join("");
  } else {
    list.innerHTML = FILES.map((f) => `
      <div class="file-row" data-file="${f.name}">
        <div class="thumb">
          ${f.neu ? '<span class="badge new">NEW</span>' : ""}
          <span class="badge dur">${f.dur}</span>
        </div>
        <div style="flex:1;min-width:0">
          <div class="file-name">${f.name}</div>
          <div class="file-chips">${f.chips.map((c) => `<span class="chip">${c}</span>`).join("")}<span class="chip">${f.res}</span></div>
        </div>
        <div class="row-more">⋮</div>
        ${f.resume ? `<div class="resume-bar"><i style="width:${f.resume * 100}%"></i></div>` : ""}
      </div>`).join("");
  }
  list.querySelectorAll("[data-folder]").forEach((el) =>
    el.onclick = () => { S.folder = el.dataset.folder; renderLibrary(); });
  list.querySelectorAll("[data-file]").forEach((el) =>
    el.onclick = () => { S.pos = 7; openPlayer(el.dataset.file); });
}

function renderClocks() {
  const elapsed = S.showRemaining ? "-" + fmt(S.dur - S.pos) : fmt(S.pos);
  $("#clockElapsed").textContent = elapsed;
  $("#clockDuration").textContent = S.showRemaining ? fmt(S.dur) : fmt(S.dur);
  const f = Math.min(1, S.pos / S.dur);
  $("#seekFill").style.width = (f * 100) + "%";
  $("#seekThumb").style.left = (f * 100) + "%";
  $("#bufFill").style.width = Math.min(100, f * 100 + 12) + "%";
  $("#stPos").textContent = fmt(S.pos);
  $("#stDur").textContent = fmt(S.dur);
  $("#stPlaying").textContent = S.playing ? "yes" : "no";
  $("#stChrome").textContent = S.chrome ? "up" : "hidden";
  $("#stLocked").textContent = S.locked ? "yes" : "no";
  $("#stBri").textContent = pct(S.bri);
  $("#stVol").textContent = pct(S.vol);
  $("#stSpeed").textContent = (S.holdSpeed ? 2 : S.speed) + "×";
  $("#stAspect").textContent = S.aspect;
  document.querySelector('[data-act="toggle"]').title = S.playing ? "Pause" : "Play";
  document.querySelector('[data-act="toggle"]').setAttribute("aria-label", S.playing ? "Pause" : "Play");
  const lockIcon = document.querySelector('[data-act="lock"] use');
  if (lockIcon) lockIcon.setAttribute("href", S.locked ? "#i-unlock" : "#i-lock");
  const lockLabel = document.querySelector('[data-act="lock"]');
  if (lockLabel) lockLabel.setAttribute("aria-label", S.locked ? "Unlock screen" : "Lock screen");
  const pg = document.querySelector("#playGlyph use");
  if (pg) pg.setAttribute("href", S.playing ? "#i-pause" : "#i-play");
}

/* ---------- chrome ---------- */
function showChrome(autoHide = true) {
  if (S.locked) return;
  S.chrome = true;
  $("#topBand").classList.remove("chrome-out");
  $("#bottomBand").classList.remove("chrome-out");
  clearTimeout(hideTimer);
  if (autoHide && S.playing) hideTimer = setTimeout(hideChrome, AUTOHIDE_MS);
  renderClocks();
}
function hideChrome() {
  S.chrome = false;
  $("#topBand").classList.add("chrome-out");
  $("#bottomBand").classList.add("chrome-out");
  closeDrawer(); closeSheet();
  renderClocks();
}
function toggleChrome() { S.chrome ? hideChrome() : showChrome(); }

/* ---------- player ---------- */
function openPlayer(name) {
  S.screen = "player";
  S.locked = false; S.chrome = true; S.playing = true; S.holdSpeed = false;
  $("#screenLibrary").classList.add("hidden");
  $("#screenPlayer").classList.remove("hidden");
  $("#topBand").querySelector(".ttl").textContent = name || "long_feature";
  $("#lockChip").style.opacity = 0;
  showChrome();
  const f = FILES.find((x) => x.name === name);
  if (f && f.resume > 0 && !S.resumeAsked) {
    S.resumeAsked = true;
    setTimeout(() => resumePrompt(f), 350);
  }
}

function resumePrompt(f) {
  const at = Math.round(f.resume * S.dur);
  sheet(`<h3>Resume from ${fmt(at)}?</h3>
    <div class="srow" data-r="resume">Resume<span class="val">${fmt(at)}</span></div>
    <div class="srow" data-r="restart">Start over<span class="val">0:00</span></div>
    <div class="srow" data-r="never">Don't ask again<span class="val">setting</span></div>`).querySelectorAll("[data-r]")
    .forEach((el) => el.onclick = () => {
      if (el.dataset.r === "restart") S.pos = 0;
      if (el.dataset.r === "resume") S.pos = at;
      if (el.dataset.r === "never") toast("resume_prompt = never");
      closeSheet(); showChrome(); renderClocks();
    });
}

/* ---------- drawer ---------- */
const DRAWER = {
  Play: ["Speed", "Loop one", "Loop all", "Shuffle", "A-B repeat", "Sleep timer"],
  Display: ["Aspect ratio ▸", "Video zoom ▸", "Orientation ▸", "Decoder ▸", "Settings"],
  Audio: ["Audio track ▸", "Subtitle track ▸", "Equalizer", "Audio timing", "AV sync"],
  Subtitle: ["Subtitle off", "Load file…", "Subtitle style ▸", "Subtitle timing"],
  Tools: ["Properties", "Share", "Rename", "Delete"],
};
const DRAWER_FOOTER = ["Playback settings", "About"];

function openDrawer(section = S.drawerSection) {
  const d = $("#drawer");
  if (section) {
    S.drawerSection = section;
    d.innerHTML = `<div class="dhead" data-back="1">‹ ${section}</div>` +
      DRAWER[section].map((r) => `<div class="drow" data-row="${r}"><span class="lbl">${r}</span><span class="chev">›</span></div>`).join("");
  } else {
    d.innerHTML = Object.keys(DRAWER).map((k) =>
      `<div class="drow" data-section="${k}"><span class="lbl">${k}</span><span class="chev">›</span></div>`).join("") +
      `<div style="height:1px;background:rgba(255,255,255,.08)"></div>` +
      DRAWER_FOOTER.map((r) => `<div class="drow" data-row="${r}"><span class="lbl">${r}</span><span class="chev">›</span></div>`).join("");
  }
  d.classList.add("open");
  d.querySelectorAll("[data-section]").forEach((el) => el.onclick = () => openDrawer(el.dataset.section));
  d.querySelectorAll("[data-back]").forEach((el) => el.onclick = () => { S.drawerSection = null; openDrawer(null); });
  d.querySelectorAll("[data-row]").forEach((el) => el.onclick = () => onDrawerRow(el.dataset.row));
}
function closeDrawer() { $("#drawer").classList.remove("open"); }

/* Rows whose interaction belongs to production (equalizer bands, AV sync, subtitle
   style, sleep timer, zoom, orientation, share/delete) still open a sheet that
   states what the specified row contains. It is labelled, never disguised. */
const SPEC_CONTENT = {
  "Video zoom ▸": ["Fit to screen", "Stretch", "Crop", "100 %", "Custom"],
  "Orientation ▸": ["Auto (sensor)", "Landscape", "Portrait"],
  "Speed": null,
  "Sleep timer": ["Off", "15 min", "30 min", "45 min", "60 min", "End of video"],
  "Equalizer": ["Off / On", "60 Hz … 14 kHz bands, ±12 dB", "Preset: Flat / Vocal / Bass"],
  "Audio timing": ["AV sync −2000 … +2000 ms", "Per-stream offset"],
  "AV sync": ["Toggle: follow audio timestamps"],
  "Subtitle style ▸": ["Text size", "Colour", "Background", "Edge", "Position"],
  "Subtitle timing ▸": ["Delay −10 000 … +10 000 ms"],
  "Share": ["Android share sheet with the video URI"],
  "Rename": ["Inline name field, keeps the extension"],
  "Delete": ["Confirmation naming the file, then MediaStore delete"],
  "Loop one": ["Repeat the current item"],
  "Loop all": ["Repeat the queue"],
  "Shuffle": ["Random order for the queue"],
  "A-B repeat": ["Set A", "Set B", "Clear"],
  "Load file…": ["System document picker (SRT / ASS / VTT)"],
  "Subtitle off": ["Disable the current subtitle track"],
};

function openStub(title, rows) {
  sheet(`<h3>${title}</h3>
    <p style="margin:0 18px 8px;color:#9FB3C8;font-size:12px">Specified content — the prototype
    shows the structure, not a working control.</p>` +
    rows.map((r) => `<div class="srow">${r}<span class="val">spec</span></div>`).join("") +
    `<div class="srow" data-close="1">Close</div>`);
}

function onDrawerRow(row) {
  if (row.startsWith("Speed")) return openSpeed();
  if (row.startsWith("Aspect")) return openAspect();
  if (row.startsWith("Decoder")) return openDecoder();
  if (row.startsWith("Audio track")) return openTracks("audio");
  if (row.startsWith("Subtitle") && row.includes("track")) return openTracks("subtitle");
  if (row === "Properties") return openProperties();
  if (row === "Settings" || row === "Playback settings") return openSettings();
  if (row === "About") { closeDrawer(); return toast("SK Player 4.2-dev"); }
  const spec = SPEC_CONTENT[row] || SPEC_CONTENT[row.replace(" ▸", "")];
  closeDrawer();
  if (spec) return openStub(row.replace(" ▸", ""), spec);
  toast(row);
}

/* ---------- sheets ---------- */
function sheet(html) {
  const s = $("#sheet");
  s.innerHTML = html; s.classList.add("open");
  s.querySelectorAll("[data-close]").forEach((el) => el.onclick = closeSheet);
  return s;
}
function closeSheet() { $("#sheet").classList.remove("open"); }

function openSpeed() {
  const s = sheet(`<h3>Playback speed</h3>
    <div class="chips">${[0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2].map((v) =>
      `<button data-sp="${v}" class="${v === S.speed ? "on" : ""}">${v}×</button>`).join("")}</div>
    <div class="field"><input id="spField" value="${Math.round(S.speed * 100)}"><span>%</span></div>
    <div class="srow" data-close="1">Done</div>`);
  s.querySelectorAll("[data-sp]").forEach((b) => b.onclick = () => {
    S.speed = parseFloat(b.dataset.sp); renderClocks(); openSpeed();
  });
  const f = s.querySelector("#spField");
  f.onchange = () => { S.speed = Math.max(0.1, Math.min(4, (parseFloat(f.value) || 100) / 100)); renderClocks(); openSpeed(); };
}

function openAspect() {
  const list = ["Fit", "Crop", "Fill", "Original", "1:1", "4:3", "16:9", "16:10",
                "21:9 (2.33:1)", "64:27 (2.37:1)", "2.21:1", "2.35:1", "2.39:1", "5:4"];
  const s = sheet(`<h3>Aspect ratio</h3>` + list.map((v) =>
    `<div class="srow" data-as="${v}">${v}${v === S.aspect ? '<span class="tick"><svg class="ic sm" viewBox="0 0 24 24" aria-hidden="true"><use href="#i-check"/></svg></span>' : ""}</div>`).join(""));
  s.querySelectorAll("[data-as]").forEach((el) => el.onclick = () => {
    S.aspect = el.dataset.as; applyAspect(); renderClocks(); closeSheet(); showChrome();
  });
}
const ASPECT_CSS = {
  Fit: "", Crop: "transform:scale(1.12)", Fill: "transform:scale(1.18)", Original: "transform:scale(1)",
};
function applyAspect() {
  const v = document.querySelector("#screenPlayer .video");
  v.style.transform = ""; v.style.backgroundSize = "";
  if (S.aspect === "Crop") v.style.transform = "scale(1.12)";
  else if (S.aspect === "Fill") v.style.transform = "scale(1.18)";
  else if (S.aspect === "Original") v.style.transform = "scale(1)";
  else if (!["Fit"].includes(S.aspect)) { v.style.transform = "scale(1.06)"; }
}

function openDecoder() {
  const rows = [
    ["HW decoder", "Media3 hardware", true],
    ["HW+ decoder", "no async decoder on this device", false],
    ["SW decoder", "software fallback", true],
  ];
  const s = sheet(`<h3>Select decoder</h3>` + rows.map(([n, d, ok]) =>
    `<div class="srow" ${ok ? "" : 'style="opacity:.45"'}>${n}<span class="val">${d}</span></div>`).join("") +
    `<div class="srow" data-close="1">Cancel</div>`);
  s.querySelectorAll(".srow").forEach((el) => el.onclick = () => {
    const t = el.textContent;
    if (t.includes("HW+")) return;
    if (t.includes("SW")) document.querySelector('[data-act="decoder"] .pill').textContent = "SW";
    if (t.includes("HW decoder")) document.querySelector('[data-act="decoder"] .pill').textContent = "HW";
    closeSheet(); showChrome(); toast("Decoder switched — restarting at " + fmt(S.pos));
  });
}

function openTracks(kind) {
  const rows = kind === "audio"
    ? ["Audio track #1 - English", "Audio track #2 - Tamil", "Disable"]
    : ["Off", "Track #1 - English (SRT)", "Load file…"];
  const s = sheet(`<h3>${kind === "audio" ? "Audio track" : "Subtitle track"}</h3>` +
    rows.map((r, i) => `<div class="srow" data-t="${i}">${r}${i === (kind === "audio" ? 0 : 1) ? '<span class="tick"><svg class="ic sm" viewBox="0 0 24 24" aria-hidden="true"><use href="#i-check"/></svg></span>' : ""}</div>`).join("") +
    `<div class="srow" data-close="1">Cancel</div>`);
  s.querySelectorAll("[data-t]").forEach((el) => el.onclick = () => {
    closeSheet(); showChrome();
    if (el.textContent.includes("Off")) $("#subtitle").style.opacity = 0;
    else if (el.textContent.includes("Track #1")) $("#subtitle").style.opacity = 1;
  });
}

function openProperties() {
  const rows = [["File", "long_feature.mkv"], ["Location", "/storage/emulated/0/Movies/SKFixtures/"],
    ["Size", "100 MB (100,271,828 bytes)"], ["Duration", "20:00"], ["Resolution", "1280 × 720"],
    ["Codec", "H.264 / AAC"], ["Audio tracks", "2 (eng, tam)"], ["Subtitle tracks", "1 (SRT)"]];
  sheet(`<h3>Properties</h3>` + rows.map(([k, v]) => `<div class="prop"><b>${k}</b><span>${v}</span></div>`).join("") +
    `<div class="srow" data-close="1">Close</div>`);
}

function openSettings() {
  sheet(`<h3>Playback settings</h3>` + ["Subtitle style", "Audio timing", "Subtitle timing", "Equalizer",
    "Background audio", "Picture-in-picture", "Fullscreen"] .map((r) =>
    `<div class="srow" data-close="1">${r}</div>`).join("") +
    `<div class="srow" data-close="1">Done</div>`);
}

function toast(msg) {
  const t = document.createElement("div");
  t.textContent = msg;
  t.style.cssText = "position:absolute;left:50%;bottom:118px;transform:translateX(-50%);background:rgba(13,26,43,.96);border:1px solid #24344a;color:#F7FBFF;padding:8px 14px;border-radius:10px;font-size:13px;z-index:20";
  $("#screenPlayer").appendChild(t);
  setTimeout(() => t.remove(), 1600);
}

/* ---------- lock ---------- */
function lockScreen() {
  S.locked = true;
  hideChrome();
  $("#drawer").classList.remove("open");
  setTimeout(() => { if (S.locked) $("#lockChip").style.opacity = 1; }, 700);
  renderClocks();
}
function unlockScreen() {
  S.locked = false;
  $("#lockChip").style.opacity = 0;
  showChrome();
}

/* ---------- transport ---------- */
function act(name) {
  switch (name) {
    case "toggle": S.playing = !S.playing; if (S.playing) showChrome(); else showChrome(false); break;
    case "rew10": S.pos = Math.max(0, S.pos - 10); break;
    case "fwd10": S.pos = Math.min(S.dur, S.pos + 10); break;
    case "prev": S.pos = S.pos > 3 ? 0 : Math.max(0, S.pos - 60); break;
    case "next": S.pos = Math.min(S.dur, S.pos + 60); break;
    case "lock": return lockScreen();
    case "drawer": closeDrawer(); openDrawer(null); break;
    case "decoder": openDecoder(); break;
    case "playlist": sheet(`<h3>Queue · ${FILES.length} items</h3>` + FILES.map((f, i) =>
      `<div class="srow">${i === 0 ? "▶ " : ""}${f.name}<span class="val">${f.dur}</span></div>`).join("") +
      `<div class="srow" data-close="1">Close</div>`); break;
    case "back": backToLibrary(); break;
  }
  renderClocks();
  showChrome();
}
function backToLibrary() {
  S.screen = "library";
  $("#screenPlayer").classList.add("hidden");
  $("#screenLibrary").classList.remove("hidden");
  renderLibrary();
}

/* ---------- gestures ---------- */
const video = () => $("#screenPlayer");

function localFrac(e) {
  const r = video().getBoundingClientRect();
  return { x: e.clientX - r.left, y: e.clientY - r.top, w: r.width, h: r.height };
}

function onDown(e) {
  if (S.screen !== "player") return;
  if (e.target.closest(".band,#drawer,.sheet,#lockChip")) return;
  if (S.locked) return;
  // spec §2.9: a second pointer cancels an in-flight drag (pinch intent) and must
  // commit nothing; the preview is rolled back to the live position
  if (drag) {
    clearTimeout(holdTimer);
    drag = null;
    $("#brightnessHud").classList.remove("show");
    $("#volumeHud").classList.remove("show");
    $("#seekBubble").style.opacity = 0;
    renderClocks();
    return;
  }
  const p = localFrac(e);
  drag = { x0: p.x, y0: p.y, x: p.x, y: p.y, w: p.w, h: p.h, mode: null, base: S.pos,
           baseBri: S.bri, baseVol: S.vol, moved: false, commit: null };
  holdTimer = setTimeout(() => {
    if (drag && !drag.mode) {
      S.holdSpeed = true; $("#speedChip").style.opacity = 1; renderClocks();
      drag.held = true;
    }
  }, 400);
  try { video().setPointerCapture(e.pointerId); } catch (_) { /* synthetic events have no capture */ }
}

function onMove(e) {
  if (!drag) return;
  const p = localFrac(e);
  drag.x = p.x; drag.y = p.y;
  const dx = p.x - drag.x0, dy = p.y - drag.y0;
  if (!drag.mode) {
    if (Math.abs(dx) < SLOP && Math.abs(dy) < SLOP) return;
    clearTimeout(holdTimer);
    if (Math.abs(dx) > Math.abs(dy)) drag.mode = "seek";
    else drag.mode = drag.x0 < drag.w / 3 ? "bri" : drag.x0 > (drag.w * 2) / 3 ? "vol" : "inert";
    if (drag.mode === "seek") { showChrome(false); }
    drag.moved = true;
  }
  if (drag.mode === "seek") {
    const delta = (dx / drag.w) * SEEK_WINDOW;         // [M] 60 s per full width
    const target = Math.max(0, Math.min(S.dur, drag.base + delta));
    drag.commit = target;
    const b = $("#seekBubble");
    b.textContent = fmt(target) + "  (" + (delta >= 0 ? "+" : "−") + fmt(Math.abs(delta)) + ")";
    b.style.opacity = 1;
    const f = target / S.dur;
    $("#seekFill").style.width = (f * 100) + "%";
    $("#seekThumb").style.left = (f * 100) + "%";
    $("#clockElapsed").textContent = fmt(target);
  } else if (drag.mode === "bri" || drag.mode === "vol") {
    const d = -(dy / drag.h);                          // up = more
    if (drag.mode === "bri") {
      S.bri = Math.max(0.01, Math.min(1, drag.baseBri + d));
      $("#briBar").style.height = (S.bri * 100) + "%";
      $("#briVal").textContent = pct(S.bri);
      $("#brightnessHud").classList.add("show");
    } else {
      S.vol = Math.max(0, Math.min(1, drag.baseVol + d));
      $("#volBar").style.height = (S.vol * 100) + "%";
      $("#volVal").textContent = pct(S.vol);
      $("#volumeHud").classList.add("show");
    }
    renderClocks();
  }
}

function onUp(e) {
  clearTimeout(holdTimer);
  if (!drag) return;
  $("#brightnessHud").classList.remove("show");
  $("#volumeHud").classList.remove("show");
  $("#seekBubble").style.opacity = 0;
  if (S.holdSpeed) {
    S.holdSpeed = false; $("#speedChip").style.opacity = 0; renderClocks();
  }
  const p = localFrac(e);
  const dx = p.x - drag.x0, dy = Math.abs(p.y - drag.y0);
  const wasDrag = drag.mode && drag.mode !== "inert" && (Math.abs(dx) > SLOP || dy > SLOP);
  if (drag.commit != null) { S.pos = drag.commit; }
  drag = null;
  if (!wasDrag && !S.holdSpeed) {
    const now = Date.now();
    const zone = p.x < p.w / 3 ? "left" : p.x > (p.w * 2) / 3 ? "right" : "centre";
    if (lastTap && now - lastTap.t < DBL_MS && lastTap.zone === zone) {
      lastTap = null;
      if (zone === "left" || zone === "right") {
        const d = zone === "left" ? -10 : 10;
        S.pos = Math.max(0, Math.min(S.dur, S.pos + d));
        const b = $("#seekBubble");
        b.textContent = fmt(S.pos) + "  (" + (d > 0 ? "+" : "−") + "0:10)";
        b.style.opacity = 1;
        setTimeout(() => { b.style.opacity = 0; }, 700);
      } else { S.playing = !S.playing; }
      showChrome();
    } else {
      lastTap = { t: now, zone };
      toggleChrome();
    }
  } else {
    showChrome();
  }
  renderClocks();
}

/* ---------- wiring ---------- */
$("#screenPlayer").addEventListener("pointerdown", onDown);
$("#screenPlayer").addEventListener("pointermove", onMove);
$("#screenPlayer").addEventListener("pointerup", onUp);
$("#screenPlayer").addEventListener("pointercancel", onUp);

$("#lockChip").onclick = unlockScreen;

document.querySelectorAll("[data-act]").forEach((b) =>
  b.onclick = (e) => { e.stopPropagation(); act(b.dataset.act); });

/* seek bar: tap and drag */
const bar = $("#seekBar");
let barDrag = false;
function barSeek(e) {
  const r = bar.getBoundingClientRect();
  const f = Math.max(0, Math.min(1, (e.clientX - r.left) / r.width));
  S.pos = f * S.dur;
  renderClocks();
}
bar.addEventListener("pointerdown", (e) => { barDrag = true; barSeek(e); bar.setPointerCapture(e.pointerId); });
bar.addEventListener("pointermove", (e) => { if (barDrag) barSeek(e); });
bar.addEventListener("pointerup", () => { barDrag = false; showChrome(); });

$("#clockElapsed").onclick = () => { S.showRemaining = !S.showRemaining; renderClocks(); showChrome(); };

$("#drawer").addEventListener("click", (e) => e.stopPropagation());

document.querySelectorAll("[data-jump]").forEach((b) => b.onclick = () => {
  const j = b.dataset.jump;
  const ph = $("#phone");
  ph.style.width = "411px"; ph.style.height = "891px";
  if (j === "library") { backToLibrary(); }
  if (j === "player") { S.folder = "SKFixtures"; S.pos = 7; openPlayer("long_feature"); }
  if (j === "landscape") {
    ph.style.width = "731px"; ph.style.height = "411px";
    S.folder = "SKFixtures"; S.pos = 7; openPlayer("long_feature");
  }
  if (j === "drawer") { S.folder = "SKFixtures"; openPlayer("long_feature"); openDrawer(null); }
  if (j === "lock") { S.folder = "SKFixtures"; openPlayer("long_feature"); lockScreen(); }
  if (j === "reset") { S.drawerSection = null; S.folder = null; backToLibrary(); S.pos = 7; S.speed = 1; S.aspect = "Fit"; applyAspect(); }
  applyFrameWidth();
  fitToViewport();
});

/* playback tick */
setInterval(() => {
  if (S.screen === "player" && S.playing) {
    const rate = S.holdSpeed ? 2 : S.speed;
    S.pos = Math.min(S.dur, S.pos + 0.1 * rate);
    if (S.pos >= S.dur) S.playing = false;
    renderClocks();
  }
}, 100);

function applyFrameWidth() {
  const ph = $("#phone");
  const wide = (parseFloat(ph.style.width) || ph.getBoundingClientRect().width) >= 600;
  $("#landChips").style.display = wide ? "flex" : "none";
  $("#landAspect").textContent = S.aspect;
}
document.querySelectorAll("[data-land]").forEach((b) => b.onclick = () => {
  if (b.dataset.land === "aspect") openAspect();
  else toast("Orientation · Auto (sensor) — device only");
});
new ResizeObserver(applyFrameWidth).observe($("#phone"));

/* fit the phone into a narrow viewport (a real Android phone) without changing
   the measured CSS geometry: the frame keeps 411 x 891 dp, it is only scaled. */
function fitToViewport() {
  const ph = $("#phone"), wrap = $("#stageWrap");
  const availW = window.innerWidth - 16;
  const availH = window.innerHeight - 90;
  // only shrink on an actual phone-sized viewport; a desktop keeps 1:1 so the
  // measured geometry and the check harness see real CSS pixels
  const s = window.innerWidth <= 900
    ? Math.min(1, availW / ph.offsetWidth, availH / ph.offsetHeight)
    : 1;
  ph.style.transformOrigin = "top center";
  ph.style.transform = s < 1 ? `scale(${s})` : "";
  wrap.style.height = (ph.offsetHeight * s + 12) + "px";
  wrap.style.width = (ph.offsetWidth * s + 12) + "px";
}
window.addEventListener("resize", fitToViewport);
new ResizeObserver(fitToViewport).observe($("#phone"));

renderLibrary();
renderClocks();
applyFrameWidth();
fitToViewport();

/* SK Player 4.2 prototype — original interaction code.
 *
 * Constants marked [M] are measured on MX Player 3.7.1 and recorded in
 * research/4.2-evidence/MEASUREMENTS.md. Nothing in this file is copied from MX
 * Player; the reference supplied geometry and timing only.
 */
"use strict";

const $ = (s) => document.querySelector(s);

/* ---- measured reference values [M] ---- */
const AUTOHIDE_MS = 2000;      // 1.35-2.16 s over 5 runs; 2.0 s is the centre
const SEEK_WINDOW_S = 60;      // one full screen width == 60 s, duration independent
const DBL_MS = 280;
const SLOP = 8;
const HOLD_MS = 400;

const FOLDERS = [
  { name: "SKFixtures", count: 9 },
  { name: "Movies", count: 24 },
  { name: "Download", count: 3 },
  { name: "Camera", count: 12 },
];
const FILES = [
  { name: "sample", dur: "01:30", chips: ["SRT", "720p"], resume: 0, fresh: true, src: "media/sample.mp4" },
  { name: "long_feature", dur: "20:00", chips: ["SRT", "720p"], resume: 0.09 },
  { name: "feature_small", dur: "01:30", chips: ["SRT"], resume: 0 },
  { name: "Portrait", dur: "00:20", chips: ["1080p"], resume: 0 },
  { name: "clip_6", dur: "00:28", chips: ["360p"], resume: 0.4 },
  { name: "clip_5", dur: "00:25", chips: ["360p"], resume: 0 },
];

const S = {
  screen: "library",
  folder: null,
  playing: false,
  chrome: true,
  locked: false,
  brightness: 0.5,
  volume: 0.33,
  speed: 1,
  holding: false,
  showRemaining: false,
  aspect: "Fit",
  drawerSection: null,
  current: null,
};

let hideTimer = null, holdTimer = null, lastTap = null, drag = null, resumeAsked = false;
const video = $("#video");

/* ---------------- formatting ---------------- */
const fmt = (t) => {
  if (!isFinite(t) || t < 0) t = 0;
  const m = Math.floor(t / 60), s = Math.floor(t % 60);
  return m + ":" + String(s).padStart(2, "0");
};
const pct = (v) => Math.round(v * 100) + "%";
const duration = () => (isFinite(video.duration) && video.duration > 0 ? video.duration : 90);

/* ---------------- library ---------------- */
function renderLibrary() {
  const list = $("#libList");
  $("#libTitle").textContent = S.folder || "Library";
  $("#libBack").hidden = !S.folder;
  if (!S.folder) {
    list.innerHTML = FOLDERS.map((f) => `
      <div class="row folder-row" role="listitem" data-folder="${f.name}" tabindex="0">
        <span class="folder-ico"><svg viewBox="0 0 24 24" aria-hidden="true"><use href="#i-folder"/></svg>
          <span class="count-badge">${f.count}</span></span>
        <span class="folder-meta">
          <span class="folder-name">${f.name}</span>
          <span class="folder-count">${f.count} videos</span>
        </span>
      </div>`).join("");
  } else {
    list.innerHTML = FILES.map((f) => `
      <div class="row file-row" role="listitem" data-file="${f.name}" tabindex="0">
        <span class="thumb">
          ${f.fresh ? '<span class="badge new">NEW</span>' : ""}
          <span class="badge dur">${f.dur}</span>
        </span>
        <span class="file-meta">
          <span class="file-name">${f.name}</span>
          <span class="file-chips">${f.chips.map((c) => `<span class="chip">${c}</span>`).join("")}</span>
        </span>
        <button class="row-more" aria-label="More options for ${f.name}"><svg viewBox="0 0 24 24"><use href="#i-overflow"/></svg></button>
        ${f.resume ? `<span class="resume"><i style="width:${f.resume * 100}%"></i></span>` : ""}
      </div>`).join("");
  }
  list.querySelectorAll("[data-folder]").forEach((el) =>
    el.onclick = () => { S.folder = el.dataset.folder; renderLibrary(); });
  list.querySelectorAll("[data-file]").forEach((el) =>
    el.onclick = () => openPlayer(el.dataset.file));
}

/* ---------------- chrome ---------------- */
function showChrome(auto = true) {
  if (S.locked) return;
  S.chrome = true;
  $("#topBar").classList.remove("out");
  $("#bottomBar").classList.remove("out");
  clearTimeout(hideTimer);
  if (auto && S.playing) hideTimer = setTimeout(hideChrome, AUTOHIDE_MS);
}
function hideChrome() {
  // no locked-guard here: locking calls this to clear the chrome on purpose.
  // showChrome() is the guarded one.
  S.chrome = false;
  $("#topBar").classList.add("out");
  $("#bottomBar").classList.add("out");
  closeDrawer(); closeSheet();
}

/* ---------------- player ---------------- */
function openPlayer(name) {
  const f = FILES.find((x) => x.name === name) || FILES[0];
  S.current = f;
  S.screen = "player";
  S.locked = false;
  S.chrome = true;
  resumeAsked = false;
  $("#screenLib").hidden = true;
  $("#screenPlayer").hidden = false;
  $("#playerTitle").textContent = f.name;
  $("#duration").textContent = f.dur;
  if (f.src && video.readyState === 0) video.load();   // sources are in the markup
  if (f.src) video.currentTime = 0;
  showChrome(false);
  updateClock();
  if (f.resume > 0) {
    setTimeout(() => resumePrompt(f), 320);
  } else {
    play();
  }
}

function play() {
  const p = video.play();
  if (p && p.catch) p.catch(() => { /* autoplay blocked: user will tap */ });
}
function togglePlay() {
  if (video.paused) play(); else video.pause();
}

video.addEventListener("play", () => { S.playing = true; updateGlyph(); showChrome(); });
video.addEventListener("pause", () => { S.playing = false; updateGlyph(); showChrome(false); });
video.addEventListener("timeupdate", updateClock);
video.addEventListener("seeked", updateClock);
video.addEventListener("loadedmetadata", updateClock);
video.addEventListener("ended", () => {
  S.playing = false;
  updateGlyph();
  showChrome(false);
  toast("End of sample · tap play to replay");
  const next = FILES[(FILES.findIndex((f) => f === S.current) + 1) % FILES.length];
  setTimeout(() => toast("Up next: " + next.name), 1800);
});
video.addEventListener("error", () => {
  $("#screenPlayer").classList.add("no-video");
});

function updateGlyph() {
  $("#playGlyph").setAttribute("href", video.paused ? "#i-play" : "#i-pause");
  document.querySelector('[data-act="toggle"]').setAttribute("aria-label", video.paused ? "Play" : "Pause");
  const lockIcon = document.querySelector("#lockBtn use");
  lockIcon.setAttribute("href", S.locked ? "#i-unlock" : "#i-lock");
}

function updateClock() {
  const d = duration();
  const t = video.currentTime || 0;
  $("#clock").textContent = S.showRemaining ? "−" + fmt(d - t) : fmt(t);
  const f = d ? t / d : 0;
  $("#seekFill").style.width = (f * 100) + "%";
  $("#seekThumb").style.left = (f * 100) + "%";
  if (video.buffered.length) {
    $("#seekBuffer").style.width = ((video.buffered.end(0) / d) * 100) + "%";
  }
  $("#duration").textContent = fmt(d);
  // a real slider contract for TalkBack
  const seek = $("#seek");
  seek.setAttribute("aria-valuemax", String(Math.round(d)));
  seek.setAttribute("aria-valuenow", String(Math.round(t)));
  seek.setAttribute("aria-valuetext", fmt(t) + " of " + fmt(d));
}

/* ---------------- subtitles (rendered ourselves so the position is exact) ---------------- */
function wireSubtitles() {
  const track = $("#subTrack").track;
  if (!track) return;
  track.mode = "hidden";
  track.addEventListener("cuechange", () => {
    const cue = track.activeCues && track.activeCues[0];
    $("#subline").textContent = cue ? cue.text : "";
  });
}

/* ---------------- gestures ---------------- */
function inPlayer() { return S.screen === "player"; }

function beginGesture(e) {
  if (!inPlayer() || S.locked) return;
  if (e.target.closest(".chrome,.drawer,.sheet,.unlock-chip")) return;
  if (drag) { cancelGesture(); return; }          // second pointer = pinch intent
  const r = $("#screenPlayer").getBoundingClientRect();
  drag = { x0: e.clientX - r.left, y0: e.clientY - r.top, w: r.width, h: r.height,
           mode: null, baseT: video.currentTime || 0, baseB: S.brightness, baseV: video.volume,
           target: null };
  holdTimer = setTimeout(() => {
    if (drag && !drag.mode) {
      S.holding = true;
      video.playbackRate = 2;
      $("#speedChip").style.opacity = 1;
      drag.held = true;
    }
  }, HOLD_MS);
  try { e.target.setPointerCapture(e.pointerId); } catch (_) {}
}

function cancelGesture() {
  clearTimeout(holdTimer);
  if (S.holding) { S.holding = false; video.playbackRate = S.speed; $("#speedChip").style.opacity = 0; }
  drag = null;
  $("#hudVolume").classList.remove("show");
  $("#hudBrightness").classList.remove("show");
  $("#seekBubble").style.opacity = 0;
}

function moveGesture(e) {
  if (!drag) return;
  const r = $("#screenPlayer").getBoundingClientRect();
  const x = e.clientX - r.left, y = e.clientY - r.top;
  const dx = x - drag.x0, dy = y - drag.y0;
  if (!drag.mode) {
    if (Math.abs(dx) < SLOP && Math.abs(dy) < SLOP) return;
    clearTimeout(holdTimer);
    if (Math.abs(dx) > Math.abs(dy)) drag.mode = "seek";
    else if (drag.x0 < drag.w / 3) drag.mode = "bright";
    else if (drag.x0 > (drag.w * 2) / 3) drag.mode = "volume";
    else drag.mode = "inert";
    if (drag.mode === "seek") showChrome(false);
  }
  if (drag.mode === "seek") {
    const d = duration();
    const delta = (dx / drag.w) * SEEK_WINDOW_S;
    drag.target = Math.max(0, Math.min(d, drag.baseT + delta));
    const b = $("#seekBubble");
    b.textContent = fmt(drag.target) + "  (" + (delta >= 0 ? "+" : "−") + fmt(Math.abs(delta)) + ")";
    b.style.opacity = 1;
    const f = d ? drag.target / d : 0;
    $("#seekFill").style.width = (f * 100) + "%";
    $("#seekThumb").style.left = (f * 100) + "%";
    $("#clock").textContent = fmt(drag.target);
  } else if (drag.mode === "bright" || drag.mode === "volume") {
    const frac = -(dy / drag.h);
    if (drag.mode === "bright") {
      S.brightness = Math.max(0.01, Math.min(1, drag.baseB + frac));
      $("#hudBrightVal").textContent = pct(S.brightness);
      $("#hudBrightBar").style.height = (S.brightness * 100) + "%";
      $("#hudBrightness").classList.add("show");
      $("#video").style.setProperty("--v-bright", 0.35 + S.brightness * 0.9);
    } else {
      S.volume = Math.max(0, Math.min(1, drag.baseV + frac));
      video.volume = S.volume;
      $("#hudVolumeVal").textContent = pct(S.volume);
      $("#hudVolumeBar").style.height = (S.volume * 100) + "%";
      $("#hudVolume").classList.add("show");
    }
  }
}

function endGesture(e) {
  clearTimeout(holdTimer);
  if (!drag) return;
  const r = $("#screenPlayer").getBoundingClientRect();
  const x = e.clientX - r.left;
  const mode = drag.mode;
  const target = drag.target;
  const held = drag.held;
  const startX = drag.x0;
  const w = drag.w;
  cancelGesture();
  if (mode === "seek" && target != null) {
    video.currentTime = target;
    updateClock();
    showChrome();
    return;
  }
  if (mode === "bright" || mode === "volume") { showChrome(); return; }
  if (held) return;
  if (mode && mode !== "inert") { showChrome(); return; }

  /* a tap: single toggles chrome, double seeks ±10 s or toggles play */
  const zone = x < w / 3 ? "left" : x > (w * 2) / 3 ? "right" : "centre";
  const now = performance.now();
  if (lastTap && now - lastTap.t < DBL_MS && lastTap.zone === zone) {
    lastTap = null;
    if (zone === "centre") { togglePlay(); }
    else {
      const d = zone === "left" ? -10 : 10;
      video.currentTime = Math.max(0, Math.min(duration(), video.currentTime + d));
      updateClock();
      const b = $("#seekBubble");
      b.textContent = fmt(video.currentTime) + "  (" + (d > 0 ? "+" : "−") + "0:10)";
      b.style.opacity = 1;
      setTimeout(() => { b.style.opacity = 0; }, 700);
      showChrome();
    }
    return;
  }
  lastTap = { t: now, zone };
  if (S.chrome) hideChrome(); else showChrome();
}

/* ---------------- seek bar ---------------- */
let seeking = false;
function seekFromEvent(e) {
  const r = $("#seek").getBoundingClientRect();
  const f = Math.max(0, Math.min(1, (e.clientX - r.left) / r.width));
  video.currentTime = f * duration();
  updateClock();
}
$("#seek").addEventListener("pointerdown", (e) => { seeking = true; seekFromEvent(e); showChrome(false); });
window.addEventListener("pointermove", (e) => { if (seeking) seekFromEvent(e); });
window.addEventListener("pointerup", () => { if (seeking) { seeking = false; showChrome(); } });

/* ---------------- draw io: layers ---------------- */
function openDrawer(section = S.drawerSection) {
  const d = $("#drawer");
  if (section) {
    S.drawerSection = section;
    d.innerHTML = `<div class="dhead" data-back="1">‹ ${section}</div>` +
      DRAWER[section].map((r) => `<div class="drow" data-row="${r}"><span class="lbl">${r}</span><span class="chev">›</span></div>`).join("");
  } else {
    d.innerHTML = Object.keys(DRAWER).map((k) =>
      `<div class="drow" data-section="${k}"><span class="lbl">${k}</span><span class="chev">›</span></div>`).join("") +
      `<div class="dsep"></div>` +
      `<div class="drow" data-row="Playback settings"><span class="lbl">Playback settings</span><span class="chev">›</span></div>` +
      `<div class="drow" data-row="About"><span class="lbl">About</span><span class="chev">›</span></div>`;
  }
  d.hidden = false;
  requestAnimationFrame(() => d.classList.add("open"));
  d.querySelectorAll("[data-section]").forEach((el) => el.onclick = () => openDrawer(el.dataset.section));
  d.querySelectorAll("[data-back]").forEach((el) => el.onclick = () => { S.drawerSection = null; openDrawer(null); });
  d.querySelectorAll("[data-row]").forEach((el) => el.onclick = () => onRow(el.dataset.row));
}
function closeDrawer() {
  const d = $("#drawer");
  d.classList.remove("open");
  setTimeout(() => { if (!d.classList.contains("open")) d.hidden = true; }, 220);
}
function closeSheet() {
  const s = $("#sheet");
  s.classList.remove("open");
  setTimeout(() => { if (!s.classList.contains("open")) s.hidden = true; }, 240);
}
function sheet(html) {
  const s = $("#sheet");
  s.innerHTML = html;
  s.hidden = false;
  requestAnimationFrame(() => s.classList.add("open"));
  s.querySelectorAll("[data-close]").forEach((el) => el.onclick = closeSheet);
  return s;
}
function toast(msg) {
  const t = $("#toast");
  t.textContent = msg;
  t.hidden = false;
  clearTimeout(t._h);
  t._h = setTimeout(() => { t.hidden = true; }, 1800);
}

/* ---------------- drawer content (measured MX sections, SK rows) ---------------- */
const DRAWER = {
  Play: ["Speed", "Loop one", "Loop all", "Shuffle", "A-B repeat", "Sleep timer"],
  Display: ["Aspect ratio ▸", "Video zoom ▸", "Orientation ▸", "Decoder ▸", "Settings"],
  Audio: ["Audio track ▸", "Subtitle track ▸", "Equalizer", "Audio timing", "AV sync"],
  Subtitle: ["Subtitle off", "Load file…", "Subtitle style ▸", "Subtitle timing ▸"],
  Tools: ["Properties", "Share", "Rename", "Delete"],
};
const SPEC = {
  "Video zoom": ["Fit to screen", "Stretch", "Crop", "100 %", "Custom"],
  "Orientation": ["Auto (sensor)", "Landscape", "Portrait"],
  "Sleep timer": ["Off", "15 min", "30 min", "45 min", "60 min", "End of video"],
  "Equalizer": ["Off / On", "60 Hz … 14 kHz, ±12 dB", "Presets: Flat / Vocal / Bass"],
  "Audio timing": ["AV sync −2000 … +2000 ms"],
  "AV sync": ["Follow the container timestamps"],
  "Subtitle style": ["Text size", "Colour", "Background", "Edge", "Position"],
  "Subtitle timing": ["Delay −10000 … +10000 ms"],
  "Share": ["Android share sheet with the video URI"],
  "Rename": ["Inline name field, keeps the extension"],
  "Delete": ["Confirmation naming the file, then MediaStore delete"],
  "Loop one": ["Repeat the current item"],
  "Loop all": ["Repeat the queue"],
  "Shuffle": ["Random order for the queue"],
  "A-B repeat": ["Set A", "Set B", "Clear"],
  "Load file…": ["System document picker (SRT / ASS / VTT)"],
  "Subtitle off": ["Disable the current subtitle track"],
  "Orientation ▸": ["Auto (sensor)", "Landscape", "Portrait"],
};
const push = (list) => list.map((r) => `<div class="srow">${r}<span class="val">spec</span></div>`).join("");

function onRow(row) {
  const key = row.replace(" ▸", "");
  if (key === "Speed") return openSpeed();
  if (key === "Aspect ratio") return openAspect();
  if (key === "Decoder") return openDecoder();
  if (key === "Audio track") return openTracks("audio");
  if (key === "Subtitle track") return openTracks("subtitle");
  if (key === "Properties") return openProperties();
  if (key === "Settings" || key === "Playback settings") return openSettings();
  if (key === "About") { closeDrawer(); return toast("SK Player 4.2-dev · CC0 sample media"); }
  const spec = SPEC[key] || SPEC[row];
  closeDrawer();
  if (spec) return openStub(key, spec);
  toast(row);
}

function openStub(title, rows) {
  sheet(`<h3>${title}</h3>
    <p class="note">Specified content — the prototype shows the structure of this row, it is
    not an interactive control here.</p>${push(rows)}<div class="srow" data-close="1">Close</div>`);
}

function openSpeed() {
  const speeds = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2];
  const s = sheet(`<h3>Playback speed</h3>
    <div class="chips">${speeds.map((v) => `<button data-sp="${v}" class="${v === S.speed ? "on" : ""}">${v}×</button>`).join("")}</div>
    <div class="srow" data-close="1">Done<span class="val">${Math.round(S.speed * 100)} %</span></div>`);
  s.querySelectorAll("[data-sp]").forEach((b) => b.onclick = () => {
    S.speed = parseFloat(b.dataset.sp);
    video.playbackRate = S.speed;
    openSpeed();
  });
}

function openAspect() {
  const list = ["Fit", "Crop", "Fill", "Original", "1:1", "4:3", "16:9", "16:10",
                "21:9 (2.33:1)", "64:27 (2.37:1)", "2.21:1", "2.35:1", "2.39:1", "5:4"];
  const s = sheet(`<h3>Aspect ratio</h3>` + list.map((v) =>
    `<div class="srow" data-as="${v}">${v}${v === S.aspect ? '<span class="tick"><svg viewBox="0 0 24 24"><use href="#i-check"/></svg></span>' : ""}</div>`).join(""));
  s.querySelectorAll("[data-as]").forEach((el) => el.onclick = () => {
    S.aspect = el.dataset.as;
    const v = $("#video");
    v.style.objectFit = ["Crop", "Fill"].includes(S.aspect) ? "cover" : "contain";
    closeSheet(); showChrome();
  });
}

function openDecoder() {
  const rows = [["HW decoder", "Media3 hardware", true],
                ["HW+ decoder", "no async decoder on this device", false],
                ["SW decoder", "software fallback", true]];
  const s = sheet(`<h3>Decoder</h3>` + rows.map(([n, d, ok]) =>
    `<div class="srow" data-hw="${n}" ${ok ? "" : 'style="opacity:.45"'}>${n}<span class="val">${d}</span></div>`).join("") +
    `<div class="srow" data-close="1">Cancel</div>`);
  s.querySelectorAll("[data-hw]").forEach((el) => el.onclick = () => {
    if (el.dataset.hw.includes("HW+")) return;
    $("#decoderBadge").textContent = el.dataset.hw.startsWith("SW") ? "SW" : "HW";
    closeSheet(); showChrome();
    toast("Decoder switched — restarted at " + fmt(video.currentTime));
  });
}

function openTracks(kind) {
  const rows = kind === "audio"
    ? ["Audio track #1 - English", "Audio track #2 - Tamil", "Disable"]
    : ["Off", "Track #1 - English (SRT)", "Load file…"];
  const s = sheet(`<h3>${kind === "audio" ? "Audio track" : "Subtitle track"}</h3>` +
    rows.map((r, i) => `<div class="srow" data-t="${i}">${r}${(kind === "audio" ? i === 0 : i === 1) ? '<span class="tick"><svg viewBox="0 0 24 24"><use href="#i-check"/></svg></span>' : ""}</div>`).join("") +
    `<div class="srow" data-close="1">Cancel</div>`);
  s.querySelectorAll("[data-t]").forEach((el) => el.onclick = () => {
    const t = el.textContent;
    if (t.startsWith("Off")) $("#subline").style.display = "none";
    if (t.startsWith("Track #1")) $("#subline").style.display = "";
    closeSheet(); showChrome();
  });
}

function openProperties() {
  const rows = [["File", (S.current && S.current.name + ".mp4") || "sample.mp4"],
    ["Location", "/Movies/SKFixtures/"], ["Size", "2.5 MB (2,607,818 bytes)"],
    ["Duration", fmt(duration())], ["Resolution", "1280 × 720"],
    ["Codec", "H.264 / AAC"], ["Subtitles", "1 (WebVTT, CC0)"]];
  sheet(`<h3>Properties</h3>` + rows.map(([k, v]) =>
    `<div class="srow"><span style="color:var(--text-2)">${k}</span><span class="val">${v}</span></div>`).join("") +
    `<div class="srow" data-close="1">Close</div>`);
}

function openSettings() {
  sheet(`<h3>Playback settings</h3>` + ["Subtitle style", "Audio timing", "Subtitle timing",
    "Equalizer", "Background audio", "Picture-in-picture", "Fullscreen"]
    .map((r) => `<div class="srow" data-close="1">${r}<span class="val">spec</span></div>`).join("") +
    `<div class="srow" data-close="1">Done</div>`);
}

/* ---------------- resume (MX-familiar, spec D-05) ---------------- */
function resumePrompt(f) {
  const at = Math.round(f.resume * duration());
  const s = sheet(`<h3>Resume from ${fmt(at)}?</h3>
    <div class="srow" data-r="resume">Resume<span class="val">${fmt(at)}</span></div>
    <div class="srow" data-r="restart">Start over<span class="val">0:00</span></div>
    <div class="srow" data-r="never">Don't ask again<span class="val">setting</span></div>`);
  s.querySelectorAll("[data-r]").forEach((el) => el.onclick = () => {
    if (el.dataset.r === "restart") video.currentTime = 0;
    if (el.dataset.r === "resume") video.currentTime = at;
    if (el.dataset.r === "never") toast("resume_prompt = never");
    closeSheet(); play(); showChrome(); updateClock();
  });
}

/* ---------------- lock ---------------- */
function lockScreen() {
  if (S.locked) return;
  S.locked = true;
  hideChrome();
  $("#unlockChip").hidden = false;
  $("#unlockChip").style.opacity = 0;
  setTimeout(() => { if (S.locked) $("#unlockChip").style.opacity = 1; }, 600);
  updateGlyph();
}
function unlockScreen() {
  S.locked = false;
  $("#unlockChip").hidden = true;
  updateGlyph();
  showChrome();
}

/* ---------------- transport ---------------- */
function act(name) {
  switch (name) {
    case "toggle": togglePlay(); break;
    case "rew": video.currentTime = Math.max(0, video.currentTime - 10); updateClock(); break;
    case "fwd": video.currentTime = Math.min(duration(), video.currentTime + 10); updateClock(); break;
    case "prev": video.currentTime = 0; updateClock(); break;
    case "next": video.currentTime = duration(); updateClock(); break;
    case "lock": lockScreen(); break;
    case "drawer": openDrawer(null); break;
    case "decoder": openDecoder(); break;
    case "playlist":
      sheet(`<h3>Queue · ${FILES.length} items</h3>` + FILES.map((f, i) =>
        `<div class="srow">${f === S.current ? "▶ " : ""}${f.name}<span class="val">${f.dur}</span></div>`).join("") +
        `<div class="srow" data-close="1">Close</div>`);
      break;
    case "back":
      if (S.chrome) { video.pause(); $("#screenPlayer").hidden = true; $("#screenLib").hidden = false; S.screen = "library"; renderLibrary(); }
      else showChrome();
      break;
  }
  showChrome();
}

/* ---------------- wiring ---------------- */
const playerEl = $("#screenPlayer");
playerEl.addEventListener("pointerdown", beginGesture);
playerEl.addEventListener("pointermove", moveGesture);
playerEl.addEventListener("pointerup", endGesture);
playerEl.addEventListener("pointercancel", cancelGesture);

document.querySelectorAll("[data-act]").forEach((b) =>
  b.onclick = (e) => { e.stopPropagation(); act(b.dataset.act); });
$("#unlockChip").onclick = unlockScreen;
$("#clock").onclick = () => { S.showRemaining = !S.showRemaining; updateClock(); showChrome(); };
$("#libBack").onclick = () => { S.folder = null; renderLibrary(); };
$("#libSearch").onclick = () => toast("Search: not part of this round");
$("#libView").onclick = () => toast("View options: list / grid / sort");
$("#libMore").onclick = () => toast("Settings · hidden folders · refresh");
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape") { closeSheet(); closeDrawer(); }
  if (e.key === " " && inPlayer()) { e.preventDefault(); togglePlay(); }
});

/* the video element needs its text track wired once the source exists */
const iv = setInterval(() => { if (video.textTracks && video.textTracks.length) { wireSubtitles(); clearInterval(iv); } }, 300);

renderLibrary();
updateGlyph();
updateClock();

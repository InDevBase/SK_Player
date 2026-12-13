#!/usr/bin/env python3
"""Export the MX Player vs SK Player comparison as a single print-quality PDF.

Layout: A4 landscape, one page per state pair (13 pairs), then the remaining-difference
tables and the verification record. Screenshots are placed at their native pixel size
scaled only by the page geometry, so a portrait pair sits at ~257 dpi and a landscape
pair at the same resolution, which is far above print quality.

Rendered with headless Chromium (`--print-to-pdf`), so text stays vector and the images
are embedded as-is by the browser rather than re-encoded by a library.

    python3 prototype/4.2/make_pdf.py
"""
import base64
import pathlib
import subprocess

ROOT = pathlib.Path("/home/ubuntu/SK-4.2")
SERVE = ROOT / "prototype/4.2/serve"
OUT_PDF = SERVE / "pdf/mx-vs-sk-4.2.pdf"
HTML = ROOT / "prototype/4.2/compare-print.html"
CHROME = "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome"

PORTRAIT = [
    ("Portrait · chrome up, playing", "A01-portrait-chrome", "P01-chrome-playing",
     "Bands 56 / 50 / 46 dp. Play on the screen centre in both (MX 539.5 px, SK 540.5 px)."),
    ("Portrait · chrome hidden", "A02-portrait-hidden", "P02-chrome-hidden",
     "One tap removes every chrome layer in both; playback continues."),
    ("Portrait · paused", "A03-portrait-paused", "P03-paused",
     "The chrome never hides while paused (measured 5/5 runs on the reference)."),
    ("Overflow drawer", "A04-drawer-root", "P04-drawer-root",
     "196 dp panel, 48 dp rows, same order: Select subtitle · Play · Display · Audio · Subtitle · Tools · Help."),
    ("Aspect ratio dialog", "A08-aspect-menu", "P06-aspect-dialog",
     "Twelve ratios plus the footer checkbox, same order from Default to Custom."),
    ("Audio track list", "C05-audio-track", "P09-audio-track",
     "One row per real track with a check mark, plus Disable."),
    ("Locked", "C12-locked", "P15-locked",
     "MX draws the locked state on a canvas (no nodes); SK leaves a 48 dp unlock chip on the left."),
    ("Seek gesture feedback", "A20-seek-hud", "P17-seek-hud",
     "Seek is 60 s per screen width in both. MX's HUD is canvas-drawn; SK puts a preview card at the top centre."),
    ("Brightness gesture", "A21-brightness-hud", "P18-brightness-hud",
     "HUD on the RIGHT edge in both, driven by a drag in the left third."),
    ("Volume gesture", "A22-volume-hud", "P19-volume-hud",
     "HUD on the LEFT edge in both, driven by a drag in the right third."),
]

LANDSCAPE = [
    ("Fullscreen landscape · chrome up", "B01-landscape-chrome", "S01-landscape-chrome",
     "48 dp toolbar with five actions; prev/play/next widen to 102.5 dp; play still on the centre."),
    ("Fullscreen landscape · drawer", "B03-landscape-paused", "S03-landscape-drawer",
     "The drawer keeps 196 dp and 48 dp rows; the bands keep 50 + 46 dp."),
    ("Fullscreen landscape · aspect ratio", "B05-landscape-aspect", "S04-landscape-aspect",
     "Same twelve rows; SK uses a near-full-height dialog like the reference."),
]

LAYOUT_DIFF = [
    ("L-1", "Transport row", "lock 24–173 · prev 316–465 · play 465–614 · next 614–763 · seek− 758–907 · seek+ 907–1056",
     "lock 24–173 · prev 316–465 · play 465–614 · next 614–763 · seek− 763–912 · seek+ 912–1061",
     "seek pair +5 px (1.9 dp). MX's next/seek− overlap by 5 px; SK never overlaps"),
    ("L-2", "Overflow button", "40 × 48 dp icon column", "40 dp icon inside a 48 × 48 dp target",
     "touch box +8 dp (minimum target)"),
    ("L-3", "Decoder control", "48 dp icon button", "48 dp slot with an \"HW\" text badge", "visual only"),
    ("L-4", "Subtitle, chrome up", "box 0,1390–1080,1542 — bottom at the chrome top",
     "text ≈1616–1658", "≈110 px (42 dp) lower — the most visible delta"),
    ("L-6", "Locked state", "custom canvas, no view or a11y nodes", "48 dp chip at the left centre",
     "not comparable"),
    ("L-7", "Seek HUD", "canvas-drawn", "top-centre card with target, delta, progress line", "not comparable"),
    ("L-8", "Drawer anchor", "first row at y = 63 px (status inset)", "8 dp below the inset, 8 dp from the right", "+8 dp"),
    ("L-9", "Aspect dialog", "title + 12 rows + footer, ~1510 px tall", "92–98 % height, rows scroll, footer pinned", "same content"),
    ("L-10", "Landscape toolbar", "48 dp, five actions", "48 dp, same five", "none (verified in S01)"),
    ("L-11", "Landscape transport", "prev/play/next 102.5 dp, play centre 959.5", "same pitch, play centre 960", "≤ 0.5 px"),
]

GESTURES = [
    ("Tap on video", "toggles chrome", "toggles chrome", "match"),
    ("Double tap left / right", "−10 s / +10 s, side feedback", "same, with ±10 s · time label", "match"),
    ("Double tap centre", "not captured", "play / pause", "unverified parity"),
    ("Horizontal drag", "60 s per screen width", "identical constant", "match"),
    ("Vertical, left third", "brightness, HUD on the right edge", "identical", "match"),
    ("Vertical, right third", "volume, HUD on the left edge", "identical", "match"),
    ("Long press", "temporary 2× while held", "400 ms hold → 2×, restored on release", "match in behaviour"),
    ("Pinch", "not injectable in the container", "1×–4×, pan while zoomed, reset via Video zoom → Fit", "unverified parity"),
    ("Lock", "all touches swallowed", "identical (verified locked=true)", "match"),
    ("Auto-hide", "1.35–2.16 s, never while paused", "2.0 s (Settings 1.5/2/3 s), never while paused", "match"),
]

VERIFY = [
    ("Prototype build", "./gradlew :playerdemo:assembleDebug", "BUILD SUCCESSFUL · 35 tasks · APK 24,576,211 B"),
    ("APK hash", "sha256sum", "89db8cb48dc7ccc6d5b9a0aa8e0f821a19e83704c0d0a8c517edf8956de4807d"),
    ("Production regression", ":app:testDebugUnitTest --rerun-tasks", "25 suites · 335 tests · 0 failures · 0 errors · 0 skipped"),
    ("Production code diff", "git diff --name-only develop/4.1 -- app/", "0 files"),
    ("Geometry audit", "harness/apk_audit.py", "38 / 38 pass · P0 0 · P1 0 · P2 0 · P3 0"),
    ("Captures", "apk_capture.sh · session_arch*.sh", "37 SK states · 33 MX states · 16 MX dialogs"),
    ("Touch evidence", "logcat", "onTap 540,1734 → resolve play → togglePlay → playing=false"),
    ("Decode evidence", "logcat", "OMX.google.h264.decoder · readyState 4 · 1280×720 · 45 000 ms"),
]


def data_uri(rel):
    """Inline the screenshot so the PDF cannot lose it to a file:// load race."""
    raw = (SERVE / rel).read_bytes()
    return "data:image/png;base64," + base64.b64encode(raw).decode()


def pair_page(orientation, title, mx, sk, note, index, total):
    width_class = "pair-portrait" if orientation == "portrait" else "pair-landscape"
    return f"""
<section class="page {width_class}">
  <header><span class="kind">{orientation.upper()} &nbsp;·&nbsp; {index} / {total}</span>
    <h2>{title}</h2><p class="note">{note}</p></header>
  <div class="shots">
    <figure><img src="{data_uri(f'compare/mx-{mx}.png')}" alt="MX {title}"><figcaption>MX Player 3.7.1</figcaption></figure>
    <figure><img src="{data_uri(f'compare/sk-{sk}.png')}" alt="SK {title}"><figcaption>SK Player 4.2 prototype</figcaption></figure>
  </div>
</section>"""


body = []
n = 1
for title, mx, sk, note in PORTRAIT:
    body.append(pair_page("portrait", title, mx, sk, note, n, 13)); n += 1
for title, mx, sk, note in LANDSCAPE:
    body.append(pair_page("landscape", title, mx, sk, note, n, 13)); n += 1

layout_rows = "".join(
    f"<tr><td>{i}</td><td>{name}</td><td>{mx}</td><td>{sk}</td><td>{delta}</td></tr>"
    for i, name, mx, sk, delta in LAYOUT_DIFF)
gesture_rows = "".join(
    f"<tr><td>{g}</td><td>{mx}</td><td>{sk}</td><td class='{ 'ok' if st=='match' else 'warn' }'>{st}</td></tr>"
    for g, mx, sk, st in GESTURES)
verify_rows = "".join(f"<tr><td>{a}</td><td><code>{b}</code></td><td>{c}</td></tr>" for a, b, c in VERIFY)

html = f"""<!doctype html><html lang="en"><head><meta charset="utf-8">
<title>MX Player 3.7.1 vs SK Player 4.2 — playback comparison</title>
<style>
@page {{ size: A4 landscape; margin: 10mm 10mm 12mm 10mm; }}
* {{ box-sizing: border-box; }}
body {{ margin:0; font: 10pt/1.35 "Helvetica Neue", Arial, sans-serif; color:#101820; -webkit-print-color-adjust: exact; }}
section.page {{ page-break-after: always; break-after: page; break-inside: avoid; }}
section.page:last-child {{ page-break-after: auto; }}
header {{ border-bottom: 1.2pt solid #101820; padding-bottom: 2mm; margin-bottom: 3mm; }}
.kind {{ font-size: 7.5pt; letter-spacing: .12em; color:#5a6b7d; }}
h2 {{ font-size: 14pt; margin: 1mm 0 1mm; }}
.note {{ margin: 0; font-size: 8.5pt; color:#3d4c5c; }}
.shots {{ break-inside: avoid; display:flex; gap: 6mm; justify-content:center; align-items:flex-start; }}
figure {{ margin:0; text-align:center; }}
figcaption {{ font-size: 8pt; margin-top: 1.5mm; color:#33475b; }}
/* portrait: 1080x1920 sources -> 88 mm wide = 312 dpi */
.pair-portrait img {{ width: 88mm; height: 156.4mm; object-fit: contain; border:0.4pt solid #b9c4d0; }}
/* landscape: 1920x1080 sources -> 172 mm wide = 283 dpi */
.pair-landscape .shots {{ flex-direction: column; align-items:center; gap: 2mm; }}
.pair-landscape img {{ width: 128mm; height: 72mm; object-fit: contain; border:0.4pt solid #b9c4d0; }}
h1 {{ font-size: 22pt; margin: 0 0 2mm; }}
.meta {{ font-size: 9pt; color:#3d4c5c; }}
table {{ width:100%; border-collapse: collapse; font-size: 8pt; margin-top: 2mm; }}
th, td {{ border: 0.4pt solid #b9c4d0; padding: 1.4mm 2mm; vertical-align: top; text-align:left; }}
th {{ background:#eef3f8; font-size: 7.5pt; text-transform: uppercase; letter-spacing:.05em; }}
td.ok {{ color:#1b7f4b; font-weight:700; }} td.warn {{ color:#a4560c; font-weight:700; }}
code {{ font-family: "SF Mono", Menlo, monospace; font-size: 7.5pt; }}
.two {{ display:flex; gap:8mm; }}
.two > div {{ flex:1; }}
</style></head><body>

<section class="page">
  <h1>MX Player 3.7.1 vs SK Player 4.2</h1>
  <p class="meta">Playback UI comparison · 13 state pairs at identical device geometry ·
  branch <code>develop/4.2</code> · commit <code>e9ff073</code></p>
  <p class="meta">MX Player 3.7.1 (<code>com.mxtech.videoplayer.ad</code>, versionCode 2001003591) captured by
  runtime inspection on Android 11 arm64, 1080 × 1920 px at 420 dpi (411 × 731 dp) in portrait and
  1920 × 1080 in landscape. The SK images come from the prototype APK
  (<code>artifacts/4.2/sk-player-4.2-playback-demo-debug.apk</code>, SHA-256
  <code>89db8cb4…4807d</code>) running on the same container.</p>
  <p class="meta">No MX Player code, resource, font or asset was extracted or reused. Only the runtime view
  hierarchy and screenshots were inspected; SK's icons, palette and implementation are its own.</p>
  <div class="two">
    <div>
      <h2 style="font-size:11pt;margin-top:6mm">What this document contains</h2>
      <table>
        <tr><th>pages</th><th>content</th></tr>
        <tr><td>2–11</td><td>Portrait states: chrome, hidden chrome, paused, drawer, aspect, audio tracks, locked, seek / brightness / volume feedback</td></tr>
        <tr><td>12–14</td><td>Fullscreen landscape: chrome, drawer, aspect</td></tr>
        <tr><td>15</td><td>Remaining layout differences, measured</td></tr>
        <tr><td>16</td><td>Remaining gesture differences and verification record</td></tr>
      </table>
    </div>
    <div>
      <h2 style="font-size:11pt;margin-top:6mm">Reading the pairs</h2>
      <p class="meta">Left is always the reference, right is always the prototype. Both images are
      the full device frame at the same pixel size, so any positional difference is real and not a
      scaling artefact. Measurements quoted in the captions come from
      <code>research/4.2-evidence/apk/audit.json</code> (38 geometry checks against the MX dump) and
      <code>docs/4.2/REMAINING_DIFFERENCES.md</code>.</p>
    </div>
  </div>
</section>

{''.join(body)}

<section class="page">
  <header><span class="kind">DIFFERENCES &nbsp;·&nbsp; LAYOUT</span>
    <h2>Remaining layout differences, measured</h2>
    <p class="note">Left column: MX Player 3.7.1 (from the runtime hierarchy). Right column: SK 4.2. All values in px at 1080 wide unless stated.</p></header>
  <table>
    <tr><th>#</th><th>element</th><th>MX 3.7.1</th><th>SK 4.2</th><th>delta / note</th></tr>
    {layout_rows}
  </table>
  <p class="note" style="margin-top:4mm">Matching and audited: toolbar 56 dp at 63–210 px · seek row 50 dp at 1542–1673 ·
  transport 46 dp at 1673–1794 · play centre 540.5 vs 539.5 · lock 98.5 · prev/next pitch 149 ·
  drawer 196 dp with 48 dp rows and the identical section order · 12 aspect rows · landscape toolbar 48 dp
  with five actions · landscape trio 102.5 dp with play on the centre.</p>
</section>

<section class="page">
  <header><span class="kind">DIFFERENCES &nbsp;·&nbsp; GESTURES &nbsp;/&nbsp; VERIFICATION</span>
    <h2>Remaining gesture differences and the verification record</h2></header>
  <div class="two">
    <div>
      <table>
        <tr><th>gesture</th><th>MX 3.7.1</th><th>SK 4.2</th><th>status</th></tr>
        {gesture_rows}
      </table>
    </div>
    <div>
      <table>
        <tr><th>check</th><th>command</th><th>result</th></tr>
        {verify_rows}
      </table>
      <p class="note" style="margin-top:3mm"><strong>Open items.</strong> Re-entering the player from the in-app
      library loses touch until the app is relaunched (launch path icon → player is verified).
      No physical device: sensor rotation, TalkBack, PiP untested; landscape is a logical display.
      The committed <code>hit-tests.tsv</code> is an 8 × FAIL run that was traced to the harness
      (a locked player swallows taps by design; <code>input tap</code> is dropped after a uiautomator
      dump); the real touch proof is the logcat chain in the table.</p>
    </div>
  </div>
</section>

</body></html>"""

HTML.write_text(html)
OUT_PDF.parent.mkdir(parents=True, exist_ok=True)
subprocess.run([
    CHROME, "--headless=new", "--no-sandbox", "--disable-gpu", "--no-pdf-header-footer",
    "--virtual-time-budget=15000", "--run-all-compositor-stages-before-draw",
    f"--print-to-pdf={OUT_PDF}", f"file://{HTML}",
], check=True, capture_output=True)
print("wrote", OUT_PDF, OUT_PDF.stat().st_size, "bytes")

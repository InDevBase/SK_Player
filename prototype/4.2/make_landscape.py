#!/usr/bin/env python3
"""Landscape-only comparison report: MX Player 3.7.1 above, SK Player 4.2 below.

Builds the web page (prototype/4.2/serve/landscape.html) and a PDF where every state is
one page sized 1:1 with the captures (1920 x 2340 pt), MX on top, SK underneath, at native
pixel resolution — nothing is shrunk to fit side by side.

    python3 prototype/4.2/make_landscape.py
"""
import base64
import pathlib
import shutil
import subprocess

ROOT = pathlib.Path("/home/ubuntu/SK-4.2")
EV = ROOT / "research/4.2-evidence"
SERVE = ROOT / "prototype/4.2/serve"
MX = EV / "land/mx/screens"
SK = EV / "land/sk/screens"
ARCH = EV / "arch/screens"
PDF = SERVE / "pdf/mx-vs-sk-landscape-4.2.pdf"
HTML = ROOT / "prototype/4.2/landscape-print.html"
CHROME = "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome"

# (title, MX image, SK image, MX note, SK note, difference)
STATES = [
    ("1. Fullscreen playback, controls visible", str(MX / "L01-chrome.png"), str(SK / "L01-chrome.png"),
     "Toolbar 0,63–1920,189 · transport 833–954 · play centre 959.5",
     "Same toolbar band and the same play centre; right cluster differs (see 4)",
     "Toolbar height, action pitch (126 px) and play position match within 0.5 px. The seek row "
     "differs: MX puts the elapsed time at x 21 and gives the bar 141–1779; SK starts at x 0 with "
     "the bar 120–1800 (42 px wider) and its duration text at 1816."),
    ("2. Controls hidden", str(MX / "L02-hidden.png"), str(SK / "L02-hidden.png"),
     "Toolbar and controller GONE, video only",
     "Chrome alpha 0, video only",
     "Both show the untouched frame. MX removes the toolbar from the hierarchy entirely; SK animates "
     "alpha to 0 and keeps the nodes (they stay reachable for the a11y tree)."),
    ("3. Paused", str(MX / "L03-paused.png"), str(SK / "L03-paused.png"),
     "Pause glyph, chrome stays up",
     "Pause glyph, chrome stays up (never auto-hides)",
     "Same behaviour: the chrome does not hide while paused in either player."),
    ("4. Seekbar and transport controls", str(MX / "L04-seekbar-drag.png"), str(SK / "L04-transport.png"),
     "Bar 141–1779, thumb mid-drag; transport lock 24–173 · prev 556–825 · play 825–1094 · next 1094–1363",
     "Bar 120–1800; transport lock 24–173 · prev 556–825 · pause 825–1094 · next 1094–1363 · "
     "rewind 1597–1746 · forward 1746–1895",
     "The biggest landscape difference: MX's landscape row carries four slots (lock, prev, play, next) "
     "and no −10/+10 buttons, while SK keeps Rewind 10 s / Forward 10 s at the right end. Lock, prev, "
     "play and next land on identical coordinates."),
    ("5. Brightness gesture", str(MX / "L05-brightness.png"), str(SK / "L05-brightness.png"),
     "HUD slot measured at x 1747–1872, y 301–779 (right edge). The gesture itself did not fire in this "
     "container: system brightness stayed at 102 across a left-third vertical drag, and both HUD nodes "
     "stay INVISIBLE. Not observed.",
     "HUD card on the right edge with the level bar",
     "MX's brightness HUD geometry is known from the hierarchy (125 × 478 px at the right edge) but no "
     "capture with it visible could be produced here, so no visual comparison is claimed. SK draws its "
     "own HUD at the same edge."),
    ("6. Volume gesture", str(MX / "L06-volume.png"), str(SK / "L06-volume.png"),
     "HUD slot measured at x 48–173, y 301–779 (left edge). Gesture did not fire in this container; "
     "node INVISIBLE. Not observed.",
     "HUD card on the left edge with the level bar",
     "Same limitation as 5: the MX slot is measured, the visible state was not producible. SK keeps the "
     "volume HUD on the left edge, matching the MX slot side."),
    ("7. Horizontal seeking", str(ARCH / "B07-landscape-seek-hud.png"), str(SK / "L07-seek-preview.png"),
     "Mid-drag capture from the hierarchy session; seek step 60 s per screen width",
     "Seek preview card at the top centre: target time / duration / delta",
     "Both seek 60 s per full width. MX's HUD is canvas-drawn and leaves no nodes, so its box cannot be "
     "measured; SK places a text card at the top centre."),
    ("8. Screen lock", str(MX / "L08-locked.png"), str(SK / "L08-locked.png"),
     "Chrome hidden; lock slot 24,833–173,954; all touches swallowed",
     "Chrome hidden; unlock chip 63,477–189,603 (48 dp) at the left centre",
     "Both lock out every control and keep only one chip, but the chip sits in different places: MX "
     "keeps it in the transport slot at the bottom-left, SK centres it vertically on the left edge "
     "(a 356 px vertical difference)."),
    ("9. Subtitle positioning", str(MX / "L09-subtitle.png"), str(SK / "L09-subtitle.png"),
     "SubView 0,569–1920,723 with the chrome up; 0,926–1920,1080 with the chrome hidden",
     "Subtitle drawn above the chrome band; bottom edge derived from the chrome height",
     "MX anchors the subtitle exactly on top of the controller band (bottom = 723), and it drops to "
     "926–1080 when the chrome hides. SK's subtitle clears the band too but its exact box is not "
     "exposed by Media3's subtitle view, so a pixel-for-pixel match is not claimed."),
    ("10. Audio track selection", str(MX / "L10-audio-track.png"), str(SK / "L10-audio-track.png"),
     "Dialog lists both tracks of the same file plus Disable and the SW decoder row",
     "Dialog lists both tracks with a check mark plus Disable",
     "Same content and the same source file. MX adds a 'Use SW audio decoder' footer that SK does not "
     "offer in this prototype."),
    ("11. Aspect ratio selection", str(MX / "L11-aspect.png"), str(SK / "L11-aspect.png"),
     "Twelve ratios, Default → Custom, plus 'Apply to all videos'",
     "Twelve ratios, Default → Custom, footer checkbox",
     "Same twelve entries in the same order. MX renders the list full-height without scrolling; SK uses "
     "a near-full-height dialog whose rows scroll."),
    ("12. Overflow menu", str(MX / "L12-overflow.png"), str(SK / "L12-overflow.png"),
     "Panel 1395–1910 (196 dp), rows from y 63, 126 px (48 dp) pitch",
     "Panel 1384–1899 (196 dp), rows from y 21, 126 px (48 dp) pitch",
     "Same width and the same seven rows in the same order. SK's panel starts 42 px higher and ends "
     "84 px lower, because it is anchored to the display edge rather than to the status inset."),
    ("13. Zoom and pan", str(MX / "L13-zoom.png"), str(SK / "L13b-zoom-pan.png"),
     "Video zoom dialog (Fit / Stretch / Crop / 100 % / Custom). A pinch cannot be injected through adb, "
     "so the zoomed state itself is not observed.",
     "Zoomed 1.8x with pan active; pinch 1x–4x, reset via Video zoom → Fit",
     "MX's zoom surface is reachable only through the dialog here; SK's zoomed state is shown. Pinch "
     "behaviour on MX remains unverified."),
]


def uri(p):
    return "data:image/png;base64," + base64.b64encode(pathlib.Path(p).read_bytes()).decode()


LAND = SERVE / "land"
LAND.mkdir(parents=True, exist_ok=True)


def rel(p, tag):
    """Copy the capture next to the page and return the relative URL."""
    src = pathlib.Path(p)
    dst = LAND / f"{tag}-{src.name}"
    if not dst.exists():
        shutil.copy2(src, dst)
    return f"land/{dst.name}"


def section(i, title, mx, sk, mxn, skn, diff, inline=True):
    msrc = uri(mx) if inline else rel(mx, "mx")
    ssrc = uri(sk) if inline else rel(sk, "sk")
    return f"""
<section class="pair">
  <h2>{title}</h2>
  <figure class="mx"><img src="{msrc}" alt="MX {title}"><figcaption><b>MX Player 3.7.1</b> — {mxn}</figcaption></figure>
  <figure class="sk"><img src="{ssrc}" alt="SK {title}"><figcaption><b>SK Player 4.2</b> — {skn}</figcaption></figure>
  <p class="diff"><span class="badge">Difference</span> {diff}</p>
</section>"""


sections = "\n".join(section(i + 1, *s) for i, s in enumerate(STATES))
sections_web = "\n".join(section(i + 1, *s, inline=False) for i, s in enumerate(STATES))

CSS = """
:root{--bg:#050B14;--panel:#0D1A2B;--text:#F7FBFF;--text2:#9FB3C8;--accent:#43B5FF;--line:#22334a}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--text);font:15px/1.55 system-ui,-apple-system,Roboto,sans-serif}
.wrap{max-width:1240px;margin:0 auto;padding:20px 14px 70px}
h1{font-size:22px;margin:0 0 6px}
.sub{color:var(--text2);font-size:13px;margin:0 0 8px}
.links a{display:inline-block;background:var(--accent);color:#04121f;font-weight:700;text-decoration:none;
 padding:10px 14px;border-radius:10px;margin:10px 8px 0 0;font-size:14px}
.pair{background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:14px;margin:20px 0}
.pair h2{font-size:16px;margin:0 0 10px}
figure{margin:0 0 10px}
figure img{width:100%;display:block;border-radius:8px;background:#000;border:1px solid #1b2a3d}
figcaption{font-size:12px;color:var(--text2);margin-top:6px}
figcaption b{color:var(--text)}
.diff{font-size:13px;color:#cfe3f7;margin:6px 0 0;border-left:3px solid var(--accent);padding-left:10px}
.badge{background:var(--accent);color:#04121f;font-weight:700;font-size:10.5px;letter-spacing:.06em;
 text-transform:uppercase;border-radius:5px;padding:2px 6px;margin-right:6px}
table{width:100%;border-collapse:collapse;font-size:12.5px;margin-top:10px}
th,td{border-bottom:1px solid var(--line);padding:6px 8px;text-align:left;vertical-align:top}
th{color:var(--text2);font-size:11px;text-transform:uppercase;letter-spacing:.05em}
"""

PRINT_CSS = """
@page{size:1920pt 2340pt;margin:0}
body{background:#fff;color:#101820;font:16pt/1.4 Arial,Helvetica,sans-serif}
.wrap{max-width:none;padding:0}
.pair{page-break-after:always;break-after:page;background:#fff;border:0;border-radius:0;padding:24pt 24pt 0;margin:0}
.pair:last-child{page-break-after:auto}
.pair h2{font-size:26pt;margin:0 0 14pt}
figure{margin:0 0 14pt}
figure img{width:1872pt;height:1053pt;border:1pt solid #7d8d9e;border-radius:0}
figcaption{font-size:15pt;color:#26384a;margin-top:6pt}
figcaption b{color:#000}
.diff{font-size:15pt;color:#14212e;border-left:6pt solid #1379bb;padding-left:12pt;margin:0}
.badge{background:#1379bb;color:#fff;font-size:11pt;letter-spacing:.06em;padding:2pt 8pt;border-radius:4pt;margin-right:8pt}
.sub,.links,table{display:none}
h1{font-size:34pt;margin:0 0 10pt}
"""

# --- web page ---
web = f"""<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>SK Player 4.2 — landscape comparison with MX Player 3.7.1</title><style>{CSS}</style></head>
<body><div class="wrap">
<h1>Landscape playback: MX Player 3.7.1 vs SK Player 4.2</h1>
<p class="sub">Owner review list 1–13. Both players ran on the same Android 11 device at
1920 × 1080 (logical landscape, 420 dpi) and opened the same 30-second file
<code>demo_multitrack.mkv</code> (two audio tracks, embedded subtitles). MX Player is always the
top image, SK Player the bottom one, both at full width.</p>
<p class="links"><a href="pdf/mx-vs-sk-landscape-4.2.pdf">Download this report as a PDF</a>
<a href="compare-apk.html">Portrait + landscape comparison</a>
<a href="download.html">Install the APK</a></p>
{sections_web}
</div></body></html>"""
(SERVE / "landscape.html").write_text(web)

# --- print page ---
print_html = f"""<!doctype html><html lang="en"><head><meta charset="utf-8">
<title>SK Player 4.2 — landscape comparison (print)</title><style>{CSS}{PRINT_CSS}</style></head>
<body><div class="wrap">
<p class="sub" style="color:#33475b">MX Player 3.7.1 above, SK Player 4.2 below · 1920 × 1080 ·
same file demo_multitrack.mkv · commit under review e9ff073 · pages are 1:1 with the captures</p>
{sections}
</div></body></html>"""
HTML.write_text(print_html)

PDF.parent.mkdir(parents=True, exist_ok=True)
subprocess.run([CHROME, "--headless=new", "--no-sandbox", "--disable-gpu", "--no-pdf-header-footer",
                "--virtual-time-budget=20000", "--run-all-compositor-stages-before-draw",
                f"--print-to-pdf={PDF}", f"file://{HTML}"], check=True, capture_output=True)

d = PDF.read_bytes()
pages = d.count(b"/Type /Page") - d.count(b"/Type /Pages")
imgs = d.count(b"/Subtype /Image")
print(f"web  {SERVE/'landscape.html'} ({len(web)//1024} kB)")
print(f"pdf  {PDF} {len(d)/1e6:.2f} MB · pages {pages} · images {imgs}")

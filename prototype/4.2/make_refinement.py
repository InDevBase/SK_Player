#!/usr/bin/env python3
"""Landscape refinement report: MX reference / before (9d04d8a) / after (this build).

One section per state, three full-width 1920x1080 frames stacked vertically: MX Player on
top, the prototype from the previous round in the middle, the refined prototype at the
bottom. The PDF uses pages sized 1:1 with the captures, so nothing is downsampled.

    python3 prototype/4.2/make_refinement.py
"""
import base64
import pathlib
import shutil
import subprocess

ROOT = pathlib.Path("/home/ubuntu/SK-4.2")
EV = ROOT / "research/4.2-evidence"
SERVE = ROOT / "prototype/4.2/serve"
ARCH = EV / "arch/screens"
BEFORE = EV / "land/sk/screens"
AFTER = EV / "land/sk2/screens"
MX = EV / "land/mx/screens"
PDF = SERVE / "pdf/mx-vs-sk-landscape-refinement.pdf"
HTML = ROOT / "prototype/4.2/refinement-print.html"
CHROME = "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome"

# (title, MX, before, after, what changed)
STATES = [
    ("1. Controls visible", MX / "L01-chrome.png", BEFORE / "L01-chrome.png", AFTER / "L01-chrome.png",
     "Seek row insets: timestamps now start at 21 px and the bar runs 141–1779 (was 120–1800). "
     "Decoder is an icon in its 48 dp slot instead of an “HW” badge, so the four actions end at the "
     "measured boundary. Title is 16 sp semibold, timestamps use tabular figures."),
    ("2. Controls hidden", MX / "L02-hidden.png", BEFORE / "L02-hidden.png", AFTER / "L02-hidden.png",
     "No geometry change; the 220 ms fade is verified separately at 90 ms and 200 ms "
     "(L15/L16/L17 captures)."),
    ("3. Paused", MX / "L03-paused.png", BEFORE / "L03-paused.png", AFTER / "L03-paused.png",
     "Same behaviour, plus the position clock no longer freezes while paused: seek/pause keep the "
     "exposed time in sync with the player."),
    ("4. Seekbar and transport", MX / "L04-seekbar-drag.png", BEFORE / "L04-transport.png", AFTER / "L04-transport.png",
     "The -10/+10 pair is hidden in landscape by default, matching the reference's four-slot row; "
     "lock, prev, play and next stay on the same coordinates, play still on the screen centre."),
    ("5. Brightness gesture", MX / "L05-brightness.png", BEFORE / "L05-brightness.png", AFTER / "L05-brightness.png",
     "HUD kept at the measured slot (47.6 x 182 dp, right edge); verified by a band comparison of the "
     "capture with and without the HUD (delta 114.6 grey levels)."),
    ("6. Volume gesture", MX / "L06-volume.png", BEFORE / "L06-volume.png", AFTER / "L06-volume.png",
     "HUD on the left edge, same measured slot; band comparison delta 36.9 grey levels."),
    ("7. Horizontal seeking", ARCH / "B07-landscape-seek-hud.png", BEFORE / "L07-seek-preview.png", AFTER / "L07-seek-preview.png",
     "Seek preview unchanged in behaviour; the drag now resolves correctly after the chrome state "
     "changed, because the gesture layer reads the current chrome flag instead of the one captured "
     "at first composition."),
    ("8. Screen lock", MX / "L08-locked.png", BEFORE / "L08-locked.png", AFTER / "L08-locked.png",
     "The unlock chip moved from the left centre (63,477) into the transport slot the reference uses: "
     "24,833–173,954, centre 98 x 894."),
    ("9. Subtitle positioning", MX / "L09-subtitle.png", BEFORE / "L09-subtitle.png", AFTER / "L09-subtitle.png",
     "The subtitle now reserves exactly the band area measured at layout: padding fraction 0.35, "
     "bottom at 702 px — the chrome edge (the reference sits 21 px lower). Clip 1 also gained the "
     "sidecar SRT that makes the subtitle observable."),
    ("10. Audio track selection", MX / "L10-audio-track.png", BEFORE / "L10-audio-track.png", AFTER / "L10-audio-track.png",
     "Unchanged content; both tracks of the same file are listed with the selected one check-marked."),
    ("11. Aspect ratio selection", MX / "L11-aspect.png", BEFORE / "L11-aspect.png", AFTER / "L11-aspect.png",
     "Unchanged: twelve ratios in the reference order."),
    ("12. Overflow menu", MX / "L12-overflow.png", BEFORE / "L12-overflow.png", AFTER / "L12-overflow.png",
     "Panel width stays 196 dp; the toolbar's overflow button ends on the screen edge in both "
     "(105 px slot in the reference, 115 px here — a 3.8 dp residual, recorded)."),
    ("13. Zoom and pan", MX / "L13-zoom.png", BEFORE / "L13b-zoom-pan.png", AFTER / "L13b-zoom-pan.png",
     "Zoom 1.8x with a pan offset, reported by the debug state (scale=1.8 pan=120,-80); pinch handling "
     "now reads live state, so a zoomed surface keeps panning after the chrome toggles."),
]


def uri(p):
    return "data:image/png;base64," + base64.b64encode(pathlib.Path(p).read_bytes()).decode()


LAND = SERVE / "refine"
LAND.mkdir(parents=True, exist_ok=True)


def rel(p, tag):
    src = pathlib.Path(p)
    dst = LAND / f"{tag}-{src.name}"
    if not dst.exists():
        shutil.copy2(src, dst)
    return f"refine/{dst.name}"


def section(i, title, mx, before, after, note, inline):
    msrc = uri(mx) if inline else rel(mx, "mx")
    bsrc = uri(before) if inline else rel(before, "before")
    asrc = uri(after) if inline else rel(after, "after")
    return f"""
<section class="pair">
  <h2>{title}</h2>
  <figure><img src="{msrc}" alt="MX {title}"><figcaption><b>MX Player 3.7.1</b> — reference</figcaption></figure>
  <figure><img src="{bsrc}" alt="Before {title}"><figcaption><b>Before</b> — 9d04d8a</figcaption></figure>
  <figure><img src="{asrc}" alt="After {title}"><figcaption><b>After</b> — refined build</figcaption></figure>
  <p class="diff"><span class="badge">Refinement</span> {note}</p>
</section>"""


sections = "\n".join(section(i + 1, *s, inline=True) for i, s in enumerate(STATES))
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
@page{size:1920pt 3380pt;margin:0}
body{background:#fff;color:#101820;font:16pt/1.4 Arial,Helvetica,sans-serif}
.wrap{max-width:none;padding:0}
.pair{page-break-after:always;break-after:page;background:#fff;border:0;border-radius:0;padding:22pt 24pt 0;margin:0}
.pair:last-child{page-break-after:auto}
.pair h2{font-size:26pt;margin:0 0 12pt}
figure{margin:0 0 10pt}
figure img{width:1872pt;height:1053pt;border:1pt solid #7d8d9e;border-radius:0}
figcaption{font-size:14pt;color:#26384a;margin-top:4pt}
figcaption b{color:#000}
.diff{font-size:14pt;color:#14212e;border-left:6pt solid #1379bb;padding-left:12pt;margin:0}
.badge{background:#1379bb;color:#fff;font-size:10pt;letter-spacing:.06em;padding:2pt 8pt;border-radius:4pt;margin-right:8pt}
.sub,.links,table{display:none}
h1{font-size:34pt;margin:0 0 10pt}
"""

web = f"""<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>SK Player 4.2 — landscape refinement, MX / before / after</title><style>{CSS}</style></head>
<body><div class="wrap">
<h1>Landscape refinement: MX Player, before, after</h1>
<p class="sub">13 states, 1920 × 1080, same device and the same 30-second file
(<code>demo_multitrack.mkv</code>). <b>MX Player 3.7.1</b> on top, the prototype at
<b>9d04d8a</b> in the middle, the refined build at the bottom.</p>
<p class="links"><a href="pdf/mx-vs-sk-landscape-refinement.pdf">Download this report as a PDF</a>
<a href="landscape.html">Landscape comparison (MX vs SK)</a>
<a href="download.html">Install the APK</a></p>
{sections_web}
</div></body></html>"""
(SERVE / "refinement.html").write_text(web)

print_html = f"""<!doctype html><html lang="en"><head><meta charset="utf-8">
<title>SK Player 4.2 — landscape refinement (print)</title><style>{CSS}{PRINT_CSS}</style></head>
<body><div class="wrap">
<p class="sub">MX reference / before 9d04d8a / after · 1920 × 1080 · pages 1:1 with the captures</p>
{sections}
</div></body></html>"""
HTML.write_text(print_html)

PDF.parent.mkdir(parents=True, exist_ok=True)
subprocess.run([CHROME, "--headless=new", "--no-sandbox", "--disable-gpu", "--no-pdf-header-footer",
                "--virtual-time-budget=30000", "--run-all-compositor-stages-before-draw",
                f"--print-to-pdf={PDF}", f"file://{HTML}"], check=True, capture_output=True)
d = PDF.read_bytes()
print(f"web {SERVE/'refinement.html'} ({len(web)//1024} kB)")
print(f"pdf {PDF} {len(d)/1e6:.2f} MB pages {d.count(b'/Type /Page') - d.count(b'/Type /Pages')} images {d.count(b'/Subtype /Image')}")

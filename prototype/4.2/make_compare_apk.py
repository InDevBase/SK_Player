#!/usr/bin/env python3
"""Build the MX Player 3.7.1 vs SK Player 4.2 screenshot comparison page.

Both sets were captured on the same device geometry: 1080x1920 px at 420 dpi in portrait
(411 x 731 dp) and 1920x1080 in landscape. The MX images come from the runtime hierarchy
session (research/4.2-evidence/arch), the SK images from the prototype APK running on the
same container (research/4.2-evidence/apk).

Images are copied into prototype/4.2/serve/compare so the tunnel can serve them; the page
itself is written to the project's prototype folder and mirrored into docs/.
"""
import json
import pathlib
import shutil

ROOT = pathlib.Path("/home/ubuntu/SK-4.2")
MX = ROOT / "research/4.2-evidence/arch/screens"
SK = ROOT / "research/4.2-evidence/apk/screens"
SERVED = ROOT / "prototype/4.2/serve/compare"
SERVED.mkdir(parents=True, exist_ok=True)

PAIRS = [
    ("portrait", "Portrait · chrome up, playing",
     "A01-portrait-chrome", "P01-chrome-playing",
     "Toolbar 56 dp, seek row 50 dp, transport 46 dp. Play sits on the screen centre in both."),
    ("portrait", "Portrait · chrome hidden",
     "A02-portrait-hidden", "P02-chrome-hidden",
     "One tap removes every chrome layer; the video keeps playing in both."),
    ("portrait", "Portrait · paused",
     "A03-portrait-paused", "P03-paused",
     "The chrome never hides while paused (measured 5/5 runs on the reference)."),
    ("portrait", "Overflow drawer",
     "A04-drawer-root", "P04-drawer-root",
     "196 dp right-anchored panel, 48 dp rows, same section order: Select subtitle · Play · Display · Audio · Subtitle · Tools · Help."),
    ("portrait", "Aspect ratio dialog",
     "A08-aspect-menu", "P06-aspect-dialog",
     "Twelve ratios plus the footer checkbox, in the same order, from Default to Custom."),
    ("portrait", "Audio track list",
     "C05-audio-track", "P09-audio-track",
     "One row per real track with a check mark, plus Disable."),
    ("portrait", "Locked",
     "C12-locked", "P15-locked",
     "Reference draws the locked state on a custom canvas, so its hierarchy is empty; SK leaves only a 48 dp unlock chip on the left."),
    ("portrait", "Seek gesture feedback",
     "A20-seek-hud", "P17-seek-hud",
     "Seek is 60 s per screen width in both. The reference HUD is canvas-drawn (not measurable); SK places a preview card at the top centre."),
    ("portrait", "Brightness gesture",
     "A21-brightness-hud", "P18-brightness-hud",
     "The HUD is drawn on the RIGHT edge in both, driven by a drag in the left third."),
    ("portrait", "Volume gesture",
     "A22-volume-hud", "P19-volume-hud",
     "The HUD is drawn on the LEFT edge in both, driven by a drag in the right third."),
    ("landscape", "Landscape · chrome up (fullscreen)",
     "B01-landscape-chrome", "S01-landscape-chrome",
     "Toolbar 48 dp with five actions (playlist, decoder, subtitle, audio, overflow); prev/play/next widen to 102.5 dp; play still on the centre."),
    ("landscape", "Landscape · drawer",
     "B03-landscape-paused", "S03-landscape-drawer",
     "The drawer keeps its 196 dp width and 48 dp rows in landscape; the bands keep 50 + 46 dp."),
    ("landscape", "Landscape · aspect ratio",
     "B05-landscape-aspect", "S04-landscape-aspect",
     "Same twelve rows; SK uses a near-full-height dialog like the reference."),
]

for _, _, mx, sk, _ in PAIRS:
    for src, dst in ((MX / f"{mx}.png", SERVED / f"mx-{mx}.png"), (SK / f"{sk}.png", SERVED / f"sk-{sk}.png")):
        if not dst.exists():
            shutil.copy2(src, dst)

audit = json.loads((ROOT / "research/4.2-evidence/apk/audit.json").read_text())
rows = [f for f in audit["findings"]]

cards = "\n".join(
    f"""<section class="pair" id="{mx}">
  <h2>{title}</h2>
  <p class="why">{why}</p>
  <div class="shots">
    <figure><img src="compare/mx-{mx}.png" alt="MX {title}" loading="lazy"><figcaption><span class="tag mx">MX Player 3.7.1</span></figcaption></figure>
    <figure><img src="compare/sk-{sk}.png" alt="SK {title}" loading="lazy"><figcaption><span class="tag sk">SK Player 4.2 (APK)</span></figcaption></figure>
  </div>
</section>"""
    for _, title, mx, sk, why in PAIRS
)

audit_rows = "\n".join(
    f'<tr><td>{f["area"]}</td><td>{f["msg"]}</td><td class="{"ok" if f["ok"] else "bad"}">'
    f'{"pass" if f["ok"] else "FAIL"}</td></tr>'
    for f in rows[:14]
)

html = f"""<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>MX Player 3.7.1 vs SK Player 4.2 — playback comparison</title>
<style>
:root{{--bg:#060D18;--panel:#0D1A2B;--text:#F7FBFF;--text2:#9FB3C8;--accent:#43B5FF;--ok:#3ED598;--bad:#FF6B6B}}
*{{box-sizing:border-box}}
body{{margin:0;background:var(--bg);color:var(--text);font:15px/1.5 system-ui,-apple-system,Roboto,sans-serif;padding:18px 12px 60px;max-width:1180px;margin-inline:auto}}
h1{{font-size:20px;margin:0 0 4px}}
.sub{{color:var(--text2);font-size:13px;margin:0 0 14px}}
.links a{{display:inline-block;background:var(--accent);color:var(--bg);font-weight:700;text-decoration:none;padding:10px 14px;border-radius:10px;margin:0 8px 8px 0;font-size:14px}}
.pair{{background:var(--panel);border:1px solid rgba(255,255,255,.08);border-radius:14px;padding:12px;margin:14px 0}}
.pair h2{{font-size:15px;margin:0 0 2px}}
.why{{color:var(--text2);font-size:12.5px;margin:0 0 10px}}
.shots{{display:grid;grid-template-columns:1fr 1fr;gap:10px}}
figure{{margin:0}}
img{{width:100%;display:block;border-radius:8px;background:#000}}
figcaption{{text-align:center;margin-top:6px;font-size:11px}}
.tag{{padding:2px 8px;border-radius:999px}}
.tag.mx{{background:#22303f;color:#cfe1f5}}
.tag.sk{{background:#12324c;color:#9fdcff}}
table{{width:100%;border-collapse:collapse;font-size:12.5px;margin-top:8px}}
th,td{{text-align:left;padding:6px 8px;border-bottom:1px solid rgba(255,255,255,.07)}}
th{{color:var(--text2);font-size:11px;text-transform:uppercase;letter-spacing:.05em}}
td.ok{{color:var(--ok)}}td.bad{{color:var(--bad)}}
@media (max-width:560px){{.shots{{grid-template-columns:1fr}}}}
</style></head><body>
<h1>MX Player 3.7.1 vs SK Player 4.2</h1>
<p class="sub">Same device geometry for both: 1080 x 1920 px at 420 dpi (411 x 731 dp) in
portrait, 1920 x 1080 in landscape. MX images come from the runtime hierarchy session,
SK images from the prototype APK running on the same Android 11 container.</p>
<p class="links">
  <a href="download.html">Install the APK</a>
  <a href="pdf/mx-vs-sk-4.2.pdf">Download this comparison as a PDF</a>
  <a href="index.html">Earlier web prototype</a>
</p>

{cards}

<h2 style="font-size:15px;margin:24px 0 4px">Geometry audit (prototype vs the MX dump)</h2>
<table><tr><th>area</th><th>check</th><th>result</th></tr>{audit_rows}</table>
<p class="sub">Full table: <code>research/4.2-evidence/apk/audit.json</code> ·
report: <code>docs/4.2/PLAYBACK_AUDIT_APK.md</code></p>
</body></html>"""

for target in (ROOT / "prototype/4.2/compare-apk.html", ROOT / "prototype/4.2/serve/compare-apk.html"):
    target.write_text(html)
    print("wrote", target, len(html) // 1024, "kB")

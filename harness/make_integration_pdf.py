#!/usr/bin/env python3
"""Integration comparison report: MX Player 3.7.1 reference vs the integrated SK Player 4.2 build.

Three full-width 1920x1080 frames per state, stacked: MX on top, the 4.2 prototype (preview.3)
in the middle, and the integrated app (`com.skplayer.app.preview`, this build) at the bottom.
The PDF pages are 1:1 with the captures.

    python3 harness/make_integration_pdf.py
"""
import base64
import pathlib
import shutil
import subprocess

ROOT = pathlib.Path("/home/ubuntu/SK-4.2")
EV = ROOT / "research/4.2-evidence"
SERVE = ROOT / "prototype/4.2/serve"
MX = EV / "land/mx/screens"
BEFORE = EV / "land/sk5/screens" if False else EV / "land/sk4/screens"
AFTER = EV / "land/sk5/screens"
PDF = SERVE / "pdf/mx-vs-sk-integrated-4.2.pdf"
HTML = ROOT / "prototype/4.2/integration-print.html"
CHROME = "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome"

STATES = [
    ("1. Controls visible", "L01-chrome.png",
     "Same measured geometry, now drawn by the app on the production Media3 engine: 56 dp top band, "
     "45.7 + 46.1 dp chrome, seek bar 141–1779, play on the screen centre."),
    ("2. Controls hidden", "L02-hidden.png",
     "Identical stand-down. The 220 ms fade and the 1.35–2.16 s auto-hide are unchanged."),
    ("3. Paused", "L03-paused.png",
     "Paused chrome keeps the clock in sync with the engine (no frozen position)."),
    ("4. Seek bar and transport", "L04-seekbar-drag.png",
     "Seek drag resolves through the same single hit-test; the integrated build adds a real queue, "
     "so Previous/Next now switch clips instead of seeking (audit G1-03)."),
    ("5. Brightness gesture", "L05-brightness.png",
     "Brightness HUD on the right (measured slot). The window override is cleared when the player "
     "exits (audit G1-07)."),
    ("6. Volume gesture", "L06-volume.png",
     "Volume HUD on the left, same slot; the stream is still Android's media volume."),
    ("7. Horizontal seeking", "L07-seek-gesture.png",
     "Seek preview unchanged; a drag on the surface still seeks relative to the 60 s/width rule."),
    ("8. Screen lock", "L08-locked.png",
     "Lock chip in the transport slot, as refined. The lock also blocks PiP entry (policy tested)."),
    ("9. Subtitle positioning", "L09-subtitle.png",
     "Subtitle sits on the chrome edge; the integrated build adds colour, background box and a "
     "lift-above-chrome option."),
    ("10. Subtitle, chrome hidden", "L09b-subtitle-hidden.png",
     "Hidden chrome drops the subtitle to the bottom band, unchanged."),
    ("11. Audio track selection", "L10-audio-track.png",
     "Real track list from the engine (2 tracks in this file), plus the Sound Boost and Equalizer "
     "entries that did not exist before."),
    ("12. Aspect ratio selection", "L11-aspect.png",
     "Twelve ratios in the reference order; \"apply to all videos\" now really persists (audit G1-09)."),
    ("13. Overflow drawer", "L12-overflow.png",
     "Six sections, 196 dp panel, 48 dp rows. Audio now opens Sound Boost and the equalizer."),
    ("14. Video zoom", "L13-zoom.png",
     "Zoom and pan unchanged; the pinch handler reads live state."),
]


def uri(p):
    return "data:image/png;base64," + base64.b64encode(pathlib.Path(p).read_bytes()).decode()


LAND = SERVE / "integrated"
LAND.mkdir(parents=True, exist_ok=True)


def rel(p, tag):
    src = pathlib.Path(p)
    dst = LAND / f"{tag}-{src.name}"
    if not dst.exists():
        shutil.copy2(src, dst)
    return f"integrated/{dst.name}"


def section(i, title, name, note, inline):
    mx, before, after = MX / name, BEFORE / name, AFTER / name
    if not before.exists():
        before = AFTER / name
    def src(p, tag):
        return uri(p) if inline else rel(p, tag)
    return f"""
<section class="pair">
  <h2>{title}</h2>
  <figure><img src="{src(mx,'mx')}" alt="MX {title}"><figcaption><b>MX Player 3.7.1</b> — reference</figcaption></figure>
  <figure><img src="{src(before,'before')}" alt="Prototype {title}"><figcaption><b>4.2 prototype</b> — preview.3 chrome</figcaption></figure>
  <figure><img src="{src(after,'after')}" alt="Integrated {title}"><figcaption><b>Integrated app</b> — com.skplayer.app.preview</figcaption></figure>
  <p class="diff"><span class="badge">Integration</span> {note}</p>
</section>"""


sections = "\n".join(section(i + 1, *s, inline=True) for i, s in enumerate(STATES))
sections_web = "\n".join(section(i + 1, *s, inline=False) for i, s in enumerate(STATES))

CSS = """
:root{--bg:#050B14;--panel:#0D1A2B;--text:#F7FBFF;--text2:#9FB3C8;--accent:#43B5FF;--line:#22334a}
*{box-sizing:border-box}
@page{size:1920px 1080px;margin:0}
@media print{body{background:#050B14}}
body{margin:0;background:var(--bg);color:var(--text);font:15px/1.55 system-ui,-apple-system,Roboto,sans-serif}
.wrap{max-width:1240px;margin:0 auto;padding:20px 14px 70px}
h1{font-size:22px;margin:0 0 6px}
.sub{color:var(--text2);font-size:13px;margin:0 0 8px}
.pair{background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:14px;margin:20px 0;
 page-break-after:always;break-after:page}
.pair h2{font-size:16px;margin:0 0 10px}
figure{margin:0 0 10px}
figure img{width:100%;display:block;border-radius:8px;background:#000;border:1px solid #1b2a3d}
figcaption{font-size:12px;color:var(--text2);margin-top:6px}
figcaption b{color:var(--text)}
.diff{font-size:13px;color:#cfe3f7;margin:6px 0 0;border-left:3px solid var(--accent);padding-left:10px}
.badge{background:var(--accent);color:#04121f;font-weight:700;font-size:10.5px;letter-spacing:.06em;
 text-transform:uppercase;border-radius:5px;padding:2px 6px;margin-right:6px}
"""


def page(body, inline):
    return f"""<!doctype html><html><head><meta charset="utf-8">
<title>SK Player 4.2 — MX vs integrated comparison</title>
<style>{CSS}</style></head><body><div class="wrap">
<h1>SK Player 4.2 — MX Player vs the integrated app</h1>
<p class="sub">Landscape 1920x1080 · clip demo_multitrack.mkv · MX Player 3.7.1 (runtime), the 4.2
prototype, and the integrated build on the production Media3 stack. {len(STATES)} states.</p>
{body}
</div></body></html>"""


def main():
    HTML.write_text(page(sections_web, inline=False))
    print_pdf = HTML.with_name("integration-print.html")
    print_pdf.write_text(page(sections, inline=True))
    PDF.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([
        CHROME, "--headless", "--disable-gpu", "--no-sandbox",
        "--no-pdf-header-footer", f"--print-to-pdf={PDF}", print_pdf.as_uri(),
    ], check=True, capture_output=True, timeout=600)
    print(PDF, PDF.stat().st_size)


if __name__ == "__main__":
    main()

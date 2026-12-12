#!/usr/bin/env python3
"""Turn the captured view hierarchies into a measurement table.

Reads `<name>.view.txt` (absolute bounds, produced by viewparse.py) and emits
px + dp for the nodes a spec needs. Density is read from the device (420 dpi ->
2.625 px/dp); sizes are rounded to one decimal, never invented.

Usage: measure.py            # writes MEASUREMENTS.md next to the evidence
"""
import glob
import os
import re

EV = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DENSITY = 2.625  # 420 dpi / 160

# (capture, node id, what it is)
WANTED = [
    ("43-portrait-chrome", "toolbar", "top toolbar band"),
    ("43-portrait-chrome", "playlist", "toolbar: playlist button"),
    ("43-portrait-chrome", "decoder", "toolbar: decoder button"),
    ("43-portrait-chrome", "controller", "bottom controller band"),
    ("43-portrait-chrome", "progressPanel", "progress row"),
    ("43-portrait-chrome", "posText", "elapsed time label"),
    ("43-portrait-chrome", "progressBar", "seek bar"),
    ("43-portrait-chrome", "durationText", "duration label"),
    ("43-portrait-chrome", "subNaviBar", "transport row"),
    ("43-portrait-chrome", "lock", "screen lock button"),
    ("43-portrait-chrome", "prev", "previous button"),
    ("43-portrait-chrome", "playpause", "play/pause button"),
    ("43-portrait-chrome", "next", "next button"),
    ("43-portrait-chrome", "zb_left", "seek button 1 (zb_left)"),
    ("43-portrait-chrome", "zb_right", "seek button 2 (zb_right)"),
    ("43-portrait-chrome", "surfaceView", "video surface, portrait"),
    ("43-portrait-chrome", "soundBar", "volume HUD slot (invisible)"),
    ("43-portrait-chrome", "brightnessBar", "brightness HUD slot (invisible)"),
    ("L02-landscape-chrome", "toolbar", "top toolbar band"),
    ("L06-landscape-paused-chrome", "toolbar", "top toolbar band (mid-animation sample)"),
    ("L06-landscape-paused-chrome", "playpause", "play/pause button"),
    ("L06-landscape-paused-chrome", "prev", "previous button"),
    ("L06-landscape-paused-chrome", "progressBar", "seek bar"),
    ("L06-landscape-paused-chrome", "lock", "screen lock button"),
]

LINE = re.compile(r"^\s*\d+ \| (?P<cls>[^|]+)\| (?P<id>[^|]+)\| (?P<bounds>[^|]+)\| (?P<vis>[^|]+)\|")


def load(name):
    path = os.path.join(EV, "trees", "%s.view.txt" % name)
    if not name or not os.path.exists(path):
        return {}
    out = {}
    for ln in open(path, encoding="utf-8", errors="replace"):
        m = LINE.match(ln)
        if not m:
            continue
        rid = m.group("id").strip()
        b = m.group("bounds").strip()
        if rid and b != "-" and rid not in out:
            try:
                x1, y1, x2, y2 = [int(v) for v in re.split(r"[,:-]", b)]
            except ValueError:
                continue
            out[rid] = (x1, y1, x2, y2)
    return out


def dp(px):
    return round(px / DENSITY, 1)


def main():
    cache = {}
    rows = []
    for cap, rid, label in WANTED:
        if cap not in cache:
            cache[cap] = load(cap)
        b = cache[cap].get(rid)
        if not b:
            rows.append((cap, label, "-", "-", "-", "not in this capture"))
            continue
        w, h = b[2] - b[0], b[3] - b[1]
        rows.append((cap, label, "%d,%d-%d,%d" % b, "%dx%d" % (w, h), "%.1fx%.1f dp" % (dp(w), dp(h)), "visible"))
    out = ["# Measurements extracted from the captured hierarchies", "",
           "Device: 1080x1920 px, 420 dpi, density %.3f px/dp, 411 dp wide (portrait)." % DENSITY,
           "Landscape captures use a 1920x1080 logical display (wm size 1920x1080), i.e. 731x411 dp.",
           "", "| capture | element | bounds (px) | size (px) | size (dp) | note |",
           "|---|---|---|---|---|---|"]
    for r in rows:
        out.append("| %s | %s | %s | %s | %s | %s |" % r)
    open(os.path.join(EV, "MEASUREMENTS.md"), "w").write("\n".join(out) + "\n")
    print("\n".join(out))


if __name__ == "__main__":
    main()

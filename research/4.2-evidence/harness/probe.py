#!/usr/bin/env python3
"""Pixel probes for the MX Player screenshots.

Measures only what is in the pixels: dominant colours, the seek-bar fill,
a horizontal/vertical colour profile, and the bounding box of "content that is
not the video" inside a region. No layout is ever assumed - callers pass the
exact rectangle they saw in the view hierarchy.

  probe.py seek   <png> x1 y1 x2 y2          -> fill fraction + colours
  probe.py colors <png> x1 y1 x2 y2 [n]      -> n dominant colours with share
  probe.py bbox   <png> x1 y1 x2 y2 --bg RRGGBB  -> tight box of non-bg pixels
  probe.py col    <png> x1 y1 x2 y2          -> per-column mean luminance profile
"""
import sys

import numpy as np
from PIL import Image


def load(path):
    im = Image.open(path).convert("RGB")
    return np.asarray(im, dtype=np.int16)


def region(a, x1, y1, x2, y2):
    return a[y1:y2, x1:x2]


def dominant(arr, n=6):
    flat = arr.reshape(-1, 3)
    q = (flat // 8 * 8)
    uniq, counts = np.unique(q, axis=0, return_counts=True)
    order = np.argsort(-counts)[:n]
    total = len(flat)
    return [("#%02x%02x%02x" % tuple(uniq[i]), round(100.0 * counts[i] / total, 1)) for i in order]


def main():
    cmd, path = sys.argv[1], sys.argv[2]
    a = load(path)
    x1, y1, x2, y2 = [int(v) for v in sys.argv[3:7]]
    r = region(a, x1, y1, x2, y2)
    h, w, _ = r.shape
    if cmd == "colors":
        n = int(sys.argv[7]) if len(sys.argv) > 7 else 6
        print("region %dx%d  dominant:" % (w, h))
        for hexv, pct in dominant(r, n):
            print("  %s  %5.1f%%" % (hexv, pct))
    elif cmd == "accent":
        # rightmost column of the given accent colour, as a fraction of the bar
        hexv = sys.argv[7] if len(sys.argv) > 7 else "60b8f8"
        tgt = np.array([int(hexv[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.int16)
        mask = (np.abs(r - tgt).sum(axis=2) < 90)
        cols = np.where(mask.sum(axis=0) > 0)[0]
        if len(cols) == 0:
            print("accent %s not present" % hexv)
        else:
            print("accent %s: x=%d..%d (abs %d..%d) fraction=%.3f pixels=%d"
                  % (hexv, cols.min(), cols.max(), x1 + cols.min(), x1 + cols.max(),
                     (cols.max() + 1) / w, int(mask.sum())))
    elif cmd == "thumb":
        # position = column with the most accent pixels (the round thumb), which
        # is immune to the thin fill bar and to buffered segments
        hexv = sys.argv[7] if len(sys.argv) > 7 else "60b8f8"
        tgt = np.array([int(hexv[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.int16)
        mask = (np.abs(r - tgt).sum(axis=2) < 90)
        cols = mask.sum(axis=0)
        if cols.max() == 0:
            print("kk")
        else:
            j = int(np.argmax(cols))
            print("thumb col %d (abs %d) fraction=%.3f height=%d"
                  % (j, x1 + j, j / float(w), int(cols[j])))
    elif cmd == "seek":
        # the fill is the most saturated colour present; the track is desaturated
        mx = r.max(axis=2)
        mn = r.min(axis=2)
        sat = mx - mn
        bright = mx > 40
        mask = (sat > 40) & bright
        cols = mask.sum(axis=0)
        hit = np.where(cols > max(1, h * 0.25))[0]
        if len(hit) == 0:
            print("no saturated fill found in region")
            # fall back: brightest column profile
            prof = r.mean(axis=(0, 2))
            j = int(np.argmax(prof))
            print("brightest column x=%d (absolute %d) mean=%.1f" % (j, x1 + j, prof[j]))
            sys.exit(0)
        fill_end = x1 + int(hit.max()) + 1
        frac = (hit.max() + 1) / w
        print("fill x=%d..%d  width=%d/%d  fraction=%.3f" % (x1 + int(hit.min()), fill_end,
                                                             int(hit.max() - hit.min() + 1), w, frac))
        print("colours:", dominant(r, 4))
    elif cmd == "bbox":
        bg = sys.argv[sys.argv.index("--bg") + 1]
        bgc = np.array([int(bg[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.int16)
        diff = np.abs(r - bgc).sum(axis=2) > 24
        ys, xs = np.where(diff)
        if len(xs) == 0:
            print("region is uniform %s" % bg)
            sys.exit(0)
        print("non-bg bbox (absolute): %d,%d-%d,%d  (%dx%d px)  coverage=%.1f%%"
              % (x1 + xs.min(), y1 + ys.min(), x1 + xs.max() + 1, y1 + ys.max() + 1,
                 xs.max() - xs.min() + 1, ys.max() - ys.min() + 1, 100.0 * len(xs) / (w * h)))
    elif cmd == "col":
        prof = r.mean(axis=2).mean(axis=0)
        step = max(1, w // 60)
        print("x(rel) x(abs) mean")
        for j in range(0, w, step):
            print("%4d %5d %6.1f" % (j, x1 + j, prof[j]))
    else:
        print(__doc__)
        sys.exit(2)


if __name__ == "__main__":
    main()

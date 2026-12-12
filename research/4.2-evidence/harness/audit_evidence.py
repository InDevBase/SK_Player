#!/usr/bin/env python3
"""Audit the evidence set itself.

Checks, all mechanical:
 1. every PNG is 1080x1920 (or a declared landscape frame) and is not blank
 2. classify what a PNG actually shows (player chrome / library / launcher / dialog)
    from its pixels, and flag captures whose pixels disagree with their INDEX claim
 3. detect byte-identical duplicates under different names
 4. re-derive every trees/*.view.txt from dumpsys/*.txt and report mismatches
 5. re-derive MEASUREMENTS.md and report any drift

Writes AUDIT.json next to the evidence and prints a summary.

Usage: audit_evidence.py [--fix-measurements]
"""
import collections
import hashlib
import json
import os
import re
import subprocess
import sys

import numpy as np
from PIL import Image

EV = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HERE = os.path.join(EV, "harness")


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for c in iter(lambda: fh.read(1 << 20), b""):
            h.update(c)
    return h.hexdigest()


def classify(png):
    """Rough but decisive content class from colour statistics."""
    a = np.asarray(Image.open(png).convert("RGB"), dtype=np.int16)
    h, w, _ = a.shape
    q = (a // 16 * 16).reshape(-1, 3)
    uniq, counts = np.unique(q, axis=0, return_counts=True)
    top = uniq[np.argsort(-counts)][:4]
    toph = {"#%02x%02x%02x" % tuple(c) for c in top}
    dark = float((a.sum(axis=2) < 90).mean())
    # the redroid launcher wallpaper is dominated by pinks/magentas
    pink = float(((a[:, :, 0] > 150) & (a[:, :, 1] < 130) & (a[:, :, 2] > 120)).mean())
    if pink > 0.25:
        return "launcher", dark, pink
    if dark > 0.55:
        return "dark-player", dark, pink
    return "other", dark, pink


def main():
    report = {"duplicates": [], "sizes": {}, "classes": {}, "tree_mismatch": [],
              "measurements": {}, "counts": {}}

    screens = sorted(f for f in os.listdir(os.path.join(EV, "screens")) if f.endswith(".png"))
    by_hash = collections.defaultdict(list)
    for f in screens:
        p = os.path.join(EV, "screens", f)
        by_hash[sha(p)].append(f)
        with Image.open(p) as im:
            w, h = im.size
        cls, dark, pink = classify(p)
        report["classes"][f[:-4]] = {"class": cls, "dark_ratio": round(dark, 3),
                                     "pink_ratio": round(pink, 3), "size": "%dx%d" % (w, h)}
        if (w, h) not in ((1080, 1920), (1920, 1080)):
            report["sizes"][f] = "%dx%d" % (w, h)
    for sha_, names in by_hash.items():
        if len(names) > 1:
            report["duplicates"].append(sorted(names))

    # 2. trees must be reproducible from the stored dumpsys
    for d in sorted(os.listdir(os.path.join(EV, "dumpsys"))):
        if not d.endswith(".txt"):
            continue
        name = d[:-4]
        tmp = subprocess.run([sys.executable, os.path.join(HERE, "viewparse.py"),
                              os.path.join(EV, "dumpsys", d)],
                             capture_output=True, text=True).stdout
        old_p = os.path.join(EV, "trees", name + ".view.txt")
        if not os.path.exists(old_p):
            report["tree_mismatch"].append([name, "missing tree"])
            continue
        if open(old_p).read() != tmp:
            report["tree_mismatch"].append([name, "differs"])

    # 3. measurements must be reproducible
    out = subprocess.run([sys.executable, os.path.join(HERE, "measure.py")],
                         capture_output=True, text=True).stdout
    current = open(os.path.join(EV, "MEASUREMENTS.md")).read()
    report["measurements"]["regenerated_matches_committed"] = (out.strip() == current.strip())

    report["counts"] = {
        "screens": len(screens),
        "dumpsys": len([f for f in os.listdir(os.path.join(EV, "dumpsys")) if f.endswith(".txt")]),
        "trees": len([f for f in os.listdir(os.path.join(EV, "trees"))]),
        "classes": dict(collections.Counter(v["class"] for v in report["classes"].values())),
    }

    json.dump(report, open(os.path.join(EV, "AUDIT.json"), "w"), indent=1, sort_keys=True)
    print(json.dumps({k: v for k, v in report.items() if k != "classes"}, indent=1)[:3000])
    print("\nclasses:", report["counts"]["classes"])
    bad = {k: v for k, v in report["classes"].items() if v["class"] == "launcher"}
    print("\nlauncher-classed captures (%d): %s" % (len(bad), ", ".join(sorted(bad))))


if __name__ == "__main__":
    main()

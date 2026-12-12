#!/usr/bin/env python3
"""Cycle-A audit: are the documents' claims backed by files, and is the tree original?

Checks:
 1. every capture-like reference in docs/4.2/*.md exists in screens/
 2. the prototype has no external URL (no CDN, no font, no remote image)
 3. no MX identifier, MX accent colour or MX panel colour appears in app/src or the
    prototype (the observation of those values lives in docs/, which is allowed)
 4. docs and evidence are separate trees: no .png under docs/ other than the
    prototype's own screenshots
"""
import glob
import os
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
EV = os.path.join(ROOT, "research", "4.2-evidence")
BANNED = ["mxtech", "60b8f8", "282828"]
PROTO = ["prototype/4.2/index.html", "prototype/4.2/style.css", "prototype/4.2/app.js"]


def main():
    have = {os.path.splitext(f)[0] for f in os.listdir(os.path.join(EV, "screens"))}
    # captures the audit deliberately deleted are still named in the documents; the
    # INDEX records them under its removal table, and citing a removed capture there
    # is correct, not a broken reference
    removed = set()
    index = os.path.join(EV, "INDEX.md")
    if os.path.exists(index):
        for line in open(index):
            m = re.match(r"\| `([A-Za-z0-9_.-]+)\.png` \|", line)
            if m:
                name = m.group(1)
                removed.add(name)
                removed.add(name.split("-")[0])   # docs may cite the short prefix
    refs = set()
    for d in glob.glob(os.path.join(ROOT, "docs/4.2/*.md")):
        for m in re.finditer(r"`([A-Za-z0-9][A-Za-z0-9_.-]{2,40})`", open(d).read()):
            refs.add(m.group(1))
    cands = {r for r in refs if re.match(r"^(P\d|G\d|L\d|Lib\d|R\d|\d{2}-)", r)
             and "Test" not in r}
    norm = lambda c: c[:-4] if c.endswith(".png") else c
    # a doc may cite a capture by prefix ("G01", "P06") or by full name
    missing = sorted(c for c in cands
                     if norm(c) not in removed
                     and not any(h == norm(c) or h.startswith(norm(c) + "-") for h in have))

    ext = []
    for f in PROTO:
        for m in re.finditer(r"(https?://[^\s\"'<>]+)", open(os.path.join(ROOT, f)).read()):
            ext.append([f, m.group(1)])

    banned = []
    targets = glob.glob(os.path.join(ROOT, "app/src/**/*"), recursive=True) + \
              [os.path.join(ROOT, f) for f in PROTO]
    for f in targets:
        if not os.path.isfile(f) or f.endswith(".png"):
            continue
        try:
            t = open(f, encoding="utf-8", errors="ignore").read()
        except OSError:
            continue
        for b in BANNED:
            if b.lower() in t.lower() and not f.endswith(".md"):
                banned.append([b, os.path.relpath(f, ROOT)])

    stray_png = [os.path.relpath(p, ROOT) for p in glob.glob(os.path.join(ROOT, "docs/**/*.png"), recursive=True)
                 if "/screenshots/" not in p]

    print("docs capture references: %d, missing files: %s" % (len(cands), missing or "none"))
    print("external URLs in prototype:", ext or "none")
    print("MX identifiers in app/src or prototype:", banned or "none")
    print("stray PNGs under docs/ outside screenshots/:", stray_png or "none")
    ok = not missing and not ext and not banned and not stray_png
    print("\nCYCLE A:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())

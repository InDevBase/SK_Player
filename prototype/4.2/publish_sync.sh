#!/usr/bin/env bash
# Build the publishable copy of the prototype.
#
# Why this exists: FreePi Sites serves a page's own markup only with the
# `?_fpf=1` query (a bare path returns the surrounding shell), strips inline
# <script> blocks, and serves sibling assets only with the same query. So the
# published copy must reference `app.js?_fpf=1` and `style.css?_fpf=1`, while the
# repository copy keeps plain relative paths so it opens from file:// and the
# check harness can run against it unchanged.
#
#   ./publish_sync.sh <target-dir>      e.g. ~/SK/prototype-site
set -eu
SRC="$(cd "$(dirname "$0")" && pwd)"
DST="${1:?usage: publish_sync.sh <target-dir>}"
mkdir -p "$DST"

python3 - "$SRC" "$DST" <<'PY'
import re, shutil, sys, pathlib
src, dst = map(pathlib.Path, sys.argv[1:3])
html = (src / "index.html").read_text()
html = html.replace('href="style.css"', 'href="style.css?_fpf=1"')
html = html.replace('src="app.js"', 'src="app.js?_fpf=1"')
(dst / "index.html").write_text(html)
for f in ("style.css", "app.js"):
    shutil.copy2(src / f, dst / f)
for f in ("compare.html",):
    shutil.copy2(src / f, dst / f)
shots = dst / "screens"
if shots.exists():
    shutil.rmtree(shots)
shutil.copytree(src / "screens", shots)
media = dst / "media"
media.mkdir(exist_ok=True)
for f in ("sample.webm", "sample.mp4", "sample.vtt", "LICENSE-media.txt"):
    shutil.copy2(src / "media" / f, media / f)
# the comparison page is hand-written in the site folder; keep it if present
munge = (dst / "compare.html")
if munge.exists():
    t = munge.read_text()
    t = t.replace('href="./index.html"', 'href="./?_fpf=1"')
    t = t.replace('href="./compare.html"', 'href="./compare.html?_fpf=1"')
    munge.write_text(t)
print("synced", dst)
PY

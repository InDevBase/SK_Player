#!/usr/bin/env bash
# Regenerate SK Player 4.2 design-lab preview PNGs (local Chromium, no network).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CHROME="${CHROME_BIN:-/home/ubuntu/.cache/ms-playwright/chromium-1259/chrome-linux-arm64/chrome}"
[ -x "$CHROME" ] || { echo "Chromium not found: $CHROME" >&2; exit 1; }
OUT="$ROOT/previews"; mkdir -p "$OUT"
shot(){ # name, query, width, height, scale
  local name="$1" q="$2" w="$3" h="$4" scale="$5"
  timeout 30 "$CHROME" --headless=new --no-sandbox --disable-gpu --hide-scrollbars \
    --force-device-scale-factor="$scale" --window-size="$w,$h" --virtual-time-budget=1500 \
    --screenshot="$OUT/$name.png" "file://$ROOT/prototypes/index.html?$q&embed=1" >/dev/null 2>&1
  printf '%-42s %s\n' "$name.png" "$(stat -c%s "$OUT/$name.png") bytes"
}
for c in a b b2 c; do
  shot "$c-home-phone-light"    "concept=$c&theme=light&device=phone&screen=home" 390 844 2
  shot "$c-home-phone-dark"     "concept=$c&theme=dark&device=phone&screen=home" 390 844 2
  shot "$c-library-phone-light" "concept=$c&theme=light&device=phone&screen=library" 390 844 2
  shot "$c-folder-phone-dark"   "concept=$c&theme=dark&device=phone&screen=folder" 390 844 2
  shot "$c-search-phone-light"  "concept=$c&theme=light&device=phone&screen=search&q=signal" 390 844 2
  shot "$c-selection-phone-dark" "concept=$c&theme=dark&device=phone&screen=selection" 390 844 2
  shot "$c-menus-phone-light"   "concept=$c&theme=light&device=phone&screen=menus&menu=sort" 390 844 2
  shot "$c-settings-phone-dark" "concept=$c&theme=dark&device=phone&screen=settings&hidden=1" 390 844 2
  shot "$c-home-tablet-light"   "concept=$c&theme=light&device=tablet&screen=home" 1180 820 1.5
  shot "$c-library-tablet-dark" "concept=$c&theme=dark&device=tablet&screen=library" 1180 820 1.5
  shot "$c-components-phone-light" "concept=$c&theme=light&device=phone&screen=components" 390 844 2
done
shot "playback-approved-phone" "concept=a&theme=dark&device=phone&screen=playback" 390 844 2
shot "playback-approved-phone-drawer" "concept=a&theme=dark&device=phone&screen=playback&drawer=1" 390 844 2
shot "playback-approved-tablet" "concept=a&theme=dark&device=tablet&screen=playback" 1180 820 1.5
shot "b2-playback-phone-dark" "concept=b2&theme=dark&device=phone&screen=playback" 390 844 2
echo "done: $(ls "$OUT"/*.png | wc -l) previews in $OUT"

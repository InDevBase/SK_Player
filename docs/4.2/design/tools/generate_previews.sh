#!/usr/bin/env bash
# Regenerate locked B2 final preview PNGs (local Chromium, no network).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CHROME="${CHROME_BIN:-/home/ubuntu/.cache/ms-playwright/chromium-1259/chrome-linux-arm64/chrome}"
[ -x "$CHROME" ] || { echo "Chromium not found: $CHROME" >&2; exit 1; }
OUT="$ROOT/previews"; mkdir -p "$OUT"
shot(){ # name, query, width, height, scale
  local name="$1" q="$2" w="$3" h="$4" scale="$5"
  timeout 30 "$CHROME" --headless=new --no-sandbox --disable-gpu --hide-scrollbars \
    --force-device-scale-factor="$scale" --window-size="$w,$h" --virtual-time-budget=1600 \
    --screenshot="$OUT/$name.png" "file://$ROOT/prototypes/index.html?$q&embed=1" >/dev/null 2>&1
  printf '%-44s %s\n' "$name.png" "$(stat -c%s "$OUT/$name.png") bytes"
}
shot "b2-home-phone-light"        "screen=home&palette=b2&theme=light&device=phone" 390 844 2
shot "b2-home-phone-dark"         "screen=home&palette=b2&theme=dark&device=phone" 390 844 2
shot "b2-home-list-phone-light"   "screen=home&palette=b2&theme=light&device=phone&view=list" 390 844 2
shot "b2-home-tablet-light"       "screen=home&palette=b2&theme=light&device=tablet" 1180 820 1.5
shot "b2-home-tablet-dark"        "screen=home&palette=b2&theme=dark&device=tablet" 1180 820 1.5
shot "b2-folder-phone-dark"       "screen=folder&palette=b2&theme=dark&device=phone" 390 844 2
shot "b2-search-phone-light"      "screen=search&palette=b2&theme=light&device=phone&q=signal" 390 844 2
shot "b2-folder-menu-phone-dark"  "screen=folder-menu&palette=b2&theme=dark&device=phone" 390 844 2
shot "b2-video-menu-phone-light"  "screen=video-menu&palette=b2&theme=light&device=phone" 390 844 2
shot "b2-sort-phone-dark"         "screen=sort&palette=b2&theme=dark&device=phone" 390 844 2
shot "b2-settings-phone-dark"     "screen=settings&palette=b2&theme=dark&device=phone" 390 844 2
shot "b2-appearance-phone-light"  "screen=appearance&palette=b2&theme=light&device=phone" 390 844 2
shot "b2-playback-settings-phone-light" "screen=playback-settings&palette=b2&theme=light&device=phone" 390 844 2
shot "b2-hidden-phone-dark"       "screen=hidden&palette=b2&theme=dark&device=phone" 390 844 2
shot "b2-about-phone-light"       "screen=about&palette=b2&theme=light&device=phone" 390 844 2
shot "b2-network-phone-dark"      "screen=network&palette=b2&theme=dark&device=phone&entitlement=free" 390 844 2
shot "b2-network-phone-light-premium" "screen=network&palette=b2&theme=light&device=phone&entitlement=premium" 390 844 2
shot "b2-network-tablet-dark"     "screen=network&palette=b2&theme=dark&device=tablet&entitlement=free" 1180 820 1.5
shot "b2-pro-sheet-phone-dark"    "screen=pro&palette=b2&theme=dark&device=phone&entitlement=free" 390 844 2
shot "b2-theme-emerald-light-phone" "screen=home&palette=emerald&theme=light&device=phone" 390 844 2
shot "b2-theme-violet-dark-phone"   "screen=home&palette=violet&theme=dark&device=phone" 390 844 2
shot "b2-theme-amber-light-phone"   "screen=home&palette=amber&theme=light&device=phone" 390 844 2
shot "b2-components-phone-light"  "screen=components&palette=b2&theme=light&device=phone" 390 844 2
shot "b2-playback-phone-dark"     "screen=playback&palette=b2&theme=dark&device=phone" 390 844 2
shot "b2-playback-tablet-dark"    "screen=playback&palette=b2&theme=dark&device=tablet" 1180 820 1.5
echo "done: $(ls "$OUT"/*.png | wc -l) previews in $OUT (+ $(ls "$OUT/archive-pre-final" | wc -l) archived)"

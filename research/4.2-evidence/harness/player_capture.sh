#!/usr/bin/env bash
# Capture one *player* observation of MX Player:
#   - screenshot (PNG)
#   - full view hierarchy from `dumpsys activity top -a` (sees non-a11y chrome)
#   - uiautomator XML (a11y view, for anything the app does expose)
#   - parsed tables for both
#   - meta record with focus, display rotation, media position
# Usage: ./player_capture.sh <name> ["note"]
set -u
EV="${EV:-/home/ubuntu/SK-4.2/research/4.2-evidence}"
ADB="${ADB:-adb -s localhost:5555}"
NAME="${1:?usage: player_capture.sh <name> [note]}"
NOTE="${2:-}"
mkdir -p "$EV/screens" "$EV/trees" "$EV/notes" "$EV/dumpsys"

if [ -e "$EV/screens/$NAME.png" ]; then
  n=2; while [ -e "$EV/screens/$NAME-$n.png" ]; do n=$((n+1)); done
  NAME="$NAME-$n"
fi

$ADB exec-out screencap -p > "$EV/screens/$NAME.png" 2>/dev/null
$ADB shell dumpsys activity top -a > "$EV/dumpsys/$NAME.txt" 2>/dev/null
$ADB shell rm -f /sdcard/ui.xml >/dev/null 2>&1
$ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
$ADB pull /sdcard/ui.xml "$EV/trees/$NAME.a11y.xml" >/dev/null 2>&1
python3 "$EV/harness/viewparse.py" "$EV/dumpsys/$NAME.txt" > "$EV/trees/$NAME.view.txt" 2>&1
python3 "$EV/harness/viewparse.py" "$EV/dumpsys/$NAME.txt" --all > "$EV/trees/$NAME.viewall.txt" 2>&1
python3 "$EV/harness/uiparse.py" "$EV/trees/$NAME.a11y.xml" > "$EV/trees/$NAME.a11y.txt" 2>&1
{
  echo "name: $NAME"
  echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "note: $NOTE"
  echo "focus: $($ADB shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | sed 's/^ *//')"
  echo "rotation: $($ADB shell dumpsys display 2>/dev/null | grep -m1 -o 'mCurrentOrientation=[0-9]')"
  echo "png_sha256: $(sha256sum "$EV/screens/$NAME.png" 2>/dev/null | cut -d' ' -f1)"
  echo "dumpsys_sha256: $(sha256sum "$EV/dumpsys/$NAME.txt" 2>/dev/null | cut -d' ' -f1)"
} > "$EV/notes/$NAME.meta"
echo "$NAME"

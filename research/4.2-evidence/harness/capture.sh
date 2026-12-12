#!/usr/bin/env bash
# Capture one observation: uiautomator XML + PNG + a parsed table, under a stable name.
#   ./capture.sh <name> ["note"]
# Writes into $EV/screens, $EV/trees, $EV/notes. Refuses to overwrite silently:
# an existing name gets a -2, -3 suffix so two different states can never share a file.
set -u
EV="${EV:-/home/ubuntu/SK-4.2/research/4.2-evidence}"
ADB="${ADB:-adb -s localhost:5555}"
NAME="${1:?usage: capture.sh <name> [note]}"
NOTE="${2:-}"
mkdir -p "$EV/screens" "$EV/trees" "$EV/notes"

if [ -e "$EV/screens/$NAME.png" ]; then
  n=2; while [ -e "$EV/screens/$NAME-$n.png" ]; do n=$((n+1)); done
  NAME="$NAME-$n"
fi

$ADB shell rm -f /sdcard/ui.xml >/dev/null 2>&1
$ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
$ADB pull /sdcard/ui.xml "$EV/trees/$NAME.xml" >/dev/null 2>&1
$ADB exec-out screencap -p > "$EV/screens/$NAME.png" 2>/dev/null
python3 "$EV/harness/uiparse.py" "$EV/trees/$NAME.xml" > "$EV/trees/$NAME.txt" 2>&1
{
  echo "name: $NAME"
  echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "note: $NOTE"
  echo "focus: $($ADB shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | sed 's/^ *//')"
  echo "png_sha256: $(sha256sum "$EV/screens/$NAME.png" 2>/dev/null | cut -d' ' -f1)"
  echo "xml_sha256: $(sha256sum "$EV/trees/$NAME.xml" 2>/dev/null | cut -d' ' -f1)"
} > "$EV/notes/$NAME.meta"
echo "$NAME"

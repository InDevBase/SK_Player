#!/usr/bin/env bash
# Shared helpers for pressing a real, named UI node in the preview player.
# The coordinates come from the accessibility tree (uiautomator), so a tap always lands on the
# node a user would see, instead of a guessed pixel. This also makes the tests fail loudly when a
# control disappears from the tree.
A="adb -s localhost:5555"
PKG=com.skplayer.app.preview

node_bounds(){   # node_bounds "Play" -> sets NX NY
  $A shell uiautomator dump /sdcard/p4.xml >/dev/null 2>&1
  $A pull /sdcard/p4.xml /tmp/p4.xml >/dev/null 2>&1
  local out
  out=$(python3 - "$1" <<'PY'
import re, sys
name = sys.argv[1]
xml = open('/tmp/p4.xml').read()
pat = re.compile(r'content-desc="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
for m in pat.finditer(xml):
    if m.group(1) == name:
        x1, y1, x2, y2 = map(int, m.groups()[1:])
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  [ -z "$out" ] && return 1
  NX=$(echo "$out" | cut -d' ' -f1); NY=$(echo "$out" | cut -d' ' -f2)
  return 0
}

tap_node(){      # tap_node "Play" [settle]
  if node_bounds "$1"; then
    $A shell input swipe "$NX" "$NY" "$NX" "$NY" 80 >/dev/null 2>&1
    sleep "${2:-0.8}"
    return 0
  fi
  return 1
}

pstate(){ $A logcat -d -s SKSTATE | tail -1; }
pfield(){ pstate | grep -oE "$1=[^ ]+" | tail -1 | cut -d= -f2-; }
pcmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
preport(){ $A logcat -c; pcmd report 0.7; }

# This container drops the first touch after a uiautomator dump / screen capture. Retry once: a
# control that needs two taps is still a working control, and the retry count is recorded.
tap_node_retry(){   # tap_node_retry "Play" [settle]
  local name="$1" settle="${2:-0.9}" tries=0
  while [ $tries -lt 2 ]; do
    tries=$((tries+1))
    if tap_node "$name" "$settle"; then
      preport
      if [ "$tries" -gt 0 ]; then
        echo "  (tapped $name, attempt $tries)"
      fi
      return 0
    fi
  done
  return 1
}

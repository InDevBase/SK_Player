#!/usr/bin/env bash
# Touch tests for the 4.2 playback prototype (landscape 1920x1080, portrait 1080x1920).
#
# Two facts this harness encodes:
#  1. `input tap` is unreliable in this container - it is frequently dropped, which is what
#     produced the earlier 8/8 FAIL table. `input swipe x y x y 80` is a real press-release
#     pair and delivers every time.
#  2. Every assertion reads the player state back through the debug `report` command
#     (logcat tag SKSTATE) and compares before/after, so a stale frame cannot fake a pass.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
OUT="$EV/apk"
MAN="$OUT/hit-tests.tsv"
ADB="adb -s localhost:5555"
PKG=com.skplayer.demo42
printf "test\tresult\tdetail\n" > "$MAN"

cmd()  { $ADB shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; }
tap()  { $ADB shell input swipe "$1" "$2" "$1" "$2" 80 >/dev/null 2>&1; sleep 0.55; }
# The first touch after the system bars hide is consumed by the system in immersive mode.
# Prime the surface once so the measured tap is the second one, like a real user's.
prime() { $ADB shell input swipe 480 300 481 300 60 >/dev/null 2>&1; sleep 0.45; cmd hold; sleep 0.45; }
state() {
  $ADB logcat -c >/dev/null 2>&1
  cmd report
  sleep 0.45
  $ADB logcat -d -s SKSTATE 2>/dev/null | grep -o "playing=[a-z]* .*" | tail -1
}
field() { echo "$1" | grep -o "$2=[^ ]*" | cut -d= -f2 | tr -d ','; }
report() { printf "%s\t%s\t%s\n" "$1" "$2" "$3" >> "$MAN"; [ "$2" = PASS ] && echo "  PASS $1" || echo "  FAIL $1 ($3)"; }

# expects the field to change from `before` and (optionally) land on `want`
flip() { # name key before after want
  if [ "$4" = "$5" ] && [ "$3" != "$5" ]; then report "$1" PASS "$2: $3 -> $5"; else report "$1" FAIL "$2: $3 -> $4 (want $5)"; fi
}
same() { # name key before after
  if [ "$3" = "$4" ]; then report "$1" PASS "$2 stays $3"; else report "$1" FAIL "$2: $3 -> $4"; fi
}

open_land() {
  $ADB shell wm size 1920x1080 >/dev/null 2>&1
  $ADB shell am force-stop $PKG; sleep 1.0
  $ADB shell am start -n $PKG/.MainActivity --ei clip 1 >/dev/null 2>&1
  sleep 3.0; cmd pause; sleep 0.4; cmd hold; sleep 0.6
}

echo "== landscape touch tests =="
open_land
prime
cmd pause; sleep 0.6; cmd hold; sleep 0.4; s0=$(state); tap 960 894; s1=$(state)
flip "play-toggle-on" playing "$(field "$s0" playing)" "$(field "$s1" playing)" true
cmd play; sleep 0.6; cmd hold; sleep 0.4; s1b=$(state); tap 960 894; s2=$(state)
flip "play-toggle-off" playing "$(field "$s1b" playing)" "$(field "$s2" playing)" false

tap 98 894;  s3=$(state); flip "lock" locked "$(field "$s2" locked)" "$(field "$s3" locked)" true
tap 98 894;  s4=$(state); flip "unlock" locked "$(field "$s3" locked)" "$(field "$s4" locked)" false

# right end of the transport row: SK hides the -10/+10 pair in landscape, so a tap there
# must change nothing at all (MX has nothing there either)
cmd pause; sleep 0.4; cmd hold; sleep 0.4; s5=$(state); tap 1700 894; s6=$(state); same "seek-pair-hidden" pos "$(field "$s5" pos)" "$(field "$s6" pos)"

cmd seekbtns:on; sleep 0.5; cmd seek:8000; sleep 0.6; cmd pause; sleep 0.4; cmd hold; sleep 0.5
# read the button rectangle from the hierarchy instead of guessing coordinates
$ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
$ADB pull /sdcard/ui.xml /tmp/fwd.xml >/dev/null 2>&1
FW=$(python3 - "$EV" <<'PYEOF'
import re, sys
s = open('/tmp/fwd.xml').read()
m = re.search(r'content-desc="Forward 10 seconds"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s)
print(f"{(int(m.group(1))+int(m.group(3)))//2} {(int(m.group(2))+int(m.group(4)))//2}" if m else "")
PYEOF
)
if [ -z "$FW" ]; then report "seek-pair-visible" FAIL "Forward node missing"; else report "seek-pair-visible" PASS "node at $FW"; fi
prime; cmd hold; sleep 0.5; s7=$(state)
[ -n "$FW" ] && tap $(echo $FW) ; sleep 0.6; s8=$(state)
p7=$(field "$s7" pos); p8=$(field "$s8" pos)
if [ "$p8" -gt "$p7" ]; then report "seek-forward" PASS "pos $p7 -> $p8"; else report "seek-forward" FAIL "pos $p7 -> $p8"; fi
cmd seekbtns:off; sleep 0.3

tap 1867 126; s9=$(state); flip "overflow" drawer "$(field "$s8" drawer)" "$(field "$s9" drawer)" true
cmd closedrawer; sleep 0.4; cmd hold; sleep 0.4
s10=$(state); tap 960 400; s11=$(state); flip "tap-toggle-chrome" chrome "$(field "$s10" chrome)" "$(field "$s11" chrome)" false

cmd hold; sleep 0.4; tap 60 120; s12=$(state); flip "back-to-library" inPlayer "$(field "$s11" inPlayer)" "$(field "$s12" inPlayer)" false

echo "== re-entry: library -> player -> touch =="
$ADB shell input swipe 960 333 960 333 80 >/dev/null 2>&1; sleep 2.4
cmd pause; sleep 0.4; cmd hold; sleep 0.5; prime; s13=$(state)
tap 960 894; s14=$(state)
flip "reentry-play-toggle" playing "$(field "$s13" playing)" "$(field "$s14" playing)" true

echo "== portrait sanity =="
$ADB shell wm size 1080x1920 >/dev/null 2>&1; sleep 1.6; cmd pause; sleep 0.4; cmd hold; sleep 0.6
prime; s15=$(state); tap 540 1734; s16=$(state)
flip "portrait-play-toggle" playing "$(field "$s15" playing)" "$(field "$s16" playing)" true

$ADB shell wm size 1920x1080 >/dev/null 2>&1
awk -F'\t' 'NR>1{c[$2]++} END{for(k in c) print k, c[k]}' "$MAN"

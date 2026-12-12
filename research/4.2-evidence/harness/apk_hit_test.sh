#!/usr/bin/env bash
# Touch-target hit tests for the SK Player 4.2 prototype.
#
# Coordinates are computed from the measured metrics, not from a uiautomator dump: a dump
# leaves the accessibility connection active for a moment and the next injected tap is
# dropped in this container, which made earlier versions of this script report false
# failures. Assertions read the app's own state report (`SKSTATE` in logcat).
#
# Portrait reference, 1080 x 1920 px, navigation bar 126 px:
#   transport row centre y = 1920 - 126 - 121/2 = 1734
#   lock x = 24 + 149/2 = 98 · play x = 540 · prev 391 · next 689
#   seek- x = 1080 - 24 - 149 - 74 = 833 · seek+ x = 1080 - 24 - 74 = 982
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
ADB="adb -s localhost:5555"
OUT="$EV/apk"; PKG=com.skplayer.demo42
MAN="$OUT/hit-tests.tsv"; rm -f "$MAN"; printf "test\tstatus\tdetail\n" > "$MAN"

Y=1734
LOCKX=98; PLAYX=540; PREVX=391; NEXTX=689; REWX=833; FWDX=982; BACKX=73; BACKY=136; OVERFLOWX=1028

cmd() { $ADB shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep 0.45; }
tap() { $ADB shell input tap "$1" "$2"; sleep 0.9; }
state() {
  $ADB logcat -c >/dev/null 2>&1
  $ADB shell am broadcast -a $PKG.DEBUG --es cmd "report" >/dev/null 2>&1
  sleep 0.4
  $ADB logcat -d 2>/dev/null | grep SKSTATE | tail -1
}
field() { echo "$1" | sed -n "s/.*$2=\([^ ]*\).*/\1/p"; }
record() { printf "%s\t%s\t%s\n" "$1" "$2" "$3" >> "$MAN"; echo "  $1: $2 – $3"; }
start() {
  # cold start straight into the player: this is the launch path the owner uses
  $ADB shell am force-stop $PKG >/dev/null 2>&1; sleep 0.6
  $ADB shell am start -n $PKG/.MainActivity --ei clip 0 >/dev/null 2>&1; sleep 2.2
  cmd "unlock"; cmd "play"
  local i=0
  while [ $i -lt 5 ]; do
    cmd "hold"; sleep 0.4
    local st; st=$(state)
    [ "$(field "$st" chrome)" = "true" ] && [ "$(field "$st" locked)" = "false" ] && break
    i=$((i+1))
  done
}

echo "== play / pause =="
start
S=$(state)
if [ "$(field "$S" playing)" = "true" ]; then
  tap $PLAYX $Y; S=$(state)
  if [ "$(field "$S" playing)" = "false" ]; then record "play-toggle" PASS "tap at ($PLAYX,$Y) paused playback"
  else record "play-toggle" FAIL "tap at ($PLAYX,$Y) left playing=$(field "$S" playing)"; fi
else record "play-toggle" FAIL "playback was not running before the tap: $S"; fi

echo "== lock, then unlock through the chip =="
start
tap $LOCKX $Y; S=$(state)
if [ "$(field "$S" locked)" = "true" ]; then record "lock" PASS "tap at ($LOCKX,$Y) locked the screen"
else record "lock" FAIL "lock tap at ($LOCKX,$Y) gave $S"; fi
tap 126 960; S=$(state)
if [ "$(field "$S" locked)" = "false" ] && [ "$(field "$S" chrome)" = "true" ]; then
  record "unlock" PASS "chip tap at (126,960) unlocked and restored the chrome"
else record "unlock" FAIL "chip tap gave $S"; fi

echo "== seek forward / back =="
start; S0=$(state); P0=$(field "$S0" pos)
tap $FWDX $Y; S=$(state); P1=$(field "$S" pos)
D1=$(( ${P1:-0} - ${P0:-0} ))
if [ "$D1" -gt 8000 ]; then record "seek-forward" PASS "a tap at ($FWDX,$Y) moved ${P0}ms -> ${P1}ms (+${D1})"
else record "seek-forward" FAIL "forward tap moved ${P0} -> ${P1}"; fi
tap $REWX $Y; S=$(state); P2=$(field "$S" pos)
D2=$(( ${P1:-0} - ${P2:-0} ))
if [ "$D2" -gt 8000 ]; then record "seek-back" PASS "a tap at ($REWX,$Y) moved ${P1}ms -> ${P2}ms (-${D2})"
else record "seek-back" FAIL "rewind tap moved ${P1} -> ${P2}"; fi

echo "== slot edge: 40 px right of the forward glyph, still inside its 56.8 dp box =="
start; S0=$(state); P0=$(field "$S0" pos)
tap $((FWDX + 40)) $Y; S=$(state); P1=$(field "$S" pos)
if [ $(( ${P1:-0} - ${P0:-0} )) -gt 8000 ]; then record "seek-forward-edge" PASS "a tap 40 px off the glyph still seeks (${P0} -> ${P1})"
else record "seek-forward-edge" FAIL "the slot box is narrower than 56.8 dp (${P0} -> ${P1})"; fi

echo "== drawer from the overflow area =="
start
tap $OVERFLOWX $BACKY; S=$(state)
if [ "$(field "$S" drawer)" = "true" ]; then record "overflow" PASS "drawer opened from a tap at ($OVERFLOWX,$BACKY)"
else record "overflow" FAIL "drawer state after the tap: $S"; fi
cmd "closedrawer"

echo "== chrome toggle from the video =="
start; cmd "hide"; S=$(state)
if [ "$(field "$S" chrome)" = "false" ]; then
  tap 540 900; S=$(state)
  if [ "$(field "$S" chrome)" = "true" ]; then record "tap-toggle" PASS "a tap on the video restored the chrome"
  else record "tap-toggle" FAIL "tap did not restore the chrome"; fi
else record "tap-toggle" FAIL "hide did not hide the chrome"; fi

printf "\n== hit tests ==\n"; column -t -s $'\t' "$MAN"

#!/usr/bin/env bash
# Session ARCH - playback *architecture* research on MX Player 3.7.1.
#
# Round 1-2 studied the player as a picture. This session studies it as a program:
# every state below is captured with its full view hierarchy, so the result is the
# component tree, the layout rules, the visibility state machine and the gesture
# state machine - the things a reimplementation has to match to feel familiar.
#
# Portrait: 1080x1920 @420dpi (411 dp). Landscape: 1920x1080 via `wm size`, the only
# rotation this container can do (no sensor). Every capture records which one it was.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
source "$EV/harness/lib.sh"
MAN="$EV/manifest-arch.tsv"
SHOT="$EV/arch"

mkdir -p "$SHOT/screens" "$SHOT/trees" "$SHOT/notes"
rm -f "$MAN"; printf "step\tstatus\tnote\n" > "$MAN"

# capture into arch/ instead of the shared screens/ folder
cap_dump() { # name note - hierarchy + meta for an already captured png
  local name="$1" note="$2"
  adb -s localhost:5555 shell dumpsys activity top -a > "$SHOT/notes/$name.dumpsys.txt" 2>/dev/null
  adb -s localhost:5555 shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  adb -s localhost:5555 shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb -s localhost:5555 pull /sdcard/ui.xml "$SHOT/trees/$name.a11y.xml" >/dev/null 2>&1
  python3 "$EV/harness/viewparse.py" "$SHOT/notes/$name.dumpsys.txt" --all > "$SHOT/trees/$name.viewall.txt" 2>&1
  python3 "$EV/harness/uiparse.py" "$SHOT/trees/$name.a11y.xml" > "$SHOT/trees/$name.a11y.txt" 2>&1
  {
    echo "name: $name"; echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"; echo "note: $note"
    echo "display: $($ADB shell wm size | tr -d '\r')"
    echo "rotation: $($ADB shell dumpsys display 2>/dev/null | grep -m1 -o 'mCurrentOrientation=[0-9]')"
    echo "focus: $($ADB shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | sed 's/^ *//')"
    echo "png_sha256: $(sha256sum "$SHOT/screens/$name.png" | cut -d' ' -f1)"
  } > "$SHOT/notes/$name.meta"
  [ -s "$SHOT/screens/$name.png" ] && printf "%s\tOK\t%s\n" "$name" "$note" >> "$MAN" \
                                   || printf "%s\tFAIL\t%s\n" "$name" "$note" >> "$MAN"
  echo "  captured $name"
}
cap() { # name note - screenshot then dump (call pin first for chrome states)
  local name="$1" note="$2"
  adb -s localhost:5555 exec-out screencap -p > "$SHOT/screens/$name.png" 2>/dev/null
  cap_dump "$name" "$note"
}

mid() { # background gesture then capture mid-drag
  local name="$1" note="$2"; shift 2
  bash -c "$* &" ; sleep "${MIDWAIT:-1.5}"; cap "$name" "$note"; wait 2>/dev/null; sleep 0.9
}

# chrome is "up" when the transport row has a real size (the toolbar can be GONE
# while the bottom band is visible, so the older helper is not usable here)
chrome_up() {
  local b
  b=$($ADB shell dumpsys activity top -a 2>/dev/null | grep -m1 "subNaviBar" | grep -o "[0-9]*,[0-9]*-[0-9]*,[0-9]*")
  [ -n "$b" ] && [ "$b" != "0,0-0,0" ]
}
ensure_chrome2() {
  local i=0
  while ! chrome_up; do
    $ADB shell input tap 540 960; sleep 0.4; i=$((i+1))
    [ $i -ge 4 ] && { echo "WARN: chrome did not come up"; return 1; }
  done
}
# MX keeps the chrome up while paused and auto-hides it after ~2 s while playing, so
# every chrome capture below pauses first; the fast path is used for playing states.
playing() { $ADB shell dumpsys media_session 2>/dev/null | grep -m1 -o "state=PlaybackState {state=[0-9]" | grep -q "state=[23]"; }
tap_playpause() { $ADB shell input tap 539 1859; sleep 0.45; }
pin() { # show the chrome and hold it: pause if playing
  local i=0
  while ! chrome_up; do $ADB shell input tap 540 960; sleep 0.35; i=$((i+1)); [ $i -ge 5 ] && break; done
  if playing; then tap_playpause; fi
  sleep 0.25
}
resume_playing() { if ! playing; then $ADB shell input keyevent 126; sleep 0.6; fi; }
cap_fast() { # screenshot before anything else can hide the chrome
  local name="$1" note="$2"
  $ADB exec-out screencap -p > "$SHOT/screens/$name.png" 2>/dev/null
  cap_dump "$name" "$note"
}

# a fresh player every time, so no state leaks between groups
fresh() {
  $ADB shell am force-stop com.mxtech.videoplayer.ad; sleep 1.0
  $ADB shell am start -a android.intent.action.VIEW \
    -n com.mxtech.videoplayer.ad/com.mxtech.videoplayer.ad.ActivityScreen \
    -d "file:///sdcard/Movies/SKFixtures/long_feature.mkv" >/dev/null 2>&1
  sleep 3.2
  dismiss_resume >/dev/null 2>&1
  sleep 0.6
}
mid() { local name="$1" note="$2"; shift 2; bash -c "$* &"; sleep "${MIDWAIT:-1.5}"; cap "$name" "$note"; wait 2>/dev/null; sleep 0.9; }
menu() { pin; $ADB shell input tap "$1" "$2"; sleep 0.8; }

echo "== portrait: base states =="
fresh
$ADB shell input tap 540 960
cap_fast "A01-portrait-chrome" "portrait: chrome visible while playing, PNG taken <300 ms after the tap"
$ADB shell input tap 540 960; sleep 0.9
cap_fast "A02-portrait-hidden" "portrait: one tap hides every chrome layer"
pin
cap "A03-portrait-paused" "portrait: paused; the chrome is held up by the paused state"

echo "== portrait: drawer =="
fresh; pin
$ADB shell input tap 1027 136; sleep 0.8
cap "A04-drawer-root" "overflow drawer, section list"
tap_by_text "Play" >/dev/null 2>&1; sleep 0.8
cap "A05-drawer-play" "drawer > Play"
tap_by_text "Speed" >/dev/null 2>&1; sleep 0.9
cap "A06-speed-panel" "drawer > Play > Speed"
back; back; sleep 0.4

fresh; pin
$ADB shell input tap 1027 136; sleep 0.7
tap_by_text "Display" >/dev/null 2>&1; sleep 0.8
cap "A07-drawer-display" "drawer > Display"
tap_by_text "Aspect ratio" >/dev/null 2>&1; sleep 0.9
cap "A08-aspect-menu" "Display > Aspect ratio"
back; back; sleep 0.4

fresh; pin
$ADB shell input tap 1027 136; sleep 0.7
tap_by_text "Display" >/dev/null 2>&1; sleep 0.7
tap_by_text "Video zoom" >/dev/null 2>&1; sleep 0.9
cap "A09-video-zoom" "Display > Video zoom"
back; back; sleep 0.4

fresh; pin
$ADB shell input tap 1027 136; sleep 0.7
tap_by_text "Display" >/dev/null 2>&1; sleep 0.7
cap "A10b-drawer-display-open" "drawer > Display, second capture for row order"
tap_by_text "Orientation" >/dev/null 2>&1; sleep 0.9
cap "A10-orientation-menu" "Display > Orientation"
back; back; sleep 0.4

fresh; pin
$ADB shell input tap 1027 136; sleep 0.7
tap_by_text "Audio" >/dev/null 2>&1; sleep 0.8
cap "A11-drawer-audio" "drawer > Audio"
tap_by_text "Audio track" >/dev/null 2>&1; sleep 0.9
cap "A12-audio-track" "Audio > track list (English + Tamil in the fixture)"
back; back; sleep 0.4

fresh; pin
$ADB shell input tap 1027 136; sleep 0.7
tap_by_text "Subtitle" >/dev/null 2>&1; sleep 0.8
cap "A13-drawer-subtitle" "drawer > Subtitle"
tap_by_text "Subtitle track" >/dev/null 2>&1; sleep 0.9
cap "A14-subtitle-track" "Subtitle > track list"
back; back; sleep 0.4

fresh; pin
$ADB shell input tap 1027 136; sleep 0.7
tap_by_text "Tools" >/dev/null 2>&1; sleep 0.8
cap "A15-drawer-tools" "drawer > Tools"
tap_by_text "Properties" >/dev/null 2>&1; sleep 0.9
cap "A16-properties" "Tools > Properties"
back; back; sleep 0.4

fresh; pin
$ADB shell input tap 1027 136; sleep 0.7
tap_by_text "Display" >/dev/null 2>&1; sleep 0.7
tap_by_text "Decoder" >/dev/null 2>&1; sleep 0.9
cap "A17-decoder" "Display > Decoder chooser"
back; back; sleep 0.4

echo "== portrait: lock =="
fresh; pin
$ADB shell input tap 98 1859; sleep 1.0
cap "A18-locked" "transport row > lock: chrome gone, unlock chip only"
$ADB shell input tap 540 960; sleep 0.6
cap "A19-locked-tap" "locked: a tap on the video does nothing"

echo "== portrait: gesture feedback =="
fresh
mid "A20-seek-hud" "horizontal drag right, seek HUD mid-gesture" "$ADB shell input swipe 300 960 850 960 2400"
fresh
mid "A21-brightness-hud" "left-third vertical drag, brightness HUD mid-gesture" "$ADB shell input swipe 300 1400 300 600 3000"
fresh
mid "A22-volume-hud" "right-third vertical drag, volume HUD mid-gesture" "$ADB shell input swipe 800 600 800 1400 3000"
fresh
mid "A23-speed-hud" "long press held, temporary speed HUD" "$ADB shell input swipe 540 960 540 962 2200"

echo "== portrait: subtitle position =="
fresh; pin
$ADB shell input tap 539 1733 2>/dev/null; sleep 0.4
cap "A24-subtitle-visible" "paused with an embedded subtitle cue on screen"
pin

echo "== landscape (logical display 1920x1080) =="
$ADB shell wm size 1920x1080; sleep 2.5
fresh
$ADB shell input tap 960 540
cap_fast "B01-landscape-chrome" "landscape: chrome visible while playing"
$ADB shell input tap 960 540; sleep 0.9
cap_fast "B02-landscape-hidden" "landscape: chrome hidden"
pin
cap "B03-landscape-paused" "landscape: paused, chrome held"
$ADB shell input tap 1867 136; sleep 0.8
cap "B04-landscape-drawer" "landscape: overflow drawer"
tap_by_text "Display" >/dev/null 2>&1; sleep 0.7
tap_by_text "Aspect ratio" >/dev/null 2>&1; sleep 0.9
cap "B05-landscape-aspect" "landscape: Display > Aspect ratio"
back; back; sleep 0.4
fresh; pin
$ADB shell input tap 1867 136; sleep 0.8
cap "B06-landscape-drawer-again" "landscape: drawer, second capture for stability"
back; sleep 0.4
fresh
mid "B07-landscape-seek-hud" "landscape horizontal drag, seek HUD" "$ADB shell input swipe 500 540 1400 540 2400"
fresh; pin
$ADB shell input tap 98 540; sleep 0.5
cap "B08-landscape-lock-attempt" "landscape: tap where the lock sits in portrait (fallback probe)"
$ADB shell wm size reset; sleep 1.5

printf "\n== done ==\n"; column -t -s $'\t' "$MAN" | tail -40

#!/usr/bin/env bash
# Capture every playback state of the SK Player 4.2 prototype APK.
#
# The prototype exposes a debug command broadcast (DebugBridge.kt) so each state is
# entered explicitly instead of by blind taps: the chrome auto-hides after 2 s, so a
# coordinate-driven capture races the state machine and sometimes measures the wrong
# screen. With the bridge the state is set, then measured.
#
# Portrait 1080x1920 @420dpi; landscape via `wm size 1920x1080` (no sensor in the
# container). Every capture records a screenshot, the uiautomator hierarchy and a meta.
set -u
EV=/home/ubuntu/SK-4.2/research/4.2-evidence
ADB="adb -s localhost:5555"
OUT="$EV/apk"
PKG=com.skplayer.demo42

mkdir -p "$OUT/screens" "$OUT/trees" "$OUT/notes"
MAN="$OUT/manifest.tsv"; rm -f "$MAN"; printf "step\tstatus\tnote\n" > "$MAN"

cmd() { $ADB shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${SETTLE:-0.45}"; }
dump() {
  $ADB shell rm -f /sdcard/sk.xml >/dev/null 2>&1
  $ADB shell uiautomator dump /sdcard/sk.xml >/dev/null 2>&1
  $ADB pull /sdcard/sk.xml "$OUT/trees/$1.xml" >/dev/null 2>&1
}
cap() {
  local name="$1" note="$2"
  $ADB exec-out screencap -p > "$OUT/screens/$name.png" 2>/dev/null
  dump "$name"
  { echo "name: $name"; echo "utc: $(date -u +%Y-%m-%dT%H:%M:%SZ)"; echo "note: $note"
    echo "display: $($ADB shell wm size | tr -d '\r')"; } > "$OUT/notes/$name.meta"
  if grep -q "package=\"$PKG\"" "$OUT/trees/$name.xml" 2>/dev/null; then
    printf "%s\tOK\t%s\n" "$name" "$note" >> "$MAN"; echo "  $name"
  else
    printf "%s\tFAIL\t%s\n" "$name" "$note" >> "$MAN"; echo "  $name  (WRONG WINDOW)"
  fi
}
start_app() {
  $ADB shell am force-stop $PKG; sleep 0.8
  $ADB shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 2.0
}

echo "== library =="
$ADB shell wm size 1080x1920; sleep 1
start_app
cap "L01-library" "demo library, three clips"

echo "== portrait: base states =="
cmd "open:0"; sleep 1.6
cmd "hold"
cap "P01-chrome-playing" "portrait: chrome up while playing, held open for the capture"
cmd "hide"
cap "P02-chrome-hidden" "portrait: one tap hides every chrome layer"
cmd "chrome"; cmd "pause"
cap "P03-paused" "portrait: paused; the chrome never hides"

echo "== portrait: drawer =="
cmd "drawer:root"; sleep 0.3
cap "P04-drawer-root" "overflow drawer, measured row order"
cmd "closedrawer"; cmd "drawer:1"
cap "P05-drawer-display" "drawer > Display"
cmd "closedrawer"; cmd "drawer:2"
cap "P08-drawer-audio" "drawer > Audio"
cmd "closedrawer"; cmd "drawer:3"
cap "P23-drawer-subtitle" "drawer > Subtitle"
cmd "closedrawer"; cmd "drawer:4"
cap "P24-drawer-tools" "drawer > Tools"
cmd "closedrawer"; cmd "drawer:0"
cap "P25-drawer-play" "drawer > Play"
cmd "closedrawer"

echo "== portrait: dialogs =="
cmd "dialog:aspect"; sleep 0.3
cap "P06-aspect-dialog" "Display > Aspect Ratio: 12 ratios + footer"
cmd "closedialog"; cmd "aspect:R16_9"
cap "P07-aspect-16x9" "16:9 applied to the surface"
cmd "aspect:DEFAULT"
cmd "dialog:audio"; sleep 0.3
cap "P09-audio-track" "Audio > Audio Track"
cmd "closedialog"
cmd "dialog:subtitle"; sleep 0.3
cap "P10-subtitle-track" "Subtitle > Subtitle track"
cmd "closedialog"
cmd "dialog:subtitlepanel"; sleep 0.3
cap "P26-subtitle-panel" "Subtitle > Panel"
cmd "closedialog"
cmd "dialog:speed"; sleep 0.3
cap "P11-speed-dialog" "Play > Speed"
cmd "closedialog"
cmd "dialog:properties"; sleep 0.3
cap "P12-properties" "Tools > Properties"
cmd "closedialog"
cmd "dialog:queue"; sleep 0.3
cap "P13-queue" "Playlist queue"
cmd "closedialog"
cmd "dialog:sleeptimer"; sleep 0.3
cap "P27-sleep-timer" "Tools > Sleep Timer"
cmd "closedialog"
cmd "dialog:settings"; sleep 0.4
cap "P14-settings" "Tools > Settings, full screen"
cmd "closedialog"

echo "== portrait: lock =="
cmd "lock"
cap "P15-locked" "locked: chrome hidden, unlock chip only"
cmd "unlock"
cap "P16-unlocked" "unlocked: chrome back"

echo "== portrait: gesture feedback =="
cmd "hud:seek"
cap "P17-seek-hud" "horizontal drag: seek preview"
cmd "hud:clear"
cmd "hud:brightness"
cap "P18-brightness-hud" "left drag: brightness HUD, drawn on the right edge"
cmd "hud:clear"
cmd "hud:volume"
cap "P19-volume-hud" "right drag: volume HUD, drawn on the left edge"
cmd "hud:clear"
cmd "hold2x"
cap "P20-hold-speed" "long press: 2x chip"
cmd "release2x"

echo "== portrait: multitrack clip =="
cmd "open:1"; sleep 1.6; cmd "hold"
cmd "dialog:audio"; sleep 0.3
cap "P21-multitrack-audio" "MKV clip: two real audio tracks"
cmd "closedialog"
cmd "dialog:subtitle"; sleep 0.3
cap "P22-multitrack-subtitle" "MKV clip: embedded subtitle track"
cmd "closedialog"

echo "== portrait: zoom =="
cmd "open:0"; sleep 1.4; cmd "hold"
cmd "scale:1.8"
cap "P28-zoomed" "pinch zoom state (scale 1.8)"
cmd "zoom:FIT"

echo "== landscape =="
$ADB shell wm size 1920x1080; sleep 2.0
cmd "open:0"; sleep 1.6; cmd "hold"
cap "S01-landscape-chrome" "landscape: 48 dp toolbar, five toolbar actions"
cmd "hide"
cap "S02-landscape-hidden" "landscape: chrome hidden"
cmd "chrome"
cmd "drawer:root"; sleep 0.3
cap "S03-landscape-drawer" "landscape: drawer keeps 196 dp"
cmd "closedrawer"
cmd "dialog:aspect"; sleep 0.3
cap "S04-landscape-aspect" "landscape: aspect dialog"
cmd "closedialog"
cmd "dialog:speed"; sleep 0.3
cap "S05-landscape-speed" "landscape: speed sheet"
cmd "closedialog"
cmd "dialog:audio"; sleep 0.3
cap "S06-landscape-audio" "landscape: audio track dialog"
cmd "closedialog"
cmd "hud:seek"
cap "S07-landscape-seek" "landscape: seek preview"
cmd "hud:clear"
cmd "lock"
cap "S08-landscape-locked" "landscape: locked"

$ADB shell wm size 1080x1920; sleep 1.5
printf "\n== done ==\n"; column -t -s $'\t' "$MAN" | tail -34

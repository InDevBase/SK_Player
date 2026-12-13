#!/usr/bin/env bash
# Landscape toolbar and transport checks for the integrated preview player.
# Every tap targets the centre of a named accessibility node, so the test fails if the control is
# missing or has moved somewhere a user cannot reach.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p4
mkdir -p "$OUT"
: > "$OUT/land-toolbar.tsv"
pass=0; fail=0
ok(){ pass=$((pass+1)); printf 'PASS\t%s\t%s\n' "$1" "$2" >> "$OUT/land-toolbar.tsv"; echo "  PASS $1"; }
no(){ fail=$((fail+1)); printf 'FAIL\t%s\t%s\n' "$1" "$2" >> "$OUT/land-toolbar.tsv"; echo "  FAIL $1 ($2)"; }

ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
$A shell wm size 1920x1080 >/dev/null 2>&1
sleep 2.5
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $ACT --ei clip 1 >/dev/null 2>&1
sleep 4.5
pcmd hold 0.6
preport
echo "  state: $(pstate | grep -oE 'chrome=[a-z]*|drawer=[a-z]*' | tr '\n' ' ')"

for node in "More options" "Audio track" "Subtitle" "Decoder" "Playlist"; do
  pcmd hold 0.3
  if tap_node "$node" 1.0; then
    preport
    case "$node:$(pstate)" in
      "More options:"*drawer=true*)                 ok "land-$node" "drawer=true" ;;
      "Audio track:"*dialog=AudioTrack*)            ok "land-$node" "AudioTrack" ;;
      "Subtitle:"*dialog=SubtitleTrack*)            ok "land-$node" "SubtitleTrack" ;;
      "Decoder:"*dialog=Decoder*)                   ok "land-$node" "Decoder" ;;
      "Playlist:"*dialog=Queue*)                    ok "land-$node" "Queue" ;;
      *)                                            no "land-$node" "$(pstate | grep -oE 'dialog=[A-Za-z]*|drawer=[a-z]*')" ;;
    esac
    pcmd closedialog 0.4; pcmd closedrawer 0.4
  else
    no "land-$node" "node not in the accessibility tree"
  fi
done

echo "== transport =="
pcmd hold 0.3
preport
before=$(pfield playing)
for attempt in 1 2 3; do
  tap_node "Play" 0.9; preport
  now=$(pfield playing)
  [ "$now" != "$before" ] && break
done
[ "$now" != "$before" ] && ok land-play-pause "$before -> $now (attempt $attempt)" || no land-play-pause "playing stayed $now"

dur_before=$(pfield dur)
for attempt in 1 2 3; do
  tap_node "Next" 1.4; preport
  dur_after=$(pfield dur)
  [ "$dur_after" != "$dur_before" ] && break
done
[ "$dur_before" != "$dur_after" ] && ok land-next-advances "dur $dur_before -> $dur_after" || no land-next-advances "dur stayed $dur_after"

echo "== gestures on the surface =="
pcmd "seek:3000" 0.6
# double tap right third: +10 s
$A shell input swipe 1500 500 1500 500 60 >/dev/null 2>&1; sleep 0.12
$A shell input swipe 1500 500 1500 500 60 >/dev/null 2>&1; sleep 0.9
preport
pos=$(pfield pos)
[ "${pos:-0}" -gt 9000 ] && ok land-double-tap-forward "pos=$pos" || no land-double-tap-forward "pos=$pos"

echo "PASS $pass / $((pass+fail))"
printf 'summary\tPASS %d\tFAIL %d\n' $pass $fail >> "$OUT/land-toolbar.tsv"
[ "$fail" -eq 0 ]

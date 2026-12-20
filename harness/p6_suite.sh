#!/usr/bin/env bash
# Preview.6 feature-completion and audit-correction suite for the integrated 4.2 player.
#
# Every check drives the app like a user (system picker, permission dialog, library, transport,
# notification shade, launcher/background) and reads the app's own SKSTATE report or the real
# Android UI tree. Results: research/4.2-evidence/p6/suite.tsv
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/p6
mkdir -p "$OUT"
TSV="$OUT/suite.tsv"
: > "$TSV"
ACT=$PKG/com.skplayer.app.ui.player4.Player4Activity
MAIN=$PKG/com.skplayer.app.MainActivity
pass=0; fail=0
ok(){ pass=$((pass+1)); printf 'PASS\t%s\t%s\n' "$1" "$2" >> "$TSV"; echo "  PASS $1 ($2)"; }
no(){ fail=$((fail+1)); printf 'FAIL\t%s\t%s\n' "$1" "$2" >> "$TSV"; echo "  FAIL $1 ($2)"; }
cmd(){ $A shell am broadcast -a $PKG.DEBUG --es cmd "$1" >/dev/null 2>&1; sleep "${2:-0.5}"; }
# Ask the player for its SKSTATE and wait until the log line really exists. The broadcast/report
# round-trip on this container occasionally lands later than a fixed 0.7 s sleep (seen as empty
# fields in a launch, not as a changed state), so poll up to four times instead of reading an
# empty buffer.
report(){ for _ in 1 2 3 4; do $A logcat -c; cmd report 0.8; [ -n "$(pfield livePos)" ] && return 0; sleep 0.5; done; return 0; }
report_bg(){ for _ in 1 2 3 4; do $A logcat -c; cmd report 1.3; [ -n "$(pfield livePos)" ] && return 0; sleep 0.6; done; return 0; }
field(){ pfield "$1"; }
uitap(){ $A shell input tap "$1" "$2"; sleep "${3:-1.0}"; }

# Dump the UI and find the centre of the first node matching text or content-desc.
find_node(){
  python3 - "$1" "$2" <<'PY'
import re, subprocess, sys, xml.etree.ElementTree as ET
want, attr = sys.argv[1], sys.argv[2]
A=['adb','-s','localhost:5555']
subprocess.run(A+['shell','uiautomator','dump','/sdcard/s.xml'],capture_output=True)
subprocess.run(A+['pull','/sdcard/s.xml','/tmp/s.xml'],capture_output=True)
try:
    root=ET.parse('/tmp/s.xml').getroot()
except Exception:
    sys.exit(1)
for n in root.iter():
    if n.attrib.get(attr)==want:
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.attrib.get('bounds',''))
        if m:
            x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
sys.exit(1)
PY
}
tap_node_text(){ # text/desc value using content-desc
  local c; c=$(find_node "$1" content-desc) || return 1
  set -- $c; $A shell input swipe "$1" "$2" "$1" "$2" 80; sleep 1.0; return 0
}
tap_exact(){ # exact node text
  local c; c=$(find_node "$1" text) || return 1
  set -- $c; $A shell input tap "$1" "$2"; sleep 1.0; return 0
}
ui_has_text(){ $A shell uiautomator dump /sdcard/s.xml >/dev/null 2>&1; $A pull /sdcard/s.xml /tmp/s.xml >/dev/null 2>&1; python3 - "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
try: root=ET.parse('/tmp/s.xml').getroot()
except Exception: sys.exit(1)
sys.exit(0 if any(n.attrib.get('text')==sys.argv[1] for n in root.iter()) else 1)
PY
}
resumed(){ $A shell dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity; }
resumed_is_player(){ resumed | grep -q "player4.Player4Activity"; }

wait_state(){ # field expected timeout_tenths
  local f="$1" want="$2" n="${3:-30}" i=0
  while [ $i -lt "$n" ]; do report; [ "$(field "$f")" = "$want" ] && return 0; sleep 0.4; i=$((i+1)); done
  return 1
}

$A shell cmd statusbar collapse >/dev/null 2>&1 || true

echo "== 1. system file picker routes to the 4.2 player =="
$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; sleep 1.5
$A shell pm clear $PKG >/dev/null 2>&1; sleep 1
$A shell pm revoke $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 3.5
if ui_has_text "Storage access"; then
  if tap_exact "Choose video"; then
    sleep 2.5
    if python3 pick_doc.py Movies long_60s.mp4 >/tmp/pick.out 2>&1; then
      sleep 4
      report
      clip=$(field clip); playing=$(field playing); q=$(field q)
      if resumed_is_player && [ "$playing" = "true" ] && echo "$clip" | grep -q "^content://"; then
        ok "picker-opens-player4" "clip=$clip q=$q"
      else
        no "picker-opens-player4" "resumed=$(resumed | cut -c1-60) playing=$playing clip=$clip"
      fi
    else
      no "picker-opens-player4" "picker helper: $(cat /tmp/pick.out)"
    fi
  else
    no "picker-opens-player4" "Choose video button not found"
  fi
else
  no "picker-opens-player4" "fresh-install PermissionScreen not shown"
fi

echo "== 2. external content:// with grant, no storage permission (G19-02) =="
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -a android.intent.action.VIEW -d "content://media/external/video/media/54" -t "video/*" \
  --grant-read-uri-permission -n $MAIN >/dev/null 2>&1
# A cold Activity launch on this container can take longer than 4 s; poll instead of a single sample.
ext_ok=0
for _ in 1 2 3 4 5 6 7 8 9 10; do
  sleep 1; report
  if resumed_is_player && [ "$(field playing)" = "true" ] && [ "$(field dur)" = "12000" ]; then ext_ok=1; break; fi
done
if [ "$ext_ok" = "1" ]; then
  ok "external-grant-plays-without-permission" "clip=$(field clip) dur=$(field dur)"
else
  no "external-grant-plays-without-permission" "resumed=$(resumed | cut -c1-50) state=$(pstate | grep -oE 'playing=[a-z]+|dur=[0-9]+|err=[^ ]+')"
fi

echo "== 3. pending external survives recreation, then opens (G19-03) =="
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -a android.intent.action.VIEW -d "file:///sdcard/Movies/long_60s.mp4" -t "video/*" \
  -n $MAIN >/dev/null 2>&1
sleep 3
if ! ui_has_text "Storage access"; then
  no "pending-external-survives-recreation" "permission screen not shown for ungranted file URI"
else
  if tap_exact "Grant access"; then
    sleep 2
    # Force an Activity recreation while the system permission dialog is up (density is not in
    # configChanges, so MainActivity goes through onSaveInstanceState/onCreate).
    $A shell wm density 480 >/dev/null 2>&1; sleep 2.5
    allow=$(find_node "ALLOW" text || true)
    if [ -n "$allow" ]; then
      set -- $allow; $A shell input tap "$1" "$2"; sleep 4
      report
      clip=$(field clip)
      if resumed_is_player && [ "$(field playing)" = "true" ] && [ "$clip" = "file:///sdcard/Movies/long_60s.mp4" ]; then
        ok "pending-external-survives-recreation" "clip=$clip after density recreation"
      else
        no "pending-external-survives-recreation" "resumed=$(resumed | cut -c1-50) clip=$clip playing=$(field playing)"
      fi
    else
      no "pending-external-survives-recreation" "ALLOW button not found after recreation"
    fi
    $A shell wm density reset >/dev/null 2>&1; sleep 2
  else
    no "pending-external-survives-recreation" "Grant access button not found"
  fi
fi
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true

echo "== 4. stored session restores into the 4.2 player (G19-01) =="
$A shell am force-stop $PKG; sleep 0.6
python3 - <<'PY' > /tmp/session.xml
import base64
def e(s): return base64.urlsafe_b64encode(s.encode()).decode().rstrip('=')
lines=["SKPS2","0","12000","1","1.0","-","-","2",
 f"53\t{e('long_60s.mp4')}\t{e('content://media/external/video/media/53')}",
 f"54\t{e('real_vp9.webm')}\t{e('content://media/external/video/media/54')}"]
body="\n".join(lines)+"\n"
print('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>')
print('<map>')
print(f'    <string name="session_v2">{body.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")}</string>')
print('</map>')
PY
$A push /tmp/session.xml /data/local/tmp/session.xml >/dev/null 2>&1
$A shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/session.xml shared_prefs/sk_session.xml && chmod 660 shared_prefs/sk_session.xml'"
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 5; report
live=$(field livePos); clip=$(field clip); q=$(field q)
if resumed_is_player && [ "$q" = "0/2" ] && [ "$clip" = "content://media/external/video/media/53" ] && [ "${live:-0}" -ge 11000 ]; then
  ok "stored-session-opens-player4" "q=$q livePos=$live clip=$clip"
else
  no "stored-session-opens-player4" "resumed=$(resumed | cut -c1-50) q=$q livePos=$live clip=$clip"
fi
$A shell "run-as $PKG rm -f shared_prefs/sk_session.xml" 2>/dev/null || true

echo "== 5. settings refresh keeps the sheet open and updates the row (G20-04) =="
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
sleep 4; cmd "dialog:settings" 1.2; report
before_resume=$($A shell "run-as $PKG cat shared_prefs/sk_player_p4.xml 2>/dev/null" | grep -oE 'name="resume" value="[a-z]+"' | grep -oE '[a-z]+"$' | tr -d '"')
found_row=""
for i in 1 2 3 4 5; do
  c=$(find_node "Resume where I stopped" text || true)
  if [ -n "$c" ]; then found_row="$c"; break; fi
  $A shell input swipe 540 1500 540 700 300; sleep 0.8
done
if [ -n "$found_row" ]; then
  set -- $found_row; $A shell input tap "$1" "$2"; sleep 1.2
  after_resume=$($A shell "run-as $PKG cat shared_prefs/sk_player_p4.xml 2>/dev/null" | grep -oE 'name="resume" value="[a-z]+"' | grep -oE '[a-z]+"$' | tr -d '"')
  report
  dialog_now=$(field dialog)
  # row should now render the new value
  if ui_has_text "Resume where I stopped"; then row_ok=1; else row_ok=0; fi
  if [ "$dialog_now" = "Settings" ] && [ "$before_resume" != "$after_resume" ] && [ "$row_ok" = "1" ]; then
    ok "settings-refresh-stays-open" "dialog=$dialog_now resume $before_resume->$after_resume"
  else
    no "settings-refresh-stays-open" "dialog=$dialog_now resume $before_resume->$after_resume row=$row_ok"
  fi
  # restore the original preference
  c=$(find_node "Resume where I stopped" text || true)
  if [ -n "$c" ]; then set -- $c; $A shell input tap "$1" "$2"; sleep 0.8; fi
else
  no "settings-refresh-stays-open" "Resume row not found in Settings"
fi
cmd closedialog 0.5

echo "== 5b. every dialog opens without a nested-scroll crash =="
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
sleep 4
pid_before=$($A shell pidof $PKG 2>/dev/null | tr -d '\r' | awk '{print $1}')
dlg_fail=0; dlg_detail=""
for pair in soundboost:SoundBoost equalizer:Equalizer substyle:SubtitleStyle videoinfo:VideoInfo subtitlepanel:SubtitlePanel aspect:AspectRatio zoom:VideoZoom speed:Speed subsync:SubtitleSync avsync:AvSync abrepeat:AbRepeat rename:Rename audio:AudioTrack subtitle:SubtitleTrack decoder:Decoder properties:Properties queue:Queue sleeptimer:SleepTimer settings:Settings; do
  key=${pair%%:*}; want=${pair##*:}
  got=""
  for _ in 1 2 3; do
    cmd "dialog:$key" 0.7; report
    got=$(field dialog)
    [ "$got" = "$want" ] && break
    sleep 0.4
  done
  cmd closedialog 0.4
  if [ "$got" != "$want" ]; then dlg_fail=$((dlg_fail+1)); dlg_detail="$dlg_detail $key:$got!=$want"; fi
done
pid_after=$($A shell pidof $PKG 2>/dev/null | tr -d '\r' | awk '{print $1}')
# opening Sound Boost used to kill the process with
# "Vertically scrollable component was measured with an infinity maximum height constraints"
if [ "$dlg_fail" = "0" ] && [ -n "$pid_before" ] && [ "$pid_before" = "$pid_after" ]; then
  ok "dialog-sweep-19-no-crash" "all 19 dialogs opened; pid unchanged ($pid_after)"
else
  no "dialog-sweep-19-no-crash" "mismatches=$dlg_fail pid $pid_before->$pid_after$dlg_detail"
fi
$A shell am force-stop $PKG; sleep 0.5

echo "== 6. library metadata reaches the properties sheet (G20-09) =="
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 4
# portrait library: Movies row second (y~530), first video row at y~350
$A shell input swipe 300 530 300 530 80; sleep 2.5
$A shell input swipe 500 350 500 350 80; sleep 4
report
if resumed_is_player && [ "$(field playing)" = "true" ]; then
  cmd "dialog:properties" 1.0
  $A shell uiautomator dump /sdcard/props.xml >/dev/null 2>&1; $A pull /sdcard/props.xml /tmp/props.xml >/dev/null 2>&1
  details=$(python3 - <<'PY'
import xml.etree.ElementTree as ET
texts=[n.attrib.get('text') for n in ET.parse('/tmp/props.xml').getroot().iter() if n.attrib.get('text')]
try:
    i=texts.index('Details'); print(texts[i+1] if i+1<len(texts) else '')
except ValueError: print('')
PY
)
  if echo "$details" | grep -q "x" && ! echo "$details" | grep -q "not provided"; then
    ok "library-metadata-properties" "Details=$details clip=$(field clip)"
  else
    no "library-metadata-properties" "Details=$details clip=$(field clip)"
  fi
  cmd closedialog 0.4
else
  no "library-metadata-properties" "library tap did not open player; resumed=$(resumed | cut -c1-50)"
fi

echo "== 7. deleting a non-current item leaves playback running (G20-05) =="
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $ACT --esa uris "content://media/external/video/media/48,content://media/external/video/media/49,content://media/external/video/media/53" \
  --esa titles "p6a.mp4,p6b.mkv,p6c.mp4" --ei index 0 >/dev/null 2>&1
sleep 4
cmd "seek:4000" 0.8; report
live_before=$(field livePos); clip_before=$(field clip); q_before=$(field q)
cmd "afterdelete:2" 0.6; sleep 1.6; report
clip_after=$(field clip); q_after=$(field q); live_after=$(field livePos); playing_after=$(field playing)
sleep 1.4; report
live_later=$(field livePos)
q_before_count=$(echo "$q_before" | sed 's#.*/##')
if [ "$clip_after" = "$clip_before" ] && [ "$playing_after" = "true" ] && [ "${live_after:-0}" -gt "${live_before:-0}" ] \
   && [ "${live_later:-0}" -gt "${live_after:-0}" ] && [ "$q_after" != "$q_before" ]; then
  ok "delete-non-current-keeps-playing" "clip unchanged livePos $live_before->$live_after->$live_later q $q_before->$q_after"
else
  no "delete-non-current-keeps-playing" "clip $clip_before->$clip_after playing=$playing_after livePos $live_before->$live_after->$live_later q $q_before->$q_after"
fi
cmd "afterdelete:0" 0.8; sleep 1.0; report
if [ "$(field clip)" = "content://media/external/video/media/49" ] && [ "$(field playing)" = "true" ]; then
  ok "delete-current-advances" "clip=$(field clip) q=$(field q)"
else
  no "delete-current-advances" "clip=$(field clip) q=$(field q) playing=$(field playing)"
fi

echo "== 8. process-scoped sleep timer pauses background audio =="
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
sleep 4; cmd "bg:on" 5; report
if [ "$(field owner)" != "process" ] || [ "$(field playing)" != "true" ]; then
  no "sleep-timer-background" "background audio did not start (owner=$(field owner) playing=$(field playing))"
else
  # Start near the beginning and use a 10 s timer so the pre-fire and post-fire samples cannot
  # race the deadline through adb round-trip time.
  cmd "seek:2000" 0.6; report
  cmd "sleepsec:10" 0.5; report
  remain_armed=$(field sleepRemainMs)
  $A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2.5; report_bg
  live0=$(field livePos); remain0=$(field sleepRemainMs); play0=$(field playing)
  sleep 9; report_bg
  play1=$(field playing); live1=$(field livePos); remain1=$(field sleepRemainMs)
  sleep 2; report_bg
  live2=$(field livePos)
  notif=$($A shell dumpsys notification --noredact 2>/dev/null | grep -c "android.text=String (Paused)")
  if [ "${remain_armed:-0}" -gt 0 ] && [ "$play0" = "true" ] && [ "$play1" = "false" ] && [ "${remain1:-1}" = "0" ] \
     && [ -n "$live0" ] && [ "$live1" = "$live2" ] && [ "${notif:-0}" -ge 1 ]; then
    ok "sleep-timer-background" "paused in background; livePos $live0->$live1 (stable $live2), notification Paused"
  else
    no "sleep-timer-background" "armed=$remain_armed play $play0->$play1 remain=$remain1 live $live0->$live1->$live2 notifPaused=$notif"
  fi
fi

echo "== 9. notification actions via the real shade (pause/play/next/prev/stop) =="
$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $ACT --esa uris "content://media/external/video/media/53,content://media/external/video/media/27,content://media/external/video/media/54" \
  --esa titles "p6a.mp4,p6b.mkv,p6c.webm" --ei index 0 >/dev/null 2>&1
sleep 4; cmd "bg:on" 5; report
cmd "seek:2000" 0.6; report
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1.5
open_shade(){ $A shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 1.3; }
act(){ local c; c=$(find_node "$1" content-desc || true); if [ -z "$c" ]; then echo "missing"; return 1; fi; set -- $c; $A shell input swipe "$1" "$2" "$1" "$2" 80 >/dev/null 2>&1; sleep 1.3; return 0; }
actions_ok=1; detail=""
open_shade
if act "Pause"; then report_bg; detail="pause=$(field playing)"; [ "$(field playing)" = "false" ] || actions_ok=0; else actions_ok=0; detail="pause missing"; fi
open_shade
if act "Play"; then report_bg; detail="$detail play=$(field playing)"; [ "$(field playing)" = "true" ] || actions_ok=0; else actions_ok=0; detail="$detail play missing"; fi
report_bg
q_prev=$(field q); detail="$detail q0=$q_prev"
open_shade
if act "Next"; then sleep 0.4; report_bg; detail="$detail next=$(field q)"; [ "$(field q)" != "$q_prev" ] || actions_ok=0; else actions_ok=0; detail="$detail next missing"; fi
open_shade
if act "Previous"; then sleep 0.4; report_bg; detail="$detail prev=$(field q)"; [ "$(field q)" = "$q_prev" ] || actions_ok=0; else actions_ok=0; detail="$detail prev missing"; fi
open_shade
if act "Stop"; then sleep 0.8; report_bg; detail="$detail stop playing=$(field playing) notif=$($A shell dumpsys notification --noredact 2>/dev/null | grep -c 'id=4201') svc=$($A shell dumpsys activity services $PKG 2>/dev/null | grep "ServiceRecord" | grep -v "Destroy" | grep -c Player4NotificationService)"; [ "$(field playing)" = "false" ] || actions_ok=0; else actions_ok=0; detail="$detail stop missing"; fi
if [ "$actions_ok" = "1" ]; then
  ok "notification-actions" "$detail"
else
  no "notification-actions" "$detail"
fi

echo "== 10. notification body reopens the player on the playing item (G17-02) =="
$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -n $ACT --esa uris "content://media/external/video/media/53,content://media/external/video/media/27,content://media/external/video/media/54" \
  --esa titles "p6a.mp4,p6b.mkv,p6c.webm" --ei index 0 >/dev/null 2>&1
sleep 4; cmd "bg:on" 5
cmd "seek:2000" 0.6; report
cmd "next" 1.0; report_bg
q_before=$(field q)
$A shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1.5
open_shade
title_pos=$(python3 - <<'PY'
import re, subprocess, sys, xml.etree.ElementTree as ET
A=['adb','-s','localhost:5555']
subprocess.run(A+['shell','uiautomator','dump','/sdcard/n.xml'],capture_output=True)
subprocess.run(A+['pull','/sdcard/n.xml','/tmp/n.xml'],capture_output=True)
try: root=ET.parse('/tmp/n.xml').getroot()
except Exception: sys.exit(0)
for n in root.iter():
    a=n.attrib
    if a.get('package')=='com.android.systemui' and a.get('text') and a.get('text') in ('p6a.mp4','p6b.mkv','p6c.webm','long_60s.mp4'):
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', a.get('bounds',''))
        if m:
            x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
)
if [ -n "$title_pos" ]; then
  set -- $title_pos; $A shell input swipe "$1" "$2" "$1" "$2" 80; sleep 3
  report
  if resumed_is_player && [ "$(field q)" = "$q_before" ]; then
    ok "notif-body-adopts-playing-item" "q stayed $q_before"
  else
    no "notif-body-adopts-playing-item" "resumed=$(resumed | cut -c1-50) q_before=$q_before q_now=$(field q)"
  fi
else
  no "notif-body-adopts-playing-item" "notification title not found in shade"
fi
$A shell cmd statusbar collapse >/dev/null 2>&1 || true

# Leave background audio on purposefully for the next two checks (reset at the end).
echo "== 11. background audio: explicit opens play, one notification, no legacy session (E6-05) =="
$A shell am force-stop $PKG; sleep 0.6
$A shell \"run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'\" 2>/dev/null || true
$A shell am start -n $ACT --es uri "content://media/external/video/media/48" --es title "a.mp4" >/dev/null 2>&1
sleep 4; cmd "bg:on" 5; report
$A shell am force-stop $PKG; sleep 0.8
$A shell am start -a android.intent.action.VIEW -d "content://media/external/video/media/54" -t "video/*" -n $MAIN >/dev/null 2>&1
sleep 5; report
view_playing=$(field playing); view_pos=$(field livePos)
notif_ids=$($A shell dumpsys notification --noredact 2>/dev/null | grep -E 'NotificationRecord.*skplayer.app.preview' | grep -oE 'id=[0-9]+' | sort -u | tr '\n' ' ')
legacy_svc=$($A shell dumpsys activity services $PKG 2>/dev/null | grep "ServiceRecord" | grep -v "Destroy" | grep -c "com.skplayer.app.service.PlaybackService")
if [ "$view_playing" = "true" ] && [ "${view_pos:-0}" -gt 0 ] && [ "$notif_ids" = "id=4201 " ] \
   && [ "$legacy_svc" = "0" ]; then
  ok "bg-external-view-plays-single-notification" "playing=true livePos=$view_pos notifs=$notif_ids legacyService=0"
else
  no "bg-external-view-plays-single-notification" "playing=$view_playing livePos=$view_pos notifs=$notif_ids legacy=$legacy_svc"
fi

# Library tap in background-audio mode must also play and keep a single notification.
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $MAIN >/dev/null 2>&1; sleep 4
$A shell input swipe 300 530 300 530 80; sleep 2.2
$A shell input swipe 500 350 500 350 80; sleep 4; report
lib_playing=$(field playing); lib_pos=$(field livePos); lib_q=$(field q)
lib_notifs=$($A shell dumpsys notification --noredact 2>/dev/null | grep -E 'NotificationRecord.*skplayer.app.preview' | grep -oE 'id=[0-9]+' | sort -u | tr '\n' ' ')
if [ "$lib_playing" = "true" ] && [ "${lib_pos:-0}" -gt 0 ] && [ "$lib_notifs" = "id=4201 " ]; then
  ok "bg-library-tap-plays-single-notification" "playing=true q=$lib_q notifs=$lib_notifs"
else
  no "bg-library-tap-plays-single-notification" "playing=$lib_playing livePos=$lib_pos q=$lib_q notifs=$lib_notifs"
fi

# Back to the library while playing: the 4.2 player finishes, the process engine keeps going
# and there is still exactly one notification (no legacy PlaybackService binding).
$A shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
resumed_txt=$(resumed | cut -c1-120)
back_notifs=$($A shell dumpsys notification --noredact 2>/dev/null | grep -E 'NotificationRecord.*skplayer.app.preview' | grep -oE 'id=[0-9]+' | sort -u | tr '\n' ' ')
back_svc=$($A shell dumpsys activity services $PKG 2>/dev/null | grep "ServiceRecord" | grep -v "Destroy" | grep -c "com.skplayer.app.service.PlaybackService")
if echo "$resumed_txt" | grep -q "MainActivity" && [ "$back_notifs" = "id=4201 " ] && [ "$back_svc" = "0" ]; then
  ok "bg-back-to-library-keeps-single-notification" "resumed=MainActivity notifs=$back_notifs legacy=0"
else
  no "bg-back-to-library-keeps-single-notification" "resumed=$resumed_txt notifs=$back_notifs legacy=$back_svc"
fi

# ---- 12. sleep timer still fires after the player screen is gone (fallback path) ----
echo "== 12. sleep timer after leaving the player to the library =="
$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell am force-stop $PKG; sleep 0.6
$A shell am start -n $ACT --es uri "content://media/external/video/media/53" --es title "long_60s.mp4" >/dev/null 2>&1
sleep 4; cmd "bg:on" 5; report
cmd "seek:2000" 0.6; report
cmd "sleepsec:7" 0.5
$A shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
sleep 8
paused_count=$($A shell dumpsys notification --noredact 2>/dev/null | grep -c "android.text=String (Paused)")
notif_exists=$($A shell dumpsys notification --noredact 2>/dev/null | grep -c "id=4201")
crashes=$($A logcat -d -t 300 2>/dev/null | grep -cE "FATAL EXCEPTION|ANR in com.skplayer.app.preview")
if [ "${paused_count:-0}" -ge 1 ] && [ "${notif_exists:-0}" -ge 1 ] && [ "${crashes:-1}" = "0" ]; then
  ok "sleep-timer-after-screen-exit" "notification shows Paused after user left the player; crashes=0"
else
  no "sleep-timer-after-screen-exit" "paused=$paused_count notif=$notif_exists crashes=$crashes"
fi

# cleanup: leave background audio off and the app stopped
$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell am force-stop $PKG; sleep 0.6
$A shell \"run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'\" 2>/dev/null || true

echo
echo "PASS $pass / $((pass+fail))"
echo "results: $TSV"
[ "$fail" -eq 0 ]

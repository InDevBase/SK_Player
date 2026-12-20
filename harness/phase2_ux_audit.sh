#!/usr/bin/env bash
# Phase 2 — RC1 Home/Library UI/UX audit capture (read-only with respect to the app design).
# Drives the real preview/RC1 build on the existing Android 11 emulator, captures every Home and
# Library surface plus touch-target / tree measurements. Does NOT change app code or design.
set -u
cd "$(dirname "$0")"
. ./ui_tap.sh
OUT=/home/ubuntu/SK-4.2/research/4.2-evidence/phase2/library
rm -rf "$OUT/screens" "$OUT/trees"; mkdir -p "$OUT/screens" "$OUT/trees"
PKG=com.skplayer.app.preview
ACT=$PKG/com.skplayer.app.MainActivity
shot(){ $A exec-out screencap -p > "$OUT/screens/$1.png"; echo "  shot $1"; }
dump(){ $A shell uiautomator dump /sdcard/p2.xml >/dev/null 2>&1; $A pull /sdcard/p2.xml "$OUT/trees/$1.xml" >/dev/null 2>&1; }
ui_find(){ # attr value -> prints "x y" from a fresh dump
  $A shell uiautomator dump /sdcard/p2.xml >/dev/null 2>&1; $A pull /sdcard/p2.xml /tmp/p2.xml >/dev/null 2>&1
  python3 - "$1" "$2" <<'PY'
import re,sys,xml.etree.ElementTree as ET
attr,val=sys.argv[1],sys.argv[2]
try: root=ET.parse('/tmp/p2.xml').getroot()
except Exception: sys.exit(1)
for n in root.iter():
    if n.attrib.get(attr)==val:
        m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.attrib.get('bounds',''))
        if m:
            x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
sys.exit(1)
PY
}
ui_has(){ $A shell uiautomator dump /sdcard/p2.xml >/dev/null 2>&1; $A pull /sdcard/p2.xml /tmp/p2.xml >/dev/null 2>&1; grep -q "$1" /tmp/p2.xml; }
tap_text(){ local c; c=$(ui_find text "$1") || return 1; set -- $c; $A shell input tap "$1" "$2"; sleep "${3:-1.0}"; }
tap_desc(){ local c; c=$(ui_find content-desc "$1") || return 1; set -- $c; $A shell input swipe "$1" "$2" "$1" "$2" 80; sleep "${3:-1.0}"; }
tap_row_text(){ local c; c=$(ui_find text "$1") || return 1; set -- $c; $A shell input swipe "$1" "$2" "$1" "$2" 80; sleep "${3:-1.0}"; }
home(){ $A shell am force-stop $PKG; sleep 0.7; $A shell am start -n $ACT >/dev/null 2>&1; sleep 3.5; }
scroll_until(){ # text [swipes]
  local i=0; while [ $i -lt "${2:-6}" ]; do ui_find text "$1" >/dev/null 2>&1 && return 0; $A shell input swipe 540 1500 540 600 300; sleep 0.5; i=$((i+1)); done; ui_find text "$1" >/dev/null 2>&1
}

$A shell cmd statusbar collapse >/dev/null 2>&1 || true
$A shell wm size reset >/dev/null 2>&1; $A shell settings put system user_rotation 0; $A shell settings put system font_scale 1.0; sleep 1.2
$A shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE 2>/dev/null || true
$A shell "run-as $PKG sh -c 'rm -f shared_prefs/sk_player_background.xml'" 2>/dev/null || true
home

echo "== home states =="
shot 01-home-portrait; dump 01-home-portrait
tap_desc "Sort videos" 1.0
shot 05-sort-menu; dump 05-sort-menu
$A shell input keyevent KEYCODE_BACK; sleep 0.8
tap_desc "Search videos" 1.0
shot 06-search-open; dump 06-search-open
$A shell input text "long"; sleep 1.2
shot 07-search-results; dump 07-search-results
$A shell input text "zzzz"; sleep 1.2
shot 08-search-no-results; dump 08-search-no-results
# clear query and close search explicitly
tap_desc "Clear search" 0.7 || $A shell input keyevent KEYCODE_DEL
tap_desc "Close search" 0.9 || $A shell input keyevent KEYCODE_BACK

echo "== network stream =="
tap_desc "Network stream" 1.6
shot 14-network-screen; dump 14-network-screen
home

echo "== folder + video states =="
tap_row_text "Movies" 2.0
shot 02-folder-portrait; dump 02-folder-portrait
tap_desc "Video options" 1.0
shot 03-video-options; dump 03-video-options
$A shell input keyevent KEYCODE_BACK; sleep 0.8
tap_desc "Video options" 1.0
tap_text "Video details" 1.3
shot 04-video-details; dump 04-video-details
tap_text "Close" 0.9
home

echo "== settings sheet =="
tap_desc "Settings" 1.5
shot 09-settings-sheet; dump 09-settings-sheet
if scroll_until "Clear playback history" 3; then
  tap_text "Clear playback history" 1.2
  shot 12-confirm-clear-history; dump 12-confirm-clear-history
  tap_text "Cancel" 0.9
fi
if scroll_until "Privacy, terms & licences" 5; then
  tap_text "Privacy, terms & licences" 1.5
  shot 13-about-legal; dump 13-about-legal
  $A shell input keyevent KEYCODE_BACK; sleep 1.0
fi
$A shell input keyevent KEYCODE_BACK; sleep 1.0
home

echo "== hide folder + hidden section =="
c=$(ui_find text "Folder") || true
if [ -n "$c" ]; then set -- $c; $A shell input swipe "$1" "$2" "$1" "$2" 900; sleep 0.8; fi
shot 10-folder-hidden-snackbar; dump 10-folder-hidden-snackbar
tap_desc "Settings" 1.4
scroll_until "Hidden folders" 3 || true
shot 11-settings-hidden-folder; dump 11-settings-hidden-folder
if ui_has "Unhide all folders"; then tap_text "Unhide all folders" 1.0; fi
$A shell input keyevent KEYCODE_BACK; sleep 0.9

echo "== resume state =="
home
tap_row_text "Movies" 1.8
# play long_60s for ~6 s then leave (player Back returns to the library)
if tap_row_text "long_60s.mp4" 3.0; then sleep 5; fi
$A shell input keyevent KEYCODE_BACK; sleep 3.0
shot 15-home-continue-watching; dump 15-home-continue-watching
tap_row_text "Movies" 1.8
shot 16-folder-progress; dump 16-folder-progress

echo "== font scale 1.3 =="
$A shell settings put system font_scale 1.3; sleep 1.2
home
shot 17-home-fontscale-130; dump 17-home-fontscale-130
$A shell settings put system font_scale 1.0; sleep 1.0

echo "== screenshot list =="
ls "$OUT/screens"

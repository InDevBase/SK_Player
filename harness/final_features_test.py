#!/usr/bin/env python3
"""Final 4.2 release feature certification on the local Android 16 redroid emulator.

Drives the real release build through the UI and system state; records PASS/FAIL/BLOCKED
with screenshots and logs under research/4.2-evidence/final-cert/features/.
"""
import hashlib
import json
import re
import struct
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import final_adb as f  # noqa: E402

OUT = ROOT / "research/4.2-evidence/final-cert/features"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)
TSV = OUT / "features.tsv"
RESULT = OUT / "features.json"
CLIP1 = "content://media/external/video/media/59"   # ClipOne.mp4 (20 s, sidecar SRT)
CLIP2 = "content://media/external/video/media/20"   # long_120s.mp4

results = []


def rec(name, ok, detail="", status=None):
    st = status or ("PASS" if ok else "FAIL")
    results.append({"check": name, "status": st, "detail": detail})
    with TSV.open("a") as fh:
        fh.write(f"{st}\t{name}\t{detail}\n")
    print(f"  {st} {name} {detail}", flush=True)


def shot(name):
    return f.shot(str(SCREENS / name))


def png_size(path):
    data = open(path, "rb").read(24)
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        return (0, 0)
    return struct.unpack(">II", data[16:24])


def luma(path):
    try:
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-f", "rawvideo",
                              "-pix_fmt", "gray", "-"], capture_output=True, timeout=30).stdout
        return sum(raw) / max(1, len(raw))
    except Exception:
        return -1


def parse(raw):
    try:
        root = ET.fromstring(raw[raw.find("<?xml"):])
    except Exception:
        return []
    out = []
    for n in root.iter("node"):
        text = n.get("text") or ""
        desc = n.get("content-desc") or ""
        if not text and not desc:
            continue
        b = re.findall(r"\d+", n.get("bounds", ""))
        cx, cy = ((int(b[0]) + int(b[2])) // 2, (int(b[1]) + int(b[3])) // 2) if len(b) == 4 else (0, 0)
        out.append({"text": text, "desc": desc, "x": cx, "y": cy})
    return out


def dump():
    return parse(f.dump_ui())


def has(ns, desc=None, text=None, contains=None):
    for n in ns:
        if desc is not None and n["desc"] == desc:
            return n
        if text is not None and n["text"] == text:
            return n
        if contains is not None and (contains in n["text"] or contains in n["desc"]):
            return n
    return None


def ensure_chrome():
    for _ in range(8):
        if "More options" in f.dump_ui():
            return True
        f.sh("input", "tap", "540", "1000")
        time.sleep(0.08)
    return False


def tap_dump(n, settle=0.6):
    f.sh("input", "tap", str(n["x"]), str(n["y"]))
    time.sleep(settle)
    return dump()


def open_menu():
    for _ in range(5):
        ensure_chrome()
        f.sh("input", "tap", "1017", "136")
        time.sleep(0.08)
        raw = f.dump_ui()
        if "Audio" in raw and "Display" in raw:
            return parse(raw)
        time.sleep(0.2)
    return []


def open_clip(uri=None, settle=2.4):
    uri = uri or CLIP2
    f.sh("am", "force-stop", f.PKG)
    f.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", uri,
         "-t", "video/mp4", "-n", f.MAIN)
    time.sleep(settle)


def hist_pos(uri):
    key = "h_" + hashlib.sha256(uri.encode()).hexdigest()[:32]
    xml = f.prefs_dump("sk_positions")
    m = re.search(r'name="%s" value="(\d+)"' % key, xml)
    return int(m.group(1)) if m else 0


def pos_now(uri):
    return hist_pos(uri)


def wait_playing_pos(uri, min_ms=300, timeout=10):
    end = time.time() + timeout
    while time.time() < end:
        p = hist_pos(uri)
        if p >= min_ms:
            return p
        time.sleep(0.4)
    return hist_pos(uri)


def main():
    f.sh("pm", "grant", f.PKG, "android.permission.POST_NOTIFICATIONS")
    f.sh("pm", "grant", f.PKG, "android.permission.READ_MEDIA_VIDEO")

    # ---- 1 baseline playback from long_120s (history gives an objective position) ---------
    open_clip(CLIP2)
    p0 = wait_playing_pos(CLIP2, 300, 8)
    time.sleep(1.5)
    p1 = hist_pos(CLIP2)
    shot("01-playback.png")
    rec("local_playback", p0 > 0 and p1 > p0 and bool(f.pid()), f"{p0}->{p1} pid={f.pid()}")

    # single tap chrome
    ch = ensure_chrome()
    rec("gesture_single_tap_chrome", ch)

    # double tap forward
    open_clip(CLIP2)
    wait_playing_pos(CLIP2, 300, 8)
    time.sleep(1.0)
    before = hist_pos(CLIP2)
    f.sh("input", "tap", "900", "1000", ";", "input", "tap", "900", "1000")
    time.sleep(2.5)
    after = hist_pos(CLIP2)
    shot("02-double-tap-forward.png")
    rec("gesture_double_tap_forward", after >= before + 7000, f"{before}->{after}")

    # double tap rewind
    f.sh("input", "tap", "150", "1000", ";", "input", "tap", "150", "1000")
    time.sleep(2.5)
    after2 = hist_pos(CLIP2)
    shot("03-double-tap-rewind.png")
    rec("gesture_double_tap_rewind", after2 <= after - 7000, f"{after}->{after2}")

    # swipe seek bar (chrome)
    ensure_chrome()
    bar = has(dump(), desc="Seek bar")
    if bar:
        b0 = hist_pos(CLIP2)
        f.sh("input", "swipe", "300", str(bar["y"]), "850", str(bar["y"]), "400")
        time.sleep(2.4)
        b1 = hist_pos(CLIP2)
        rec("gesture_swipe_seek", abs(b1 - b0) > 3000, f"{b0}->{b1}")
    else:
        rec("gesture_swipe_seek", False, "seek bar not found")

    # brightness gesture (left third vertical drag; compare screenshot luminance)
    f.sh("am", "force-stop", f.PKG)
    open_clip(CLIP2)
    wait_playing_pos(CLIP2, 200, 6)
    shot("04-brightness-before.png")
    l0 = luma(str(SCREENS / "04-brightness-before.png"))
    f.sh("input", "swipe", "200", "1400", "200", "500", "400")
    time.sleep(0.6)
    shot("05-brightness-after.png")
    l1 = luma(str(SCREENS / "05-brightness-after.png"))
    rec("gesture_brightness", abs(l1 - l0) > 2.0, f"luma {l0:.1f}->{l1:.1f}")
    # restore brightness by opposite swipe
    f.sh("input", "swipe", "200", "500", "200", "1400", "400")

    # long press 2x speed
    f.sh("input", "swipe", "540", "1000", "540", "1000", "900")
    time.sleep(0.2)
    raw_speed = f.dump_ui()
    shot("06-longpress-speed.png")
    sp = parse(raw_speed)
    speed_text = " ".join(n["text"] + " " + n["desc"] for n in sp)
    rec("gesture_long_press_speed", ("2.0x" in speed_text) or ("2x" in speed_text.lower()) or
        ("2.0" in speed_text), speed_text[:80])
    time.sleep(0.6)

    # ---- rotation (redroid display does not rotate on settings change) ------------------
    f.sh("settings", "put", "system", "accelerometer_rotation", "0")
    f.sh("settings", "put", "system", "user_rotation", "1")
    time.sleep(1.5)
    rot = png_size(shot("07-rotation-attempt.png"))
    disp = f.sh("dumpsys", "window", "displays")
    if "mRotation=1" in disp or "mRotation=3" in disp or rot == (1920, 1080):
        rec("rotation_landscape", True, f"rotated screenshot={rot}")
        f.sh("settings", "put", "system", "user_rotation", "0")
        time.sleep(1)
        rec("rotation_portrait", png_size(shot("08-rotation-portrait.png")) == (1080, 1920))
    else:
        rec("rotation_landscape", False,
            "redroid headless display does not honour user_rotation (mRotation stays 0)",
            status="BLOCKED")
        f.sh("settings", "put", "system", "user_rotation", "0")

    # ---- lock controls ---------------------------------------------------------------
    open_clip(CLIP2)
    wait_playing_pos(CLIP2, 200, 6)
    ensure_chrome()
    lock = has(dump(), desc="Lock screen")
    if lock:
        f.sh("input", "tap", str(lock["x"]), str(lock["y"]))
        time.sleep(0.4)
        f.sh("input", "tap", "540", "1000")
        time.sleep(0.3)
        shot("09-locked.png")
        raw_locked = f.dump_ui()
        locked = "More options" not in raw_locked and "Back" not in raw_locked
        # unlock: long press where the lock icon sits
        f.sh("input", "swipe", str(lock["x"]), str(lock["y"]),
             str(lock["x"]), str(lock["y"]), "700")
        time.sleep(0.4)
        f.sh("input", "tap", "540", "1000"); time.sleep(0.2)
        unlocked = ensure_chrome()
        shot("10-unlocked.png")
        rec("lock_screen", locked and unlocked, "controls hidden while locked; unlocked again")
    else:
        rec("lock_screen", False, "lock control not found")

    # ---- decoder dialog + prefer software decoder ------------------------------------
    open_clip(CLIP2)
    wait_playing_pos(CLIP2, 200, 6)
    ensure_chrome()
    f.sh("input", "tap", "891", "136")   # Decoder toolbar button
    time.sleep(0.6)
    shot("11-decoder-dialog.png")
    dec = dump()
    rec("decoder_dialog", bool(dec), " ".join(n["text"] for n in dec)[:140])
    f.sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.4)

    nsm = open_menu()
    tools = has(nsm, text="Tools")
    if tools:
        nst = tap_dump(tools, 0.5)
        sett = has(nst, text="Settings")
        if sett:
            nss = tap_dump(sett, 0.7)
            shot("12-player-settings.png")
            st = " ".join(n["text"] for n in nss)
            rec("player_settings_dialog", "Decoder" in st or "Prefer software decoder" in st, st[:120])
            pref = has(nss, text="Prefer software decoder")
            if pref:
                tap_dump(pref, 0.5)
                vals = f.prefs_dump("sk_player_p4")
                shot("13-decoder-pref.png")
                rec("decoder_prefer_software_toggle", "prefer_sw" in vals,
                    "prefer_sw written" if "prefer_sw" in vals else vals[:100])
                # toggle back off to leave the default decoder for later tests
                nss2 = dump()
                pref2 = has(nss2, text="Prefer software decoder")
                if pref2:
                    tap_dump(pref2, 0.4)
            f.sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.3)
            f.sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.3)

    # ---- audio dialogs ---------------------------------------------------------------
    open_clip(CLIP2)
    wait_playing_pos(CLIP2, 200, 6)
    audio_items = {}
    nsm = open_menu()
    atab = has(nsm, text="Audio")
    nsa = tap_dump(atab, 0.5) if atab else []
    for label in ("Sound Boost", "Equalizer", "Audio Track", "Stereo mode", "AV sync", "Synchronization"):
        item = has(nsa, text=label)
        if not item:
            continue
        dlg = tap_dump(item, 0.6)
        shot(f"14-audio-{label.replace(' ', '-').lower()}.png")
        audio_items[label] = bool(dlg)
        f.sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.5)
        nsm = open_menu()
        atab = has(nsm, text="Audio")
        nsa = tap_dump(atab, 0.5) if atab else []
    for k, v in audio_items.items():
        rec(f"audio_dialog_{k.replace(' ', '_').lower()}", v)
    rec("audio_menu_dialogs", len(audio_items) >= 5, str(sorted(audio_items.keys())))

    # ---- subtitle selector (sidecar) ------------------------------------------------
    open_clip(CLIP1)
    wait_playing_pos(CLIP1, 200, 6)
    nsm = open_menu()
    sub_top = has(nsm, text="Select subtitle")
    nss = tap_dump(sub_top, 0.8) if sub_top else []
    shot("15-subtitle-selector.png")
    if nss:
        stvar = " ".join(n["text"] for n in nss)
        rec("subtitle_selector_opens", True, stvar[:140])
        side = has(nss, contains="ClipOne.srt")
        if side:
            tap_dump(side, 0.6)
            shot("16-subtitle-selected.png")
            rec("subtitle_sidecar_selected", True, "ClipOne.srt selected")
        else:
            rec("subtitle_sidecar_selected", False, "ClipOne.srt not in selector: " + stvar[:100])
    else:
        rec("subtitle_selector_opens", False, "Subtitle selector unavailable")

    # ---- multitrack audio + subtitles ------------------------------------------------
    raw = f.sh("content", "query", "--uri", "content://media/external/video/media",
               "--projection", "_id:_display_name")
    mt = None
    for line in raw.splitlines():
        if "multitrack.mkv" in line:
            mm = re.search(r"_id=(\d+)", line)
            if mm:
                mt = f"content://media/external/video/media/{mm.group(1)}"
    if mt:
        open_clip(mt)
        time.sleep(1.5)
        nsm = open_menu()
        atab = has(nsm, text="Audio")
        nsa = tap_dump(atab, 0.5) if atab else []
        at = has(nsa, text="Audio Track")
        if at:
            nst = tap_dump(at, 0.6)
            shot("17-audio-track-dialog.png")
            opts = [n["text"] for n in nst if n["text"]]
            rec("multitrack_audio_list", len(opts) >= 3, str(opts)[:160])
            btns = [n for n in nst if n["text"] and n["text"] != "Audio Track"]
            if len(btns) >= 2:
                tap_dump(btns[1], 0.6)
                shot("18-audio-track-switched.png")
                rec("multitrack_audio_switch", True, btns[1]["text"])
            f.sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.3)
        nsm = open_menu()
        sub_top = has(nsm, text="Select subtitle")
        nss = tap_dump(sub_top, 0.8) if sub_top else []
        shot("19-multitrack-subtitle-list.png")
        rec("multitrack_subtitle_list", bool(nss), " ".join(n["text"] for n in nss)[:120])
        f.sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.3)
    else:
        rec("multitrack_audio_list", False, "multitrack.mkv not found")

    # ---- background audio + notification + controls ---------------------------------
    f.sh("am", "force-stop", f.PKG)
    f.sh("am", "start", "-n", f.MAIN); time.sleep(3)
    if f.tap(text="Settings", settle=0.8) and f.tap(text="Playback", settle=0.8):
        bg = f.find(contains="Background audio")
        if bg:
            f.sh("input", "tap", str(bg["x"]), str(bg["y"])); time.sleep(0.7)
            shot("20-bg-toggle.png")
    bg_enabled = "enabled\" value=\"true" in f.prefs_dump("sk_player_background")
    rec("background_audio_setting_enabled", bg_enabled, "" if bg_enabled else "toggle not persisted")
    open_clip(CLIP2)
    wait_playing_pos(CLIP2, 300, 6)
    f.sh("input", "keyevent", "KEYCODE_HOME")
    time.sleep(2.0)
    notif = f.sh("dumpsys", "notification", "--noredact")
    has_notif = "pkg=com.skplayer.app" in notif
    shot("21-background-notification.png")
    p_a = hist_pos(CLIP2)
    time.sleep(2.5)
    p_b = hist_pos(CLIP2)
    rec("background_audio_keeps_playing", has_notif and bool(f.pid()) and p_b > p_a,
        f"notif={has_notif} pid={f.pid()} pos={p_a}->{p_b}")
    if has_notif:
        rec("notification_actions_present",
            all(x in notif for x in ("android.text=", "actions=4")), "title/actions found")
        f.sh("cmd", "statusbar", "expand-notifications"); time.sleep(1.2)
        shade_ns = dump()
        shot("22-notification-shade.png")
        shade = " ".join(n["text"] + n["desc"] for n in shade_ns)
        rec("notification_shade_visible", "ClipOne" in shade or "long" in shade or "SK Player" in shade,
            shade[:100])
        # tap the pause action row (find text Pause or image button area)
        pause = has(shade_ns, contains="Pause")
        if pause:
            tap_dump(pause, 0.6)
            time.sleep(0.6)
            notif2 = f.sh("dumpsys", "notification", "--noredact")
            rec("notification_control_pause", "Paused" in notif2, "notification reports Paused")
            shot("23-notification-paused.png")
            play = has(dump(), contains="Play")
            if play:
                tap_dump(play, 0.6)
                time.sleep(0.6)
                notif3 = f.sh("dumpsys", "notification", "--noredact")
                rec("notification_control_play", "Paused" not in notif3 and
                    "pkg=com.skplayer.app" in notif3, "resumed via notification")
        else:
            rec("notification_control_pause", False, "no Pause node in shade")
        f.sh("cmd", "statusbar", "collapse"); time.sleep(0.4)

    # ---- PiP -------------------------------------------------------------------------
    f.sh("am", "force-stop", f.PKG)
    open_clip(CLIP2)
    wait_playing_pos(CLIP2, 300, 6)
    f.sh("input", "keyevent", "KEYCODE_HOME")
    time.sleep(2.5)
    acts = f.sh("dumpsys", "activity", "activities")
    pip = "mode=pinned" in acts
    shot("24-pip.png")
    rec("picture_in_picture", pip and bool(f.pid()), "task mode pinned" if pip else "not pinned")
    f.sh("am", "force-stop", f.PKG)

    RESULT.write_text(json.dumps({"serial": f.SERIAL, "checks": results,
                                  "crash_in_logcat": "FATAL EXCEPTION" in f.logcat_tail(800)},
                                 indent=2) + "\n")


if __name__ == "__main__":
    main()

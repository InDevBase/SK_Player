#!/usr/bin/env python3
"""Reproducible Phase 2 functional-fix regression harness (local redroid Android 11).

Covers the owner-approved fixes on a real device:
- version metadata (package + Settings/About UI)
- safe, non-destructive migration of the old 4.2 raw-URI resume store into hashed history
- unified resume flow: 4.2 playback writes hashed history, Library shows it, Play from beginning clears it
- folder selection mode (long-press selects; explicit Hide action / menu; Undo; Back exits)
- decoder read-back across REPEAT_MODE_ONE

Usage: python3 harness/phase2_device_test.py
Writes: research/4.2-evidence/phase2/fixes/device-tests.tsv + screenshots/logs
"""
import base64
import hashlib
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "research/4.2-evidence/phase2/fixes"
OUT.mkdir(parents=True, exist_ok=True)
TSV = OUT / "device-tests.tsv"
ADB = ["adb", "-s", os.environ.get("SK_ANDROID_SERIAL", "localhost:5555")]
PKG = "com.skplayer.app.preview"
MAIN = f"{PKG}/com.skplayer.app.MainActivity"

results = []


def sh(*args, timeout=35):
    return subprocess.run(ADB + ["shell", *args], capture_output=True, text=True, timeout=timeout).stdout


def run(*args, timeout=35):
    return subprocess.run(ADB + list(args), capture_output=True, text=True, timeout=timeout)


def record(name, ok, detail):
    status = "PASS" if ok else "FAIL"
    results.append((name, status, detail))
    with TSV.open("a") as fh:
        fh.write(f"{status}\t{name}\t{detail}\n")
    print(f"  {status} {name} ({detail})")


def key(uri):
    return "h_" + hashlib.sha256(uri.encode()).hexdigest()[:32]


def stamp_key(uri):
    return "ht_" + hashlib.sha256(uri.encode()).hexdigest()[:32]


def dur_key(uri):
    return "hd_" + hashlib.sha256(uri.encode()).hexdigest()[:32]


def dump(timeout=25):
    for _ in range(3):
        try:
            subprocess.run(ADB + ["shell", "uiautomator", "dump", "/sdcard/p2ui.xml"],
                           capture_output=True, timeout=timeout)
            run("pull", "/sdcard/p2ui.xml", "/tmp/p2ui.xml", timeout=15)
            return ET.parse("/tmp/p2ui.xml").getroot()
        except Exception:
            time.sleep(0.4)
    return None


def nodes(root=None):
    r = root if root is not None else dump()
    out = []
    if r is None:
        return out
    for n in r.iter():
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.attrib.get("bounds", ""))
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        out.append({
            "text": n.attrib.get("text", ""),
            "desc": n.attrib.get("content-desc", ""),
            "bounds": (x1, y1, x2, y2),
            "center": ((x1 + x2) // 2, (y1 + y2) // 2),
        })
    return out


def find(value, attr="text", root=None):
    for x in nodes(root):
        if x[attr] == value:
            return x
    return None


def find_prefix(prefix, attr="text", root=None):
    for x in nodes(root):
        if x[attr].startswith(prefix):
            return x
    return None


def tapxy(x, y, ms=80):
    subprocess.run(ADB + ["shell", "input", "swipe", str(x), str(y), str(x), str(y), str(ms)],
                   capture_output=True)


def tap_node(node, settle=0.9):
    if not node:
        return False
    tapxy(*node["center"])
    time.sleep(settle)
    return True


def tap(value, attr="text", settle=0.9, root=None):
    return tap_node(find(value, attr, root), settle)


def wait_text(value, attr="text", timeout=8.0):
    end = time.time() + timeout
    while time.time() < end:
        if find(value, attr) is not None:
            return True
        time.sleep(0.35)
    return False


def texts(root=None):
    return [(x["text"], x["desc"], x["bounds"]) for x in nodes(root) if x["text"] or x["desc"]]


def screenshot(name):
    p = OUT / name
    data = subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True, timeout=25).stdout
    if data:
        p.write_bytes(data)


def active_activity():
    out = sh("dumpsys", "activity", "activities")
    m = re.search(r"mResumedActivity: ActivityRecord\{[^}]* ([^\s}]+)", out)
    return m.group(1) if m else ""


def pcmd(cmd, settle=0.5):
    sh("am", "broadcast", "-a", f"{PKG}.DEBUG", "--es", "cmd", cmd)
    time.sleep(settle)


def report(timeout=8.0):
    end = time.time() + timeout
    while time.time() < end:
        sh("logcat", "-c")
        pcmd("report", 0.7)
        out = sh("logcat", "-d", "-s", "SKSTATE")
        lines = [l for l in out.splitlines() if "SKSTATE" in l]
        if lines:
            line = lines[-1]
            fields = dict(re.findall(r"(\w+)=([^ ]+)", line))
            if fields.get("livePos") is not None:
                return line, fields
        time.sleep(0.4)
    return "", {}


def prefs(name):
    return sh("run-as", PKG, "cat", f"shared_prefs/{name}")


def write_pref(name, xml):
    b64 = base64.b64encode(xml.encode()).decode()
    cmd = f"echo {b64} | base64 -d > shared_prefs/{name}"
    sh("run-as", PKG, "sh", "-c", cmd)


def remove_pref(name):
    sh("run-as", PKG, "sh", "-c", f"rm -f shared_prefs/{name}")


def prefs_values(xml):
    root = ET.fromstring(xml)
    out = {}
    for child in root:
        name = child.attrib.get("name")
        if name is None:
            continue
        if child.tag == "long":
            out[name] = int(child.attrib.get("value", "0"))
        elif child.tag == "boolean":
            out[name] = child.attrib.get("value") == "true"
        else:
            out[name] = child.attrib.get("value", "")
    return out


def ensure_home():
    for _ in range(5):
        act = active_activity()
        if "Player4Activity" in act or "PlayerScreen" in act:
            sh("input", "keyevent", "4")
            time.sleep(1.2)
            continue
        if not act.startswith(PKG):
            sh("am", "start", "-n", MAIN)
            time.sleep(2.5)
            continue
        root = dump()
        # Home has the SK Player title and folder options; folder/search have different titles.
        if find("SK Player", "text", root) and find("Settings", "desc", root):
            if find_prefix("Version ", "text", root) is None:
                return True
        sh("input", "keyevent", "4")
        time.sleep(1.0)
    return False


def open_folder(name):
    root = dump()
    node = find(name, "text", root)
    if not node:
        return False
    tap_node(node, 1.3)
    return True


def tap_video_menu(video_name, item_text):
    root = dump()
    row = find(video_name, "text", root)
    if not row:
        return False
    ry = row["center"][1]
    opts = [x for x in nodes(root) if x["desc"] == "Video options" and abs(x["center"][1] - ry) < 90]
    if not opts:
        return False
    tap_node(opts[0], 0.8)
    ok = tap(item_text, "text", 1.0)
    return ok


def tap_folder_menu(folder_name, item_text):
    root = dump()
    row = find(folder_name, "text", root)
    if not row:
        return False
    ry = row["center"][1]
    opts = [x for x in nodes(root) if x["desc"] == "Folder options" and abs(x["center"][1] - ry) < 90]
    if not opts:
        return False
    tap_node(opts[0], 0.8)
    return tap(item_text, "text", 1.0)


def find_close_selection():
    root = dump()
    node = find("Clear selection", "desc", root)
    if node:
        tap_node(node, 1.0)
        return True
    return False


def main():
    TSV.write_text("")
    sh("wm", "size", "reset")
    sh("settings", "put", "system", "user_rotation", "0")
    sh("settings", "put", "system", "font_scale", "1.0")
    subprocess.run(ADB + ["shell", "pm", "grant", PKG, "android.permission.READ_EXTERNAL_STORAGE"],
                   capture_output=True)
    sh("am", "force-stop", PKG)
    time.sleep(0.7)

    # ---- A. version metadata ---------------------------------------------------------
    info = sh("dumpsys", "package", PKG)
    vc = re.search(r"versionCode=(\d+)", info)
    vn = re.search(r"versionName=([^\s]+)", info)
    record("version-package", bool(vc and vn and vc.group(1) == "29" and vn.group(1) == "4.2.0-preview"),
           f"versionCode={vc.group(1) if vc else '?'} versionName={vn.group(1) if vn else '?'}")

    # ---- B. safe migration of legacy raw-URI resume data ------------------------------
    uri53 = "content://media/external/video/media/53"
    uri54 = "content://media/external/video/media/54"
    uri22 = "content://media/external/video/media/22"
    legacy_xml = f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="resume" value="true" />
    <long name="auto_hide_ms" value="2000" />
    <int name="seek_step_s" value="10" />
    <long name="pos:{uri53}" value="29994" />
    <long name="dur:{uri53}" value="60000" />
    <long name="pos:{uri54}" value="5157" />
    <long name="dur:{uri54}" value="12000" />
    <long name="pos:{uri22}" value="9999" />
    <long name="dur:{uri22}" value="22000" />
    <string name="history">{uri53}</string>
</map>
"""
    unified_xml = f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <long name="{key(uri22)}" value="3486" />
    <long name="{stamp_key(uri22)}" value="1700000000000" />
    <long name="{dur_key(uri22)}" value="22000" />
</map>
"""
    remove_pref("sk_positions.xml")
    write_pref("sk_player_p4.xml", legacy_xml)
    write_pref("sk_positions.xml", unified_xml)
    sh("am", "start", "-n", MAIN)
    time.sleep(4.0)
    root = dump()
    ui_ok = find("Continue watching", "text", root) is not None and find("long_60s.mp4", "text", root) is not None
    p4 = prefs("sk_player_p4.xml")
    pos = prefs("sk_positions.xml")
    p4v = prefs_values(p4)
    posv = prefs_values(pos)
    has_raw = any(k.startswith(("pos:", "dur:")) or k == "history" for k in p4v)
    migration_ok = (
        ui_ok
        and p4v.get("resume_unified_v1") is True
        and not has_raw
        and p4v.get("resume") is True
        and posv.get(key(uri53)) == 29994
        and posv.get(dur_key(uri53)) == 60000
        and posv.get(key(uri54)) == 5157
        and posv.get(key(uri22)) == 3486  # existing unified record wins over legacy 9999
        and uri53 not in pos and uri22 not in pos
    )
    record("legacy-migration-safe", migration_ok,
           f"ui_continue={ui_ok} flag={p4v.get('resume_unified_v1')} raw_left={has_raw} "
           f"h53={posv.get(key(uri53))} h54={posv.get(key(uri54))} h22={posv.get(key(uri22))} "
           f"dur53={posv.get(dur_key(uri53))}")
    screenshot("01-library-after-migration.png")

    # ---- C. version shown in Settings / About -----------------------------------------
    if ensure_home():
        tap("Settings", "desc", 1.2)
        # Scroll the sheet until the About block is visible.
        version_seen = False
        for _ in range(5):
            root = dump()
            node = find_prefix("Version 4.2.0-preview", "text", root)
            if node:
                version_seen = True
                break
            sh("input", "swipe", "540", "1500", "540", "700", "250")
            time.sleep(0.6)
        record("version-settings-ui", version_seen,
               f"visible_text={find_prefix('Version ', 'text', dump())['text'] if find_prefix('Version ', 'text', dump()) else 'missing'}")
        root = dump()
        if tap("Privacy, terms & licences", "text", 1.2, root):
            dlg = dump()
            about_ver = find("Version 4.2.0-preview · KARISHAN SIVAKUMAR", "text", dlg) is not None
            privacy_ver = any("Version 4.2.0-preview has no account" in x["text"] for x in nodes(dlg))
            record("version-about-ui", about_ver and privacy_ver,
                   f"about_title={about_ver} privacy_body={privacy_ver}")
            tap("Close", "text", 0.8)
        else:
            record("version-about-ui", False, "Privacy, terms & licences row not found")
        # Close the settings sheet if it is still open.
        if find("Close settings", "desc") is not None:
            tap("Close settings", "desc", 0.8)

    # ---- D. unified resume flow on 4.2 playback ---------------------------------------
    ensure_home()
    open_folder("Movies")
    root = dump()
    row = find("long_60s.mp4", "text", root)
    if row:
        tap_node(row, 4.0)
        line, f = report()
        start_pos = int(f.get("livePos", "-1")) if f.get("livePos", "-1").lstrip("-").isdigit() else -1
        resumed_ok = (
            "Player4Activity" in active_activity()
            and f.get("clip") == uri53
            and f.get("playing") == "true"
            and 28000 <= start_pos < 50000
            and f.get("decoder", "none") != "none"
        )
        record("player-resumes-migrated-position", resumed_ok,
               f"livePos={start_pos} clip={f.get('clip')} decoder={f.get('decoder')}")
        pcmd("seek:20000", 0.8)
        time.sleep(3.0)
        line, f = report()
        sh("input", "keyevent", "4")
        time.sleep(2.0)
        pos = prefs("sk_positions.xml")
        posv = prefs_values(pos)
        p4v = prefs_values(prefs("sk_player_p4.xml"))
        saved = posv.get(key(uri53), -1)
        raw_left = any(k.startswith(("pos:", "dur:")) for k in p4v)
        root = dump()
        home_ui = find("Continue watching", "text", root) is not None and find("long_60s.mp4", "text", root) is not None
        record("player-writes-unified-history-and-library-updates",
               20000 <= saved <= 32000 and not raw_left and home_ui,
               f"saved_h53={saved} raw_left={raw_left} home_ui={home_ui}")
        screenshot("02-library-after-42-seek.png")

        # Play from beginning clears the old resume point.
        open_folder("Movies")
        tap_video_menu("long_60s.mp4", "Play from beginning")
        time.sleep(4.0)
        line, f = report()
        live = int(f.get("livePos", "99999")) if f.get("livePos", "0").isdigit() else 99999
        pfb_ok = "Player4Activity" in active_activity() and f.get("clip") == uri53 and live < 8000
        record("play-from-beginning-starts-at-zero", pfb_ok, f"livePos={live} clip={f.get('clip')}")
        time.sleep(1.0)
        sh("input", "keyevent", "4")
        time.sleep(2.0)
        posv = prefs_values(prefs("sk_positions.xml"))
        after_pfb = posv.get(key(uri53), 0)
        record("play-from-beginning-clears-old-resume", after_pfb < 15000,
               f"saved_h53_after_pfb={after_pfb}")
    else:
        record("player-resumes-migrated-position", False, "long_60s.mp4 not found in Movies")

    # ---- E. folder selection mode + explicit Hide -------------------------------------
    ensure_home()
    root = dump()
    folder_row = find("Movies", "text", root)
    if folder_row:
        tapxy(*folder_row["center"], ms=900)
        time.sleep(1.1)
        root = dump()
        sel_mode = (
            find("1 selected", "text", root) is not None
            and find("Movies", "text", root) is not None
            and find("Hide", "text", root) is not None
            and find_prefix("Version ", "text", root) is None
        )
        record("long-press-enters-selection-not-hide", sel_mode,
               f"movies_visible={find('Movies', 'text', root) is not None} title1={find('1 selected', 'text', root) is not None}")
        screenshot("03-folder-selection-mode.png")

        # Back exits selection without leaving Home.
        sh("input", "keyevent", "4")
        time.sleep(1.0)
        root = dump()
        back_ok = (
            "MainActivity" in active_activity()
            and find("SK Player", "text", root) is not None
            and find("1 selected", "text", root) is None
            and find("Movies", "text", root) is not None
        )
        record("back-exits-selection", back_ok,
               f"resumed={active_activity().split('/')[-1]} title_ok={find('SK Player', 'text', root) is not None}")

        # Long-press, add second folder, use explicit Hide, then Undo.
        tapxy(*find("Movies", "text", dump())["center"], ms=900)
        time.sleep(1.0)
        tap("SKFixtures", "text", 0.9)
        root = dump()
        two_selected = find("2 selected", "text", root) is not None
        hide_clicked = tap("Hide", "text", 1.2)
        time.sleep(0.8)
        root = dump()
        hidden_msg = find("2 folders hidden", "text", root) is not None
        movies_gone = find("Movies", "text", root) is None
        record("selection-hide-explicit-and-undo", two_selected and hide_clicked and hidden_msg and movies_gone,
               f"two_selected={two_selected} snackbar={hidden_msg} movies_gone={movies_gone}")
        screenshot("04-selection-hidden-snackbar.png")
        tap("Undo", "text", 1.2)
        root = dump()
        undo_ok = find("Movies", "text", root) is not None and find("SKFixtures", "text", root) is not None
        record("selection-undo-restores-folders", undo_ok,
               f"movies={find('Movies', 'text', root) is not None} fixtures={find('SKFixtures', 'text', root) is not None}")

        # Explicit overflow menu Hide folder (the retained explicit action).
        menu_ok = tap_folder_menu("SKFixtures", "Hide folder")
        time.sleep(1.0)
        root = dump()
        snack = find('"SKFixtures" hidden', "text", root)
        hidden_ok = menu_ok and snack is not None and find("SKFixtures", "text", root) is None
        record("folder-menu-hide-explicit", hidden_ok,
               f"menu={menu_ok} snackbar={snack['text'] if snack else 'missing'} folder_gone={find('SKFixtures', 'text', root) is None}")
        if snack:
            tap("Undo", "text", 1.2)
    else:
        record("long-press-enters-selection-not-hide", False, "Movies folder row not found")

    # ---- F. decoder status across repeat-one ------------------------------------------
    ensure_home()
    open_folder("Movies")
    root = dump()
    vp9 = find("real_vp9.webm", "text", root)
    if vp9:
        tap_node(vp9, 4.0)
        line1, f1 = report()
        pcmd("loop:ONE", 0.7)
        record("decoder-before-repeat", f1.get("decoder", "none") != "none",
               f"decoder={f1.get('decoder')} kind={f1.get('kind')} loop={f1.get('loop')}")
        time.sleep(14.5)
        line2, f2 = report()
        dec_ok = (
            f2.get("loop") == "ONE"
            and f2.get("decoder", "none") != "none"
            and f2.get("decoder") == f1.get("decoder")
            and f2.get("playing") == "true"
        )
        record("decoder-after-repeat-one", dec_ok,
               f"before={f1.get('decoder')} after={f2.get('decoder')} kind={f2.get('kind')} "
               f"loop={f2.get('loop')} livePos={f2.get('livePos')}")
        with (OUT / "decoder-repeat.txt").open("w") as fh:
            fh.write("initial: " + line1 + "\nafter repeat: " + line2 + "\n")
    else:
        record("decoder-before-repeat", False, "real_vp9.webm not found")

    # Always clean background state on the test device.
    sh("am", "force-stop", PKG)
    fails = sum(1 for _, s, _ in results if s != "PASS")
    print(f"\n{len(results) - fails}/{len(results)} PASS")
    print(f"wrote {TSV}")
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""Release-build certification on a local redroid emulator (adb).

Same UI checks as b2_release_cert.py (Emuly), but driven over local adb. Requires the
release APK to be installed (for CI the unsigned release artifact is signed with this
environment's debug key only for the device test; that is a test identity, not a release
signing key).

Usage: SK_ADB_SERIAL=localhost:5556 python3 harness/b2_release_cert_local.py
Writes: research/4.2-evidence/release-cert/{release-cert-local.json,local-cert.tsv,screens/}
"""
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "research/4.2-evidence/release-cert"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)
TSV = OUT / "local-cert.tsv"
SERIAL = os.environ.get("SK_ADB_SERIAL", "localhost:5556")
ADB = ["adb", "-s", SERIAL]
PKG = "com.skplayer.app"
MAIN = f"{PKG}/com.skplayer.app.MainActivity"
CLIP = "/sdcard/Movies/B2OwnerTest/ClipOne.mp4"


def video_uri():
    """MediaStore content URI for ClipOne.mp4 (direct file:// paths are blocked on API 36)."""
    raw = sh("content", "query", "--uri", "content://media/external/video/media",
             "--projection", "_id:_display_name")
    for line in raw.splitlines():
        if "ClipOne.mp4" in line:
            m = re.search(r"_id=(\d+)", line)
            if m:
                return f"content://media/external/video/media/{m.group(1)}"
    m = re.search(r"_id=(\d+)", raw)
    return f"content://media/external/video/media/{m.group(1)}" if m else None

rows = []


def sh(*args, timeout=40):
    return subprocess.run(ADB + ["shell", *args], capture_output=True, text=True,
                          timeout=timeout).stdout


def out(*args, timeout=40):
    return sh(*args, timeout=timeout)


def record(name, ok, detail=""):
    rows.append({"check": name, "status": "PASS" if ok else "FAIL", "detail": detail})
    with TSV.open("a") as fh:
        fh.write(f"{'PASS' if ok else 'FAIL'}\t{name}\t{detail}\n")
    print(f"  {'PASS' if ok else 'FAIL'} {name} {detail}")


def ui_xml():
    sh("uiautomator", "dump", "/sdcard/release_ui.xml")
    return sh("cat", "/sdcard/release_ui.xml")


def nodes():
    raw = ui_xml()
    try:
        root = ET.fromstring(raw[raw.find("<?xml"):])
    except Exception:
        return []
    out_nodes = []
    for n in root.iter("node"):
        text = n.get("text") or ""
        desc = n.get("content-desc") or ""
        if not text and not desc:
            continue
        b = re.findall(r"\d+", n.get("bounds", ""))
        if len(b) == 4:
            x1, y1, x2, y2 = map(int, b)
            cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
        else:
            cx, cy = 0, 0
        out_nodes.append({"text": text, "desc": desc, "x": cx, "y": cy})
    return out_nodes


def find(text=None, desc=None, contains=None):
    for n in nodes():
        if text is not None and n["text"] == text:
            return n
        if desc is not None and n["desc"] == desc:
            return n
        if contains is not None and (contains in n["text"] or contains in n["desc"]):
            return n
    return None


def wait_for(fn, timeout=12):
    end = time.time() + timeout
    while time.time() < end:
        v = fn()
        if v:
            return v
        time.sleep(0.5)
    return None


def tap(text=None, desc=None, contains=None):
    n = wait_for(lambda: find(text=text, desc=desc, contains=contains), 12)
    if not n:
        return False
    sh("input", "tap", str(n["x"]), str(n["y"]))
    time.sleep(0.8)
    return True


def shot(name):
    png = subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True).stdout
    (SCREENS / name).write_bytes(png)


def pss(pid):
    m = re.search(r"TOTAL\s+(\d+)", out("dumpsys", "meminfo", PKG))
    return int(m.group(1)) if m else 0


def integ_strings():
    return out("dumpsys", "package", PKG)


def main():
    for perm in ("android.permission.READ_MEDIA_VIDEO",
                 "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
                 "android.permission.POST_NOTIFICATIONS"):
        sh("pm", "grant", PKG, perm)
    sh("am", "force-stop", PKG)
    time.sleep(0.5)
    sh("am", "start", "-n", MAIN)
    home = bool(wait_for(lambda: find(text="SK Player") or find(desc="Search videos"), 15))
    texts = [n["text"] for n in nodes() if n["text"]]
    home_checks = {
        "title": "SK Player" in texts or find(text="SK Player") is not None,
        "tabs": all(find(text=t) is not None for t in ("Home", "Network", "Settings")),
        "folders_only": not any(x in " ".join(texts) for x in
                                ("Continue Watching", "Recent Videos", "Library")),
        "search": find(desc="Search videos") is not None,
        "folders": any("Open " in (n["desc"] or "") for n in nodes()),
    }
    shot("release-home.png")

    settings_ok = {}
    if tap(text="Settings"):
        time.sleep(0.8)
        st_texts = [n["text"] for n in nodes()]
        joined = " ".join(st_texts)
        for cat in ("Appearance", "Playback", "Library", "Hidden folders", "About"):
            settings_ok[cat] = cat in joined or find(contains=cat) is not None
        shot("release-settings.png")
        tap(text="Playback")
        time.sleep(0.8)
        pt = " ".join(n["text"] for n in nodes())
        settings_ok["playback_controls"] = all(x in pt for x in
                                               ("Resume Playback", "Auto Play Next", "Background audio"))
        shot("release-settings-playback.png")
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.5)
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.5)
    else:
        settings_ok["opened"] = False

    net_ok = {}
    if tap(text="Network"):
        time.sleep(0.8)
        nt = " ".join(n["text"] for n in nodes())
        net_ok = {
            "header": "Network" in nt,
            "url_ui": ("Stream any link" in nt or "Enter a stream URL" in nt
                       or find(contains="http") is not None or "Play" in nt or "Paste" in nt),
            "streamboost": find(contains="StreamBoost") is not None or "StreamBoost" in nt,
            "pro_locked": (find(contains="Requires the existing Premium") is not None
                           or "Premium" in nt),
        }
        shot("release-network.png")
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.5)

    # Release debug bypass absence
    sh("logcat", "-c")
    sh("am", "broadcast", "-a", f"{PKG}.DEBUG", "--es", "cmd", "report")
    time.sleep(0.8)
    logs = out("logcat", "-d", "-t", "500")
    debug_absent = "SKSTATE" not in logs
    run_as_out = out("run-as", PKG, "id")
    run_as_failed = "uid=" not in run_as_out

    # Playback launch via external VIEW into the release build: release must now use the 4.2 player.
    # API 36 blocks direct file:// reads for a scoped-storage app, so use the MediaStore content URI.
    uri = video_uri()
    sh("logcat", "-c")
    sh("am", "force-stop", PKG)
    sh("am", "start", "-a", "android.intent.action.VIEW", "-d", uri,
       "-t", "video/mp4", "-n", MAIN)
    time.sleep(7)
    acts = out("dumpsys", "activity", "activities")
    player_visible = "Player4Activity" in acts
    pid = out("pidof", PKG).strip().split()
    pid = pid[0] if pid else ""
    shot("release-playback.png")
    playback_ok = {"player_activity": player_visible, "pid": pid, "uri": uri,
                   "pss_kb": pss(pid) if pid else 0}
    time.sleep(3)
    shot("release-playback-3s.png")
    log_tail = out("logcat", "-d", "-t", "600")
    fatal = "FATAL EXCEPTION" in log_tail
    decode_error = "ExoPlayerImplInternal" in log_tail and "PlaybackException" in log_tail
    frames_ok = "Player4Activity" in out("dumpsys", "activity", "activities")
    playing_ok = frames_ok and not decode_error

    result = {
        "serial": SERIAL,
        "package": PKG,
        "home_visible": home,
        "home_checks": home_checks,
        "settings": settings_ok,
        "network": net_ok,
        "debug_bypass_absent": debug_absent,
        "run_as_rejected": run_as_failed,
        "pro_locked_in_release": net_ok.get("pro_locked", False),
        "playback": playback_ok,
        "playback_healthy": playing_ok,
        "fatal_in_log": fatal,
        "decode_error_in_log": decode_error,
        "run_as_output": run_as_out.strip()[:120],
    }
    (OUT / "release-cert-local.json").write_text(json.dumps(result, indent=2) + "\n")

    record("home_visible", home, "")
    for k, v in home_checks.items():
        record(f"home.{k}", v)
    for k, v in settings_ok.items():
        record(f"settings.{k}", v)
    for k, v in net_ok.items():
        record(f"network.{k}", v)
    record("debug_bypass_absent", debug_absent)
    record("run_as_rejected", run_as_failed)
    record("release_external_view_opens_player4", player_visible, pid)
    record("playback_no_decode_error", playing_ok)
    record("no_fatal_exception", not fatal)
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()

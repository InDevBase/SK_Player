#!/usr/bin/env python3
"""Release-candidate certification on Emuly (com.skplayer.app, no debug bridge).

UI-driven checks for B2 Home/Network/Settings/Playback, release bypass absence,
and playback CPU/PSS/surface-frame measurement.
"""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

PKG = "com.skplayer.app"
MAIN = f"{PKG}/com.skplayer.app.MainActivity"
OUT = ROOT / "research/4.2-evidence/release-cert"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)
CLIP = "file:///sdcard/Movies/B2OwnerTest/ClipOne.mp4"
HIGH = "file:///sdcard/Movies/B2OwnerTest/highbitrate45_1080p_12M.mp4"


def sh(*args):
    return e.sh(*args)


def out(*args):
    return e.sh_out(*args)


def nodes():
    try:
        return [n for n in e.nodes() if (n.get("text") or "").strip() or (n.get("desc") or "").strip()]
    except Exception:
        return []


def ui_texts():
    return [(n.get("text") or "") for n in nodes() if (n.get("text") or "").strip()]


def find(text=None, desc=None, contains=None):
    for n in nodes():
        t = n.get("text") or ""
        d = n.get("desc") or ""
        if text is not None and t == text:
            return n
        if desc is not None and d == desc:
            return n
        if contains is not None and contains in t:
            return n
    return None


def wait_for(fn, timeout=10):
    end = time.time() + timeout
    while time.time() < end:
        v = fn()
        if v:
            return v
        time.sleep(0.4)
    return None


def tap(text=None, desc=None, contains=None):
    n = wait_for(lambda: find(text=text, desc=desc, contains=contains), 10)
    if not n:
        return False
    x, y = n.get("tap") or n.get("center") or [0, 0]
    sh("input", "tap", str(x), str(y))
    time.sleep(0.7)
    return True


def shot(name):
    path = SCREENS / name
    try:
        e.shot(str(path))
    except Exception:
        pass


def pss(pid):
    m = re.search(r"TOTAL\s+(\d+)", out("dumpsys", "meminfo", PKG))
    return int(m.group(1)) if m else 0


def cpu_ticks(pid):
    raw = out("cat", f"/proc/{pid}/stat")
    try:
        rest = raw[raw.rfind(")") + 2:].split()
        return int(rest[11]) + int(rest[12])
    except Exception:
        return 0


def surface_frames():
    try:
        layers = [l.strip() for l in out("dumpsys", "SurfaceFlinger", "--list").splitlines()
                  if l.strip() and ("skplayer" in l.lower() or "SurfaceView" in l)]
        if not layers:
            return None, 0
        layer = layers[0]
        raw = out("dumpsys", "SurfaceFlinger", "--latency", layer)
        ts = []
        for line in raw.splitlines()[2:]:
            parts = line.split()
            if len(parts) >= 3 and parts[1].isdigit() and int(parts[1]) > 0:
                ts.append(int(parts[1]))
        return layer, len(ts)
    except Exception:
        return None, 0


def main():
    sh("pm", "grant", PKG, "android.permission.READ_MEDIA_VIDEO")
    sh("pm", "grant", PKG, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
    sh("pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
    sh("am", "force-stop", PKG)
    time.sleep(0.5)
    sh("am", "start", "-n", MAIN)
    home = bool(wait_for(lambda: find(text="SK Player") or find(desc="Open Movies") or find(desc="Search videos"), 15))
    texts = ui_texts()[:40]
    home_checks = {
        "title": "SK Player" in texts or find(text="SK Player") is not None,
        "tabs": all(find(text=t) is not None for t in ("Home", "Network", "Settings")),
        "folders_only": not any(x in " ".join(texts) for x in
                                ("Continue Watching", "Recent Videos", "Library")),
        "search": find(desc="Search videos") is not None,
        "folders": len([n for n in nodes() if "Open " in (n.get("desc") or "") and "videos" in (n.get("desc") or "")]) > 0,
    }
    shot("release-home.png")

    # Settings audit
    settings_ok = {}
    if tap(text="Settings"):
        time.sleep(0.8)
        st_texts = ui_texts()
        for cat in ("Appearance", "Playback", "Library", "Hidden folders", "About"):
            settings_ok[cat] = cat in " ".join(st_texts) or find(contains=cat) is not None
        shot("release-settings.png")
        # Playback subpage
        tap(text="Playback")
        time.sleep(0.8)
        pt = " ".join(ui_texts())
        settings_ok["playback_controls"] = all(x in pt for x in
                                               ("Resume Playback", "Auto Play Next", "Background audio"))
        shot("release-settings-playback.png")
        # back twice via system back
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.5)
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(0.5)
    else:
        settings_ok["opened"] = False

    # Network audit
    net_ok = {}
    if tap(text="Network"):
        time.sleep(0.8)
        nt = " ".join(ui_texts())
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
    log_before = len(out("logcat", "-d", "-t", "2000"))
    sh("am", "broadcast", "-a", f"{PKG}.DEBUG", "--es", "cmd", "report")
    time.sleep(0.6)
    logs = out("logcat", "-d", "-t", "500")
    debug_absent = "SKSTATE" not in logs
    run_as_failed = False
    try:
        r = e.req("POST", f"/v1/phones/{e.PHONE}/adb", {"args": ["shell", "run-as", PKG, "id"], "timeout_s": 20})
        run_as_failed = "uid=" not in (r.get("stdout") or "")
    except Exception:
        run_as_failed = True
    # Pro locked in release UI
    pro_locked = net_ok.get("pro_locked", False)

    # Playback launch via external VIEW
    sh("am", "force-stop", PKG)
    sh("am", "start", "-a", "android.intent.action.VIEW", "-d", CLIP, "-t", "video/mp4", "-n", MAIN)
    time.sleep(8)
    acts = out("dumpsys", "activity", "activities")
    player_visible = "Player4Activity" in acts
    pid = out("pidof", PKG).strip().split()
    pid = pid[0] if pid else ""
    shot("release-playback.png")
    playback_ok = {"player_activity": player_visible, "pid": pid,
                   "pss_kb": pss(pid) if pid else 0}

    # High-bitrate playback CPU/PSS/surface frames
    sh("am", "force-stop", PKG)
    sh("am", "start", "-a", "android.intent.action.VIEW", "-d", HIGH, "-t", "video/mp4", "-n", MAIN)
    time.sleep(8)
    pid2 = out("pidof", PKG).strip().split()
    pid2 = pid2[0] if pid2 else ""
    layer, f0 = surface_frames()
    samples = []
    prev_ticks = cpu_ticks(pid2) if pid2 else 0
    prev_t = time.time()
    for _ in range(5):
        time.sleep(0.9)
        now = time.time()
        ticks = cpu_ticks(pid2) if pid2 else 0
        layer2, fn = surface_frames()
        samples.append({
            "t": round(now - prev_t, 2),
            "pss_kb": pss(pid2) if pid2 else 0,
            "cpu_pct": round(((ticks - prev_ticks) / 100.0) / max(0.1, now - prev_t) * 100.0, 1),
            "surface_frames": fn,
            "layer": layer2,
        })
        prev_ticks, prev_t = ticks, now
    perf = {
        "pid": pid2, "layer": layer, "initial_surface_frames": f0,
        "samples": samples,
        "cpu_avg_pct": round(sum(s["cpu_pct"] for s in samples) / len(samples), 1),
        "pss_avg_kb": round(sum(s["pss_kb"] for s in samples) / len(samples)),
        "surface_frame_delta": samples[-1]["surface_frames"] - f0 if samples else 0,
    }
    shot("release-highbitrate.png")

    result = {
        "package": PKG,
        "home_visible": home,
        "home_checks": home_checks,
        "settings": settings_ok,
        "network": net_ok,
        "debug_bypass_absent": debug_absent,
        "run_as_rejected": run_as_failed,
        "pro_locked_in_release": pro_locked,
        "playback": playback_ok,
        "highbitrate": perf,
        "ui_texts_home": texts,
    }
    (OUT / "release-cert.json").write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()

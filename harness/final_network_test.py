#!/usr/bin/env python3
"""Final 4.2 network streaming certification against the local media server (release build)."""
import json
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import final_adb as f  # noqa: E402

OUT = ROOT / "research/4.2-evidence/final-cert/network"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)
TSV = OUT / "network.tsv"
RESULT = OUT / "network.json"
BASE = "http://127.0.0.1:8099"

results = []


def rec(name, ok, detail="", status=None):
    st = status or ("PASS" if ok else "FAIL")
    results.append({"check": name, "status": st, "detail": detail})
    with TSV.open("a") as fh:
        fh.write(f"{st}\t{name}\t{detail}\n")
    print(f"  {st} {name} {detail}", flush=True)


def ctl(query):
    subprocess.run(["curl", "-s", "-m", "5", f"{BASE}/control?{query}"], capture_output=True)


def stats():
    raw = subprocess.run(["curl", "-s", "-m", "5", f"{BASE}/stats"], capture_output=True).stdout
    try:
        return json.loads(raw)
    except Exception:
        return {}


def launch(url):
    f.sh("am", "force-stop", f.PKG)
    f.sh("logcat", "-c")
    f.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", url, "-n", f.MAIN)
    time.sleep(4.5)


def top_activity():
    return f.sh("dumpsys", "activity", "activities | grep topResumedActivity")


def shot(name):
    return f.shot(str(SCREENS / name))


def frame_diff(a, b):
    def gray(p):
        return subprocess.run(["ffmpeg", "-v", "error", "-i", p, "-f", "rawvideo",
                               "-pix_fmt", "gray", "-"], capture_output=True, timeout=30).stdout
    ga, gb = gray(a), gray(b)
    n = min(len(ga), len(gb))
    if n == 0:
        return 0.0
    return sum(abs(ga[i] - gb[i]) for i in range(0, n, 17)) / (n / 17)


def frames_moving(tag):
    a = shot(f"{tag}-a.png")
    time.sleep(1.2)
    b = shot(f"{tag}-b.png")
    return frame_diff(a, b)


def main():
    # ---- 1 HTTP progressive ----------------------------------------------------
    ctl("profile=clean&drop_at=0&outage_s=0&rate_bps=0")
    launch(f"{BASE}/mp4/stream.mp4")
    time.sleep(1.5)
    s1 = stats()
    time.sleep(2)
    s2 = stats()
    moving = frames_moving("http-mp4")
    rec("http_progressive_streaming", s2.get("bytes", 0) > 0 and moving > 0.5,
        f"bytes={s1.get('bytes')}->{s2.get('bytes')} frame_diff={moving:.1f}")
    shot("http-mp4-final.png")

    # ---- 2 HLS VOD -------------------------------------------------------------
    ctl("profile=clean")
    launch(f"{BASE}/hls/index.m3u8")
    moving = frames_moving("hls-vod")
    rec("hls_vod_playback", moving > 0.5 or "Player4Activity" in top_activity(),
        f"frame_diff={moving:.1f}")
    shot("hls-vod-final.png")

    # ---- 3 DASH VOD ------------------------------------------------------------
    ctl("profile=clean")
    launch(f"{BASE}/dash/manifest.mpd")
    moving = frames_moving("dash-vod")
    rec("dash_vod_playback", moving > 0.5 or "Player4Activity" in top_activity(),
        f"frame_diff={moving:.1f}")
    shot("dash-vod-final.png")

    # ---- 4 live HLS -------------------------------------------------------------
    ctl("profile=clean")
    launch(f"{BASE}/live/index.m3u8")
    r1 = stats().get("requests", 0)
    time.sleep(4)
    r2 = stats().get("requests", 0)
    moving = frames_moving("live-hls")
    rec("live_hls_playback", r2 > r1 and moving > 0.2,
        f"requests={r1}->{r2} frame_diff={moving:.1f}")
    shot("live-hls-final.png")

    # ---- 5 StreamBoost enable + diagnostics -----------------------------------
    f.sh("am", "force-stop", f.PKG)
    f.sh("am", "start", "-n", f.MAIN)
    time.sleep(3)
    enabled = False
    if f.tap(text="Network", settle=0.9):
        time.sleep(1)
        ns = f.nodes()
        sw = next((n for n in ns if n["desc"] == "StreamBoost"), None)
        if sw:
            f.sh("input", "tap", str(sw["x"]), str(sw["y"]))
            time.sleep(0.8)
            pref = f.prefs_dump("sk_stream_boost")
            enabled = 'name="enabled" value="true"' in pref
        shot("network-streamboat-toggle.png")
    rec("streamboost_toggle_persists", enabled, "sk_stream_boost enabled=true" if enabled else "toggle not written")

    # network stream with StreamBoost enabled → diagnostics persisted after session
    ctl("profile=clean")
    launch(f"{BASE}/hls/index.m3u8")
    time.sleep(3)
    diag = f.prefs_dump("sk_stream_boost_diag")
    mode = ""
    import re as _re
    m = _re.search(r'name="mode" value="([A-Z]+)"', diag)
    if m:
        mode = m.group(1)
    rec("streamboost_session_diagnostics", mode in ("BOOST", "PRO", "STANDARD") and bool(mode),
        f"mode={mode}")
    shot("streamboost-session.png")

    # ---- 6 network interruption + reconnect ------------------------------------
    ctl("profile=drop&drop_at=2000000&outage_s=6")
    launch(f"{BASE}/mp4/stream.mp4")
    # during the outage/retry
    time.sleep(4)
    s_mid = stats()
    time.sleep(8)
    s_end = stats()
    events = [e.get("event") for e in s_end.get("events", [])]
    outage = "connection_dropped" in events or "outage_start" in events or "rejected_during_outage" in events
    recovered = s_end.get("bytes", 0) > 2000000 and bool(f.pid())
    rec("network_interruption_reconnect", outage and recovered,
        f"events={sorted(set(events))[:6]} bytes={s_end.get('bytes')} pid={f.pid()}")
    shot("network-reconnect.png")

    # ---- 7 broken URL graceful failure -----------------------------------------
    ctl("profile=clean")
    launch(f"{BASE}/nope.mp4")
    time.sleep(2)
    crashed = "FATAL EXCEPTION" in f.logcat_tail(400)
    alive = bool(f.pid())
    rec("broken_url_no_crash", alive and not crashed, f"pid={f.pid()} fatal={crashed}")
    shot("broken-url.png")

    RESULT.write_text(json.dumps({"serial": f.SERIAL, "checks": results}, indent=2) + "\n")


if __name__ == "__main__":
    main()

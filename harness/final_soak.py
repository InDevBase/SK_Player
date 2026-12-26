#!/usr/bin/env python3
"""90+ minute continuous playback soak on a local redroid emulator (release build, no debug bridge).

Usage: SK_ADB_SERIAL=localhost:5555 SK_SOAK_MIN=92 python3 harness/final_soak.py
Writes research/4.2-evidence/final-cert/soak/soak.jsonl and soak-summary.json.
"""
import hashlib
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import final_adb as f  # noqa: E402

OUT = ROOT / "research/4.2-evidence/final-cert/soak"
OUT.mkdir(parents=True, exist_ok=True)
JSONL = OUT / "soak.jsonl"
SUMMARY = OUT / "soak-summary.json"
MINUTES = float(os.environ.get("SK_SOAK_MIN", "92"))
INTERVAL = float(os.environ.get("SK_SOAK_INTERVAL", "30"))
URI = os.environ.get("SK_SOAK_URI", "content://media/external/video/media/455")


def hist_pos():
    key = "h_" + hashlib.sha256(URI.encode()).hexdigest()[:32]
    xml = f.prefs_dump("sk_positions")
    m = re.search(r'name="%s" value="(\d+)"' % key, xml)
    return int(m.group(1)) if m else -1


def ticks(p):
    raw = f.sh("cat", f"/proc/{p}/stat")
    try:
        rest = raw[raw.rfind(")") + 2:].split()
        return int(rest[11]) + int(rest[12])
    except Exception:
        return 0


def surface_frames():
    try:
        layers = [l.strip() for l in f.sh("dumpsys", "SurfaceFlinger", "--list").splitlines()
                  if l.strip() and ("skplayer" in l.lower() or "SurfaceView" in l) and
                  "com.skplayer.app" in l]
        if not layers:
            return None, None
        raw = f.sh("dumpsys", "SurfaceFlinger", "--latency", layers[0])
        ts = []
        for line in raw.splitlines()[2:]:
            parts = line.split()
            if len(parts) >= 3 and parts[1].isdigit() and int(parts[1]) > 0:
                ts.append(int(parts[1]))
        return layers[0], len(ts)
    except Exception:
        return None, None


def notif_text():
    n = f.sh("dumpsys", "notification", "--noredact")
    for line in n.splitlines():
        if "android.text=String" in line:
            return line.split("String", 1)[1].strip().strip("()")
    return ""


def main():
    f.sh("am", "force-stop", f.PKG)
    f.sh("svc", "power", "stayon", "true")
    f.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", URI,
         "-t", "video/mp4", "-n", f.MAIN)
    time.sleep(5)
    start = time.time()
    end_at = start + MINUTES * 60
    prev_ticks, prev_t = None, None
    samples = []
    crash_count = 0
    with JSONL.open("a") as fh:
        fh.write(json.dumps({"event": "start", "uri": URI, "minutes": MINUTES,
                             "t": time.strftime("%FT%TZ", time.gmtime())}) + "\n")
    while time.time() < end_at:
        p = f.pid()
        now = time.time()
        if not p:
            crash_count += 1
            fh = JSONL.open("a")
            fh.write(json.dumps({"t": time.strftime("%FT%TZ", time.gmtime()),
                                 "pid": None, "event": "process_gone"}) + "\n")
            time.sleep(INTERVAL)
            continue
        t = ticks(p)
        cpu = None
        if prev_ticks is not None and prev_t is not None and now > prev_t:
            cpu = round(((t - prev_ticks) / 100.0) / (now - prev_t) * 100.0, 1)
        prev_ticks, prev_t = t, now
        layer, frames = surface_frames()
        row = {
            "t": time.strftime("%FT%TZ", time.gmtime()),
            "elapsed_s": round(now - start, 1),
            "pid": p,
            "pos_ms": hist_pos(),
            "pss_kb": f.pss(),
            "cpu_pct": cpu,
            "surface_frames": frames,
            "notification": notif_text(),
            "fatal_in_log": False,
        }
        log = f.logcat_tail(200)
        if "FATAL EXCEPTION" in log:
            row["fatal_in_log"] = True
            crash_count += 1
        samples.append(row)
        with JSONL.open("a") as fh:
            fh.write(json.dumps(row) + "\n")
        print(json.dumps(row), flush=True)
        time.sleep(INTERVAL)
    pos = [s["pos_ms"] for s in samples if s["pos_ms"] and s["pos_ms"] > 0]
    pss = [s["pss_kb"] for s in samples if s["pss_kb"]]
    cpus = [s["cpu_pct"] for s in samples if s["cpu_pct"] is not None]
    frames = [s["surface_frames"] for s in samples if s["surface_frames"] is not None]
    gaps = [b - a for a, b in zip(pos, pos[1:])]
    summary = {
        "uri": URI,
        "planned_minutes": MINUTES,
        "samples": len(samples),
        "start": time.strftime("%FT%TZ", time.gmtime(start)),
        "end": time.strftime("%FT%TZ", time.gmtime()),
        "position_first_ms": pos[0] if pos else None,
        "position_last_ms": pos[-1] if pos else None,
        "position_advancing_samples": sum(1 for g in gaps if g > 0),
        "position_non_advancing_samples": sum(1 for g in gaps if g <= 0),
        "pss_min_kb": min(pss) if pss else None,
        "pss_max_kb": max(pss) if pss else None,
        "pss_last_kb": pss[-1] if pss else None,
        "cpu_avg_pct": round(sum(cpus) / len(cpus), 1) if cpus else None,
        "surface_frames_max": max(frames) if frames else None,
        "surface_frame_samples": frames,
        "crash_count": crash_count,
        "all_samples_alive": all(s["pid"] for s in samples),
    }
    SUMMARY.write_text(json.dumps(summary, indent=2) + "\n")
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()

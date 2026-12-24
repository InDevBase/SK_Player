#!/usr/bin/env python3
"""Long playback stability soak for SK Player (local adb device + bench server).

Starts a real network stream with StreamBoost enabled and Repeat All, then samples every
minute for the requested duration. Writes an append-only log and a final JSON summary.
"""
import argparse
import json
import re
import subprocess
import time
import urllib.request
from pathlib import Path

PKG = "com.skplayer.app.preview"
MAIN = f"{PKG}/com.skplayer.app.MainActivity"
SERVER = "http://127.0.0.1:8765"


def adb(serial, *args, timeout=30):
    try:
        return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True,
                              timeout=timeout)
    except subprocess.TimeoutExpired:
        class R:
            stdout = ""
            stderr = "timeout"
        return R()


def shell(serial, *args, timeout=30):
    return adb(serial, "shell", *args, timeout=timeout).stdout


def report(serial):
    pid = shell(serial, "pidof", PKG).strip().split()
    pid = pid[0] if pid else ""
    if not pid:
        return {}
    cmd = (f"am broadcast -a {PKG}.DEBUG --es cmd report >/dev/null; "
           f"logcat -d -t 120 --pid {pid} | grep SKSTATE | tail -1")
    line = shell(serial, cmd).strip()
    if "SKSTATE" not in line:
        return {}
    out = {}
    for m in re.finditer(r"(\w+)=([^\s]+)", line):
        out[m.group(1)] = m.group(2)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default="localhost:5555")
    ap.add_argument("--minutes", type=int, default=60)
    ap.add_argument("--interval", type=int, default=60)
    ap.add_argument("--out", default="research/4.2-evidence/stability/soak-60min.json")
    args = ap.parse_args()
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    log_path = Path(args.out).with_suffix(".log")
    shell(args.serial, "reverse", "tcp:8765", "tcp:8765")
    urllib.request.urlopen(f"{SERVER}/control?profile=clean", timeout=5).read()
    # Enable StreamBoost + clear playback history for a clean soak.
    xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
           "<map>\n    <boolean name=\"enabled\" value=\"true\" />\n</map>\n")
    shell(args.serial, "am", "force-stop", PKG)
    subprocess.run(
        ["adb", "-s", args.serial, "shell",
         f"run-as {PKG} sh -c 'mkdir -p shared_prefs; rm -f shared_prefs/sk_positions.xml; "
         "cat > shared_prefs/sk_stream_boost.xml'"],
        input=xml, text=True, capture_output=True, timeout=30)
    url = f"{SERVER}/b2bench.mp4"
    shell(args.serial, "am", "start", "-a", "android.intent.action.VIEW", "-d", url, "-n", MAIN)
    time.sleep(6)
    # Repeat All via debug bridge (single-item queue loops the clip).
    shell(args.serial, "am", "broadcast", "-a", f"{PKG}.DEBUG", "--es", "cmd", "loop:ALL")
    time.sleep(2)
    started = time.time()
    samples = []
    crashes = []
    with log_path.open("w") as fh:
        fh.write(f"soak start serial={args.serial} minutes={args.minutes} url={url}\n")
        fh.flush()
        while time.time() - started < args.minutes * 60:
            t = round(time.time() - started, 1)
            st = report(args.serial)
            pid = shell(args.serial, "pidof", PKG).strip()
            pss = ""
            m = re.search(r"TOTAL\s+(\d+)", shell(args.serial, "dumpsys", "meminfo", PKG))
            if m:
                pss = m.group(1)
            crash_lines = shell(args.serial, "logcat", "-d", "-t", "200")
            for line in crash_lines.splitlines():
                if ("FATAL EXCEPTION" in line or "ANR in com.skplayer.app.preview" in line) and line not in crashes:
                    crashes.append(line)
            entry = {
                "t_s": t, "pid": pid, "pss_kb": pss,
                "playing": st.get("playing"), "pos": st.get("livePos", st.get("pos")),
                "err": st.get("err"), "sbMode": st.get("sbMode"), "sbKind": st.get("sbKind"),
                "sbBufTarget": st.get("sbBufTarget"), "sbRebuf": st.get("sbRebuf"),
                "sbNet": st.get("sbNet"), "sbRec": st.get("sbRec"),
                "sbRescue": st.get("sbRescue"),
            }
            samples.append(entry)
            fh.write(json.dumps(entry) + "\n")
            fh.flush()
            print(json.dumps(entry), flush=True)
            if not pid:
                fh.write("process died; stopping soak\n")
                break
            remaining = args.minutes * 60 - (time.time() - started)
            time.sleep(min(args.interval, max(1, remaining)))
    alive = bool(shell(args.serial, "pidof", PKG).strip())
    advancing = []
    prev = None
    for s in samples:
        p = int(s.get("pos") or 0)
        if prev is not None and p != prev:
            advancing.append(True)
        prev = p
    summary = {
        "serial": args.serial,
        "planned_minutes": args.minutes,
        "elapsed_minutes": round((time.time() - started) / 60, 2),
        "samples": len(samples),
        "process_alive_at_end": alive,
        "position_changes_observed": len(advancing),
        "crashes": crashes,
        "max_pss_kb": max((int(s["pss_kb"]) for s in samples if s.get("pss_kb")), default=0),
        "first": samples[0] if samples else None,
        "last": samples[-1] if samples else None,
    }
    Path(args.out).write_text(json.dumps(summary, indent=2))
    print(json.dumps(summary))


if __name__ == "__main__":
    main()

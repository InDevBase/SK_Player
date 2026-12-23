#!/usr/bin/env python3
"""Profile-driven playback benchmark on a local Android device/emulator.

Runs the same URL against the local bench server under clean/throttle/drop
profiles, polls the debug report (SKSTATE), and records real observations.
"""
import argparse
import json
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request

PKG = "com.skplayer.app.preview"
MAIN = f"{PKG}/com.skplayer.app.MainActivity"
SERVER = "http://127.0.0.1:8765"


def adb(serial, *args, timeout=30):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, timeout=timeout)


def shell(serial, *args, timeout=30):
    return adb(serial, "shell", *args, timeout=timeout).stdout


def control(profile, rate_kbps=0, drop_at=0, outage_s=0):
    q = urllib.parse.urlencode({
        "profile": profile, "rate_bps": rate_kbps * 1000,
        "drop_at": drop_at, "outage_s": outage_s,
    })
    return json.loads(urllib.request.urlopen(f"{SERVER}/control?{q}", timeout=5).read())


def stats():
    return json.loads(urllib.request.urlopen(f"{SERVER}/stats", timeout=5).read())


def parse_report(line):
    out = {}
    for m in re.finditer(r"(\w+)=([^\s]+)", line):
        out[m.group(1)] = m.group(2)
    return out


def report(serial):
    pid = shell(serial, "pidof", PKG).strip().split()
    pid = pid[0] if pid else ""
    if not pid:
        return {}
    cmd = (f"am broadcast -a {PKG}.DEBUG --es cmd report >/dev/null; "
           f"logcat -d -t 120 --pid {pid} | grep SKSTATE | tail -1")
    out = shell(serial, cmd)
    line = out.strip()
    return parse_report(line) if "SKSTATE" in line else {}


def set_stream_boost(serial, enabled, pro_extended=False, pro_disk=False):
    shell(serial, "am", "force-stop", PKG)
    xml = (
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
        "<map>\n"
        f"    <boolean name=\"enabled\" value=\"{str(enabled).lower()}\" />\n"
        f"    <boolean name=\"pro_extended\" value=\"{str(pro_extended).lower()}\" />\n"
        f"    <boolean name=\"pro_disk_cache\" value=\"{str(pro_disk).lower()}\" />\n"
        "</map>\n"
    )
    subprocess.run(
        ["adb", "-s", serial, "shell",
         f"run-as {PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/sk_stream_boost.xml'"],
        input=xml, text=True, capture_output=True, timeout=30)


def reset_playback_state(serial):
    shell(serial, "am", "force-stop", PKG)
    subprocess.run(
        ["adb", "-s", serial, "shell",
         f"run-as {PKG} sh -c 'rm -f shared_prefs/sk_positions.xml shared_prefs/sk_session.xml'"],
        capture_output=True, text=True, timeout=30)


def run_profile(serial, name, profile, duration, rate_kbps=0, drop_at=0, outage_s=0, seek_at=None, stream_boost=False):
    control(profile, rate_kbps, drop_at, outage_s)
    if stream_boost:
        set_stream_boost(serial, True)
    else:
        # Existing preference file may still contain StreamBoost=true from an earlier run.
        shell(serial, "am", "force-stop", PKG)
    reset_playback_state(serial)
    url = f"{SERVER}/b2bench.mp4"
    shell(serial, "am", "start", "-a", "android.intent.action.VIEW", "-d", url,
          "-n", MAIN)
    t0 = time.time()
    samples = []
    ttf = None
    seek_t = None
    seek_sent = False
    seek_resume = None
    last_pos = -1
    stall_start = None
    stalls = 0
    stall_ms = 0
    max_pos = 0
    errors = []
    while time.time() - t0 < duration:
        now = time.time() - t0
        st = report(serial)
        if st:
            pos = int(float(st.get("livePos", st.get("pos", 0))))
            playing = st.get("playing") == "true"
            err = st.get("err", "-")
            max_pos = max(max_pos, pos)
            if playing and pos > 200 and ttf is None:
                ttf = round(now, 2)
            if err not in ("-", "") and err not in errors:
                errors.append(err)
            if seek_at and not seek_sent and pos >= seek_at:
                seek_sent = True
                seek_t = now
                shell(serial, "am", "broadcast", "-a", f"{PKG}.DEBUG", "--es", "cmd", f"seek:{seek_at + 15000}")
            if seek_sent and seek_resume is None and seek_t and pos >= seek_at + 16000:
                seek_resume = round(now - seek_t, 2)
            # A stall is playing=false (or pos frozen) while the title is not at the end.
            dur = int(float(st.get("dur", 0)))
            stalled = (not playing) and pos < max(1000, dur - 2000) and err == "-"
            if stalled:
                if stall_start is None:
                    stall_start = now
            elif stall_start is not None:
                stall_ms += int((now - stall_start) * 1000)
                stalls += 1
                stall_start = None
            samples.append({
                "t": round(now, 2), "pos": pos, "playing": playing, "err": err,
                "sb": {k: v for k, v in st.items() if k.startswith("sb")},
            })
        time.sleep(0.25)
    if stall_start is not None:
        stalls += 1
        stall_ms += int((time.time() - t0 - stall_start) * 1000)
    if seek_sent and seek_resume is None:
        st = report(serial)
        if st:
            max_pos = max(max_pos, int(float(st.get("livePos", st.get("pos", 0)))))
    pss = ""
    m = re.search(r"TOTAL\s+(\d+)", shell(serial, "dumpsys", "meminfo", PKG))
    if m:
        pss = m.group(1)
    result = {
        "profile": name,
        "duration_s": duration,
        "ttf_s": ttf,
        "max_position_ms": max_pos,
        "stall_episodes": stalls,
        "stalled_ms": stall_ms,
        "errors": errors,
        "pss_kb": pss,
        "seek_resume_s": seek_resume,
        "server": stats(),
        "last_sample": samples[-1] if samples else {},
        "samples": samples,
    }
    shell(serial, "am", "force-stop", PKG)
    return result


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default="localhost:5555")
    ap.add_argument("--out", default="research/4.2-evidence/stream-boost/bench-baseline.json")
    ap.add_argument("--apk")
    ap.add_argument("--profiles", default="clean,throttle,drop,seek")
    ap.add_argument("--stream-boost", action="store_true")
    args = ap.parse_args()
    if args.apk:
        adb(args.serial, "install", "-r", args.apk, timeout=120)
    shell(args.serial, "reverse", "tcp:8765", "tcp:8765")
    results = []
    for p in args.profiles.split(","):
        if p == "clean":
            r = run_profile(args.serial, "clean-45s", "clean", 22, stream_boost=args.stream_boost)
        elif p == "throttle":
            r = run_profile(args.serial, "throttle-65kbps-20s", "throttle", 20, rate_kbps=65, stream_boost=args.stream_boost)
        elif p == "drop":
            r = run_profile(args.serial, "outage-9s-at-1mb", "drop", 30, drop_at=1_000_000, outage_s=9, stream_boost=args.stream_boost)
        elif p == "seek":
            r = run_profile(args.serial, "seek-clean", "clean", 18, seek_at=3000, stream_boost=args.stream_boost)
        else:
            continue
        results.append(r)
        print(f"{r['profile']}: ttf={r['ttf_s']} max_pos={r['max_position_ms']} "
              f"stalls={r['stall_episodes']} stalled_ms={r['stalled_ms']} errors={r['errors']} "
              f"seek_resume={r['seek_resume_s']} pss={r['pss_kb']}")
    out = {"serial": args.serial, "results": results}
    with open(args.out, "w") as fh:
        json.dump(out, fh, indent=2)
    print("saved", args.out)


if __name__ == "__main__":
    main()

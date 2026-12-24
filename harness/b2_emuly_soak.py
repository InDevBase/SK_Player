#!/usr/bin/env python3
"""One-hour playback stability soak on the Emuly Android 16 cloud phone.

Plays the local ClipOne fixture continuously (restarting at EOS), samples process PSS/
StreamBoost diagnostics every minute, and scans for crashes/ANRs. Writes append-only log + JSON.
"""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

OUT = ROOT / "research/4.2-evidence/stability/emuly-soak-60min.json"
LOG = OUT.with_suffix(".log")
MINUTES = 60
INTERVAL = 60


def state():
    line = e.debug_state() or ""
    out = {}
    for m in re.finditer(r"(\w+)=([^\s]+)", line):
        out[m.group(1)] = m.group(2)
    return out


def pss_kb():
    txt = e.sh_out("dumpsys", "meminfo", e.PKG)
    m = re.search(r"TOTAL\s+(\d+)", txt)
    return int(m.group(1)) if m else 0


def restart():
    e.sh("am", "broadcast", "-a", e.PKG + ".DEBUG", "--es", "cmd", "open:0")
    time.sleep(1.0)
    e.sh("am", "broadcast", "-a", e.PKG + ".DEBUG", "--es", "cmd", "play")


def main():
    e.sh("am", "force-stop", "in.indevbase.doorfix")
    e.sh("svc", "power", "stayon", "true")
    e.sh("am", "force-stop", e.PKG)
    e.sh("am", "start", "-a", "android.intent.action.VIEW",
         "-d", "file:///sdcard/Movies/B2OwnerTest/ClipOne.mp4",
         "-t", "video/mp4", "-n", e.MAIN)
    end = time.time() + 25
    st = {}
    while time.time() < end:
        st = state()
        if st.get("playing") == "true":
            break
        time.sleep(1)
    started = time.time()
    samples = []
    crashes = []
    with LOG.open("w") as fh:
        fh.write(f"soak start emuly phone={e.PHONE} minutes={MINUTES} clip=ClipOne.mp4\n")
        fh.flush()
        while time.time() - started < MINUTES * 60:
            t = round(time.time() - started, 1)
            st = state()
            pid_raw = e.sh_out("pidof", e.PKG).strip().split()
            pid = pid_raw[0] if pid_raw else ""
            if not pid:
                fh.write(f"t={t} process missing; stop\n")
                fh.flush()
                break
            try:
                pos = int(float(st.get("pos") or 0))
                dur = int(float(st.get("dur") or 0))
            except Exception:
                pos, dur = 0, 0
            if st.get("playing") != "true" or (dur > 0 and pos >= dur - 600):
                restart()
                st = state()
            entry = {
                "t_s": t, "pid": pid, "pss_kb": pss_kb(),
                "playing": st.get("playing"), "pos": st.get("pos"),
                "err": st.get("err"), "decoder": st.get("decoder"),
                "kind": st.get("kind"), "sbMode": st.get("sbMode"),
                "sbKind": st.get("sbKind"), "sbBufTarget": st.get("sbBufTarget"),
                "sbRebuf": st.get("sbRebuf"), "sbNet": st.get("sbNet"),
                "sbRec": st.get("sbRec"), "sbRescue": st.get("sbRescue"),
            }
            samples.append(entry)
            fh.write(json.dumps(entry) + "\n")
            fh.flush()
            print(json.dumps(entry), flush=True)
            raw = e.sh_out("logcat", "-d", "-t", "400")
            for line in raw.splitlines():
                if ("FATAL EXCEPTION" in line or f"ANR in {e.PKG}" in line) and line not in crashes:
                    crashes.append(line)
            remaining = MINUTES * 60 - (time.time() - started)
            time.sleep(min(INTERVAL, max(1, remaining)))
    alive = bool(e.sh_out("pidof", e.PKG).strip())
    changes = 0
    prev = None
    for s in samples:
        p = int(float(s.get("pos") or 0))
        if prev is not None and p != prev:
            changes += 1
        prev = p
    summary = {
        "device": "Emuly Android 16 x86_64 phone-vivid-whale",
        "clip": "ClipOne.mp4 (20 s local H.264/AAC, restart-on-EOS)",
        "planned_minutes": MINUTES,
        "elapsed_minutes": round((time.time() - started) / 60, 2),
        "samples": len(samples),
        "process_alive_at_end": alive,
        "position_changes_observed": changes,
        "crashes": crashes,
        "max_pss_kb": max((s["pss_kb"] for s in samples), default=0),
        "first": samples[0] if samples else {},
        "last": samples[-1] if samples else {},
    }
    OUT.write_text(json.dumps(summary, indent=2) + "\n")
    print(json.dumps({k: v for k, v in summary.items() if k not in ("first", "last")}, indent=2))
    e.sh("svc", "power", "stayon", "false")


if __name__ == "__main__":
    main()

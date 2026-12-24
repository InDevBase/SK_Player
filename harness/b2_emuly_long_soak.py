#!/usr/bin/env python3
"""Genuine uninterrupted long-video soak on the Emuly Android 16 cloud phone.

Plays one 100-minute 320x180 MP4 from the hosted test URL for 90 minutes with no
manual restarts/seeks. Samples every 30 s: process PSS, SKSTATE playback position,
ExoPlayer rendered frame/audio counters, dropped frames, audio underruns, buffered
duration, rebuffer/reconnect counts, rescue state, decoder, and crash/ANR logcat.
Writes append-only JSONL + final summary JSON.
"""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

INSTALLED_SHA = "5d5ab5e247ebf144d2d326e3df4e7389d3a7bc63372ade5cb2a6d922f7c36554"
URL = "https://sk-preview.140-245-240-222.sslip.io/media/sk-soak-100min.mp4"
OUT = ROOT / "research/4.2-evidence/stability/emuly-long-soak-90min.json"
LOG = OUT.with_suffix(".jsonl")
MINUTES = 90
INTERVAL = 30


def state():
    line = e.debug_state() or ""
    d = {}
    for m in re.finditer(r"(\w+)=([^\s]+)", line):
        d[m.group(1)] = m.group(2)
    return d


def pss_kb():
    txt = e.sh_out("dumpsys", "meminfo", e.PKG)
    m = re.search(r"TOTAL\s+(\d+)", txt)
    return int(m.group(1)) if m else 0


def scan_crashes():
    raw = e.sh_out("logcat", "-d", "-t", "300")
    hits = []
    for line in raw.splitlines():
        if "FATAL EXCEPTION" in line or f"ANR in {e.PKG}" in line or "Process: com.skplayer.app.preview" in line:
            hits.append(line)
    return hits


def main():
    # Pre-start setup only: force-stop first so the old process cannot rewrite saved positions,
    # then enable Boost (non-Pro), clear old saved position, stay awake.
    e.sh("am", "force-stop", e.PKG)
    time.sleep(0.8)
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_off.xml", "shared_prefs/sk_test_entitlement.xml")
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_on.xml", "shared_prefs/sk_stream_boost.xml")
    e.sh("run-as", e.PKG, "rm", "-f", "shared_prefs/sk_positions.xml")
    e.sh("run-as", e.PKG, "rm", "-f", "shared_prefs/sk_stream_boost_diag.xml")
    e.sh("run-as", e.PKG, "rm", "-f", "shared_prefs/sk_player_p4.xml")
    e.sh("svc", "power", "stayon", "true")
    e.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", URL,
         "-t", "video/mp4", "-n", e.MAIN)
    first = {}
    for _ in range(90):
        first = state()
        if first.get("playing") == "true" and int(float(first.get("dur") or 0)) >= 5_000_000:
            break
        time.sleep(0.5)
    started = time.time()
    samples = []
    crashes = []
    with LOG.open("w") as fh:
        header = {
            "t_s": 0.0, "event": "soak_start", "url": URL, "installedApkSha": INSTALLED_SHA,
            "plannedMinutes": MINUTES, "intervalSeconds": INTERVAL,
            "initial": {k: first.get(k) for k in (
                "playing", "pos", "livePos", "dur", "decoder", "kind", "sbMode", "sbKind",
                "sbBufTarget", "sbBuf", "sbRec", "sbRescue", "sbFrames", "sbDrops",
                "sbAudBuf", "sbUnder", "sbAudOn", "sbSubCfg", "err")},
        }
        fh.write(json.dumps(header) + "\n")
        fh.flush()
        prev = None
        while time.time() - started < MINUTES * 60:
            t = round(time.time() - started, 1)
            st = state()
            pid_raw = e.sh_out("pidof", e.PKG).strip().split()
            pid = pid_raw[0] if pid_raw else ""
            if not pid:
                fh.write(json.dumps({"t_s": t, "event": "process_died"}) + "\n")
                fh.flush()
                break
            pss = pss_kb()
            hits = scan_crashes()
            for h in hits:
                if h not in crashes:
                    crashes.append(h)
            sample = {
                "t": t, "pid": pid, "pss_kb": pss, "playing": st.get("playing"),
                "pos": int(float(st.get("livePos") or st.get("pos") or 0)),
                "uiPos": int(float(st.get("pos") or 0)),
                "dur": int(float(st.get("dur") or 0)),
                "decoder": st.get("decoder"), "kind": st.get("kind"),
                "sbMode": st.get("sbMode"), "sbKind": st.get("sbKind"),
                "sbBuf": int(float(st.get("sbBuf") or 0)),
                "sbBufTarget": int(float(st.get("sbBufTarget") or 0)),
                "sbRebuf": int(float(st.get("sbRebuf") or 0)),
                "sbNet": int(float(st.get("sbNet") or 0)),
                "sbRec": int(float(st.get("sbRec") or 0)),
                "sbRescue": st.get("sbRescue"),
                "sbFrames": int(float(st.get("sbFrames") or 0)),
                "sbDrops": int(float(st.get("sbDrops") or 0)),
                "sbAudBuf": int(float(st.get("sbAudBuf") or 0)),
                "sbUnder": int(float(st.get("sbUnder") or 0)),
                "sbAudOn": st.get("sbAudOn"),
                "err": st.get("err"),
                "frames_delta": 0 if prev is None else int(float(st.get("sbFrames") or 0)) - prev["sbFrames"],
                "aud_delta": 0 if prev is None else int(float(st.get("sbAudBuf") or 0)) - prev["sbAudBuf"],
                "pos_delta": 0 if prev is None else int(float(st.get("livePos") or st.get("pos") or 0)) - prev["pos"],
                "drops_delta": 0 if prev is None else int(float(st.get("sbDrops") or 0)) - prev["sbDrops"],
                "rebuf_delta": 0 if prev is None else int(float(st.get("sbRebuf") or 0)) - prev["sbRebuf"],
                "underrun_delta": 0 if prev is None else int(float(st.get("sbUnder") or 0)) - prev["sbUnder"],
            }
            samples.append(sample)
            fh.write(json.dumps(sample) + "\n")
            fh.flush()
            prev = sample
            print(json.dumps(sample), flush=True)
            if sample["playing"] != "true":
                fh.write(json.dumps({"t": t, "event": "not_playing", "state": st}) + "\n")
                fh.flush()
                # Do NOT restart; record the interruption and keep observing until deadline.
            remaining = MINUTES * 60 - (time.time() - started)
            time.sleep(min(INTERVAL, max(1, remaining)))
    alive = bool(e.sh_out("pidof", e.PKG).strip())
    final = state()
    e.shot(str(ROOT / "research/4.2-evidence/stability/emuly-long-soak-end.png"))
    summary = {
        "device": "Emuly Android 16 x86_64 phone-vivid-whale",
        "url": URL, "installedApkSha": INSTALLED_SHA,
        "planned_minutes": MINUTES, "elapsed_minutes": round((time.time() - started) / 60, 2),
        "samples": len(samples), "process_alive_at_end": alive,
        "crashes": crashes,
        "all_samples_playing": all(s["playing"] == "true" for s in samples),
        "not_playing_count": sum(1 for s in samples if s["playing"] != "true"),
        "frame_progress_samples": sum(1 for s in samples if s["frames_delta"] > 0),
        "audio_progress_samples": sum(1 for s in samples if s["aud_delta"] > 0),
        "position_progress_samples": sum(1 for s in samples if s["pos_delta"] > 0),
        "total_frames_delta": sum(max(0, s["frames_delta"]) for s in samples),
        "total_drops_delta": sum(max(0, s["drops_delta"]) for s in samples),
        "total_audio_buffers_delta": sum(max(0, s["aud_delta"]) for s in samples),
        "total_underruns": max((s["sbUnder"] for s in samples), default=0),
        "total_rebuffers": max((s["sbRebuf"] for s in samples), default=0),
        "max_pss_kb": max((s["pss_kb"] for s in samples), default=0),
        "min_pss_kb": min((s["pss_kb"] for s in samples), default=0),
        "first": samples[0] if samples else {},
        "last": samples[-1] if samples else {},
        "final_state": {k: final.get(k) for k in (
            "playing", "pos", "livePos", "dur", "decoder", "kind", "sbMode", "sbKind",
            "sbBuf", "sbBufTarget", "sbRebuf", "sbNet", "sbRec", "sbRescue",
            "sbFrames", "sbDrops", "sbAudBuf", "sbUnder", "sbAudOn", "sbSubCfg", "err")},
    }
    OUT.write_text(json.dumps(summary, indent=2) + "\n")
    print(json.dumps({k: v for k, v in summary.items() if k not in ("first", "last")}, indent=2))
    e.sh("svc", "power", "stayon", "false")


if __name__ == "__main__":
    main()

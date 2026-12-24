#!/usr/bin/env python3
"""High-bitrate (1080p, ~12 Mbps) local vs network playback benchmark on Emuly.

Samples 1 s: startup TTFP, rendered frames/fps, dropped frames, audio underruns,
buffering, A/V sync drift telemetry, PSS memory and process CPU% from /proc/pid/stat.
"""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

OUT = ROOT / "research/4.2-evidence/bench"
OUT.mkdir(parents=True, exist_ok=True)
NET = "https://sk-preview.140-245-240-222.sslip.io/media-test/highbitrate_1080p_12M.mp4"
LOCAL = "file:///sdcard/Movies/B2OwnerTest/highbitrate45_1080p_12M.mp4"


def state():
    line = e.debug_state() or ""
    return {m.group(1): m.group(2) for m in re.finditer(r"(\w+)=([^\s]+)", line)}


def pss_kb():
    m = re.search(r"TOTAL\s+(\d+)", e.sh_out("dumpsys", "meminfo", e.PKG))
    return int(m.group(1)) if m else 0


def cpu_ticks(pid):
    raw = e.sh_out("cat", f"/proc/{pid}/stat")
    try:
        rest = raw[raw.rfind(")") + 2:].split()
        return int(rest[11]) + int(rest[12])  # utime + stime fields 14,15 overall
    except Exception:
        return 0


def run(label, uri, mime="video/*", seconds=5):
    e.sh("am", "force-stop", e.PKG)
    time.sleep(0.3)
    e.sh("run-as", e.PKG, "rm", "-f", "shared_prefs/sk_positions.xml")
    e.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", uri, "-t", mime, "-n", e.MAIN)
    t0 = time.time()
    st = {}
    ttfp = None
    while time.time() - t0 < 20:
        st = state()
        if st.get("playing") == "true" and int(float(st.get("dur") or 0)) > 0:
            ttfp = round(time.time() - t0, 2)
            break
        if st.get("err") not in (None, "-"):
            break
        time.sleep(0.35)
    pid = e.sh_out("pidof", e.PKG).strip().split()
    pid = pid[0] if pid else ""
    samples = []
    prev_cpu = cpu_ticks(pid) if pid else 0
    prev_t = time.time()
    for _ in range(seconds):
        time.sleep(0.8)
        now = time.time()
        s = state()
        ticks = cpu_ticks(pid) if pid else 0
        cpu_pct = round(((ticks - prev_cpu) / 100.0) / max(0.1, now - prev_t) * 100.0, 1)
        prev_cpu, prev_t = ticks, now
        samples.append({
            "t": round(now - t0, 2),
            "playing": s.get("playing"), "pos": s.get("livePos", s.get("pos")),
            "frames": int(float(s.get("sbFrames") or 0)),
            "drops": int(float(s.get("sbDrops") or 0)),
            "under": int(float(s.get("sbUnder") or 0)),
            "audbuf": int(float(s.get("sbAudBuf") or 0)),
            "buf": int(float(s.get("sbBuf") or 0)),
            "rebuf": int(float(s.get("sbRebuf") or 0)),
            "syncAvg": s.get("sbSyncAvgMs"), "syncMax": s.get("sbSyncMaxMs"),
            "syncN": s.get("sbSyncN"),
            "decoder": s.get("decoder"), "kind": s.get("kind"),
            "pss_kb": pss_kb(), "cpu_pct": cpu_pct,
        })
    last = state()
    first, fin = samples[0], samples[-1]
    duration_s = max(0.1, samples[-1]["t"] - samples[0]["t"]) if len(samples) > 1 else 0.1
    res = {
        "label": label, "uri": uri, "ttfp_s": ttfp,
        "decoder": last.get("decoder"), "kind": last.get("kind"),
        "vid": last.get("sbVid"), "err": last.get("err"),
        "frame_gain": fin["frames"] - first["frames"],
        "measured_fps": round((fin["frames"] - first["frames"]) / duration_s, 1),
        "drop_gain": fin["drops"] - first["drops"],
        "under_total": fin["under"],
        "rebuf_total": fin["rebuf"],
        "playing_fraction": round(sum(1 for x in samples if x["playing"] == "true") / len(samples), 2),
        "pss_avg_kb": round(sum(x["pss_kb"] for x in samples) / len(samples)),
        "pss_max_kb": max(x["pss_kb"] for x in samples),
        "cpu_avg_pct": round(sum(x["cpu_pct"] for x in samples) / len(samples), 1),
        "cpu_max_pct": max(x["cpu_pct"] for x in samples),
        "buf_min_ms": min(x["buf"] for x in samples),
        "buf_avg_ms": round(sum(x["buf"] for x in samples) / len(samples)),
        "sync_avg_ms": last.get("sbSyncAvgMs"), "sync_max_ms": last.get("sbSyncMaxMs"),
        "sync_n": last.get("sbSyncN"),
        "samples": samples,
    }
    print(json.dumps({k: v for k, v in res.items() if k != "samples"}), flush=True)
    return res


def main():
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_off.xml", "shared_prefs/sk_test_entitlement.xml")
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_off.xml", "shared_prefs/sk_stream_boost.xml")
    rows = []
    for kind, uri, mime in (("local", LOCAL, "video/mp4"), ("network", NET, "video/*")):
        got = 0
        for attempt in range(4):
            if got >= 2:
                break
            row = run(f"{kind}_run{got+1}", uri, mime)
            if row["ttfp_s"] is not None and row["frame_gain"] > 30:
                rows.append(row)
                got += 1
    (OUT / "highbitrate.json").write_text(json.dumps(rows, indent=2) + "\n")
    with (OUT / "highbitrate.tsv").open("w") as fh:
        cols = ["label", "ttfp_s", "measured_fps", "frame_gain", "drop_gain", "under_total",
                "rebuf_total", "playing_fraction", "pss_avg_kb", "pss_max_kb",
                "cpu_avg_pct", "cpu_max_pct", "buf_min_ms", "buf_avg_ms",
                "sync_avg_ms", "sync_max_ms", "decoder", "vid"]
        fh.write("\t".join(cols) + "\n")
        for r in rows:
            fh.write("\t".join(str(r.get(c)) for c in cols) + "\n")


if __name__ == "__main__":
    main()

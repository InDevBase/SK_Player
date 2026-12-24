#!/usr/bin/env python3
"""4K playback diagnostics on Emuly: network vs local, high vs low bitrate."""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

OUT = ROOT / "research/4.2-evidence/compat"


def state():
    line = e.debug_state() or ""
    return {m.group(1): m.group(2) for m in re.finditer(r"(\w+)=([^\s]+)", line)}


def run(label, uri, mime="video/*", seconds=9):
    e.sh("am", "force-stop", e.PKG)
    time.sleep(0.3)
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
        time.sleep(0.4)
    samples = []
    for _ in range(seconds):
        time.sleep(0.8)
        s = state()
        samples.append({
            "playing": s.get("playing"), "pos": s.get("livePos", s.get("pos")),
            "frames": int(float(s.get("sbFrames") or 0)),
            "drops": int(float(s.get("sbDrops") or 0)),
            "under": int(float(s.get("sbUnder") or 0)),
            "audbuf": int(float(s.get("sbAudBuf") or 0)),
            "buf": int(float(s.get("sbBuf") or 0)),
            "rebuf": int(float(s.get("sbRebuf") or 0)),
            "rescue": s.get("sbRescue"),
        })
    last = state()
    res = {
        "label": label, "uri": uri, "ttfp_s": ttfp,
        "decoder": last.get("decoder"), "kind": last.get("kind"),
        "vid": last.get("sbVid"), "err": last.get("err"),
        "first": samples[0] if samples else {}, "last": samples[-1] if samples else {},
        "frame_gain": (samples[-1]["frames"] - samples[0]["frames"]) if len(samples) > 1 else 0,
        "drop_gain": (samples[-1]["drops"] - samples[0]["drops"]) if len(samples) > 1 else 0,
        "under_total": samples[-1]["under"] if samples else 0,
        "rebuf_total": samples[-1]["rebuf"] if samples else 0,
        "playing_fraction": round(sum(1 for s in samples if s["playing"] == "true") / max(1, len(samples)), 2),
        "sync_n": last.get("sbSyncN"), "sync_avg": last.get("sbSyncAvgMs"),
        "sync_max": last.get("sbSyncMaxMs"),
    }
    print(json.dumps(res), flush=True)
    return res


def main():
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_off.xml", "shared_prefs/sk_test_entitlement.xml")
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_off.xml", "shared_prefs/sk_stream_boost.xml")
    base = "https://sk-preview.140-245-240-222.sslip.io/media-test/"
    local = "file:///sdcard/Movies/B2OwnerTest/"
    rows = [
        run("4k_high_network", base + "h264_4k.mp4"),
        run("4k_high_local", local + "h264_4k.mp4", "video/mp4"),
        run("4k_low_network", base + "h264_4k_low.mp4"),
        run("4k_low_local", local + "h264_4k_low.mp4", "video/mp4"),
    ]
    (OUT / "4k.json").write_text(json.dumps(rows, indent=2) + "\n")


if __name__ == "__main__":
    main()

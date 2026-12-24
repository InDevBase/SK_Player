#!/usr/bin/env python3
"""Advanced media compatibility matrix on Emuly Android 16.

Plays each fixture URL through SK Player's real Player4Activity, records decoder /
format / frames / drops / audio / A/V-sync / buffering state, and probes seek.
Results are truthful: unsupported emulator codecs are recorded FAIL with the real
error, never reported as supported.
"""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

BASE_URL = "https://sk-preview.140-245-240-222.sslip.io/media-test/"
OUT = ROOT / "research/4.2-evidence/compat"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)

FIXTURES = [
    ("h264_720p", "h264_720p.mp4", "H.264 720p MP4"),
    ("h264_1080p", "h264_1080p.mp4", "H.264 1080p MP4"),
    ("h264_4k", "h264_4k.mp4", "H.264 4K MP4"),
    ("hevc_1080p", "hevc_1080p.mp4", "HEVC 1080p MP4"),
    ("vp9_720p", "vp9_720p.webm", "VP9 720p WebM"),
    ("av1_720p", "av1_720p.webm", "AV1 720p WebM"),
    ("h264_mkv", "h264_mkv.mkv", "H.264 MKV"),
    ("hdr10_hevc", "hdr10_hevc_720p.mp4", "HEVC Main10 HDR10 720p MP4"),
    ("multiaudio_subs", "multiaudio_subs.mkv", "H.264 MKV multi-audio + multi-subtitle"),
    ("highbitrate_1080p", "highbitrate_1080p_12M.mp4", "H.264 1080p 12 Mbps MP4"),
]


def state():
    line = e.debug_state() or ""
    return {m.group(1): m.group(2) for m in re.finditer(r"(\w+)=([^\s]+)", line)}


def run_one(key, file, desc):
    url = BASE_URL + file
    e.sh("am", "force-stop", e.PKG)
    time.sleep(0.3)
    e.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", url,
         "-t", "video/*", "-n", e.MAIN)
    t0 = time.time()
    st = {}
    playing_at = None
    failed = False
    while time.time() - t0 < 22:
        st = state()
        if st.get("playing") == "true" and int(float(st.get("dur") or 0)) > 0:
            playing_at = round(time.time() - t0, 2)
            break
        if st.get("err") not in (None, "-") or st.get("sbRescue") == "failed":
            failed = True
            break
        time.sleep(0.5)
    time.sleep(1.5)
    st = state()
    # Seek probe if playing
    seek_ok = None
    if st.get("playing") == "true":
        before = int(float(st.get("livePos") or st.get("pos") or 0))
        e.sh("am", "broadcast", "-a", e.PKG + ".DEBUG", "--es", "cmd", "seek:2000")
        time.sleep(1.2)
        after_st = state()
        after = int(float(after_st.get("livePos") or after_st.get("pos") or 0))
        seek_ok = after >= 1500 and after_st.get("playing") == "true"
        st = after_st
    ok = bool(st.get("playing") == "true" and int(float(st.get("sbFrames") or 0)) > 0)
    shot = SCREENS / f"{key}.png"
    e.shot(str(shot))
    row = {
        "key": key, "desc": desc, "url": url,
        "result": "PASS" if ok else "FAIL",
        "ttfp_s": playing_at,
        "playing": st.get("playing"), "pos": st.get("livePos", st.get("pos")),
        "dur": st.get("dur"), "err": st.get("err"), "sbRescue": st.get("sbRescue"),
        "sbRec": st.get("sbRec"), "decoder": st.get("decoder"), "kind": st.get("kind"),
        "vid": st.get("sbVid"), "vidMime": st.get("sbVidMime"), "color": st.get("sbColor"),
        "sbFrames": st.get("sbFrames"), "sbDrops": st.get("sbDrops"),
        "sbAudBuf": st.get("sbAudBuf"), "sbUnder": st.get("sbUnder"),
        "sbAudOn": st.get("sbAudOn"), "tracks": st.get("tracks"),
        "sbSyncN": st.get("sbSyncN"), "sbSyncAvgMs": st.get("sbSyncAvgMs"),
        "sbSyncMaxMs": st.get("sbSyncMaxMs"),
        "sbBuf": st.get("sbBuf"), "sbBufTarget": st.get("sbBufTarget"),
        "seek_ok": seek_ok, "failed_flag": failed,
        "screenshot": str(shot.relative_to(ROOT)),
    }
    print(json.dumps(row), flush=True)
    return row


def main():
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_off.xml", "shared_prefs/sk_test_entitlement.xml")
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_off.xml", "shared_prefs/sk_stream_boost.xml")
    rows = []
    for key, file, desc in FIXTURES:
        try:
            rows.append(run_one(key, file, desc))
        except Exception as ex:
            rows.append({"key": key, "desc": desc, "result": "ERROR", "error": str(ex)})
            print("ERROR", key, ex, flush=True)
    summary = {
        "device": "Emuly Android 16 x86_64 phone-vivid-whale",
        "results": rows,
        "pass": sum(1 for r in rows if r.get("result") == "PASS"),
        "fail": sum(1 for r in rows if r.get("result") != "PASS"),
    }
    (OUT / "matrix.json").write_text(json.dumps(summary, indent=2) + "\n")
    with (OUT / "matrix.tsv").open("w") as fh:
        cols = ["key", "result", "ttfp_s", "decoder", "kind", "vid", "vidMime", "color",
                "sbFrames", "sbDrops", "sbAudBuf", "sbUnder", "sbSyncAvgMs", "sbSyncMaxMs",
                "dur", "seek_ok", "err", "sbRescue"]
        fh.write("\t".join(cols) + "\n")
        for r in rows:
            fh.write("\t".join(str(r.get(c)) for c in cols) + "\n")
    print("SUMMARY", summary["pass"], "PASS", summary["fail"], "FAIL")


if __name__ == "__main__":
    main()

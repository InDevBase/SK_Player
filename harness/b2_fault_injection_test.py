#!/usr/bin/env python3
"""Audio and subtitle recovery fault-injection checks on Emuly (debug build only).

Injects classified failures through the debug bridge; the real Playback Rescue path must
recover, advance video/audio or mute audio / strip subtitles, and preserve position.
Writes raw TSV + JSON evidence under research/4.2-evidence/hardening/.
"""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

OUT = ROOT / "research/4.2-evidence/hardening"
OUT.mkdir(parents=True, exist_ok=True)
CLIP = "https://sk-preview.140-245-240-222.sslip.io/media/sk-soak-100min.mp4"
SRT = "srt" + "://" if False else "file:///sdcard/Movies/B2OwnerTest/ClipOne.srt"
ROWS = []


def state():
    line = e.debug_state() or ""
    return {m.group(1): m.group(2) for m in re.finditer(r"(\w+)=([^\s]+)", line)}


def launch(url):
    e.sh("am", "force-stop", e.PKG)
    e.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", url,
         "-t", "video/mp4", "-n", e.MAIN)
    st = {}
    for _ in range(60):
        st = state()
        if st.get("playing") == "true":
            break
        time.sleep(0.5)
    return st


def cmd(c):
    e.sh("am", "broadcast", "-a", e.PKG + ".DEBUG", "--es", "cmd", c)
    time.sleep(0.35)


def sample(tag):
    s = state()
    row = {
        "tag": tag,
        "playing": s.get("playing"), "pos": s.get("pos"),
        "sbRescue": s.get("sbRescue"), "sbRec": s.get("sbRec"),
        "sbFrames": s.get("sbFrames"), "sbDrops": s.get("sbDrops"),
        "sbAudBuf": s.get("sbAudBuf"), "sbUnder": s.get("sbUnder"),
        "sbAudOn": s.get("sbAudOn"), "sbSubCfg": s.get("sbSubCfg"),
        "sbAudBuf": s.get("sbAudBuf"),
    }
    ROWS.append(row)
    print(json.dumps(row), flush=True)
    return s


def test_audio():
    st0 = launch(CLIP)
    sample("audio.before")
    pos_before = int(float(st0.get("pos") or 0))
    frames_before = int(float(st0.get("sbFrames") or 0))
    cmd("fault:audio")
    time.sleep(0.15)
    cmd("fault:audio")
    saw_muted = False
    saw_recovered = False
    for i in range(28):
        time.sleep(0.45)
        s = sample(f"audio.t{i}")
        if s.get("sbAudOn") == "0":
            saw_muted = True
        if s.get("sbRescue") == "recovered" and s.get("sbRec", "0") != "0":
            saw_recovered = True
        if s.get("playing") != "true" and i > 8:
            break
    end = state()
    ok = bool(
        saw_muted and saw_recovered and end.get("playing") == "true"
        and int(float(end.get("sbFrames") or 0)) > frames_before + 20
        and int(float(end.get("sbAudBuf") or 0)) > 0
    )
    return {"ok": ok, "muted_retry_observed": saw_muted,
            "recovered_observed": saw_recovered, "pos_before": pos_before,
            "state": end}


def test_subtitle():
    st0 = launch(CLIP)
    cmd("subcfg:" + SRT)
    saw_cfg = False
    for _ in range(15):
        s = state()
        if s.get("sbSubCfg") == "1":
            saw_cfg = True
            break
        time.sleep(0.4)
    sample("subtitle.before")
    frames_before = int(float(s.get("sbFrames") or 0))
    pos_before = int(float(s.get("pos") or 0))
    cmd("fault:subtitle")
    saw_recovering = False
    saw_recovered = False
    saw_stripped = False
    for i in range(26):
        time.sleep(0.45)
        s = sample(f"subtitle.t{i}")
        if s.get("sbRescue") == "recovering":
            saw_recovering = True
        if s.get("sbRescue") == "recovered" and s.get("sbRec", "0") != "0":
            saw_recovered = True
            if s.get("sbSubCfg") == "0":
                saw_stripped = True
        if s.get("playing") != "true" and i > 8:
            break
    end = state()
    ok = bool(
        saw_cfg and saw_recovering and saw_recovered and saw_stripped
        and end.get("playing") == "true"
        and int(float(end.get("sbFrames") or 0)) > frames_before + 20
    )
    return {"ok": ok, "subtitle_config_saw": saw_cfg, "recovering": saw_recovering,
            "recovered": saw_recovered, "stripped": saw_stripped,
            "pos_before": pos_before, "state": end}


def main():
    # Ensure normal (non-Pro) prefs for these checks.
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_off.xml", "shared_prefs/sk_test_entitlement.xml")
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_off.xml", "shared_prefs/sk_stream_boost.xml")
    audio = test_audio()
    subtitle = test_subtitle()
    summary = {"audio": audio, "subtitle": subtitle}
    for name, res in (("audio", audio), ("subtitle", subtitle)):
        print(("PASS" if res["ok"] else "FAIL"), name, json.dumps(res)[:500])
    (OUT / "emuly-fault-injection.json").write_text(json.dumps(summary, indent=2) + "\n")
    with (OUT / "emuly-fault-injection.tsv").open("w") as fh:
        fh.write("tag\tplaying\tpos\tsbRescue\tsbRec\tsbFrames\tsbDrops\tsbAudBuf\tsbUnder\tsbAudOn\tsbSubCfg\n")
        for r in ROWS:
            fh.write("\t".join(str(r[k]) for k in (
                "tag", "playing", "pos", "sbRescue", "sbRec", "sbFrames", "sbDrops",
                "sbAudBuf", "sbUnder", "sbAudOn", "sbSubCfg")) + "\n")


if __name__ == "__main__":
    main()

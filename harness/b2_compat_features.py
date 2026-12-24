#!/usr/bin/env python3
"""Feature compatibility checks on Emuly: multi-audio, subtitle rendering, PiP,
background playback and decoder fallback. Writes JSON + screenshots."""
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

BASE = "https://sk-preview.140-245-240-222.sslip.io/media-test/"
OUT = ROOT / "research/4.2-evidence/compat"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)


def state():
    line = e.debug_state() or ""
    return {m.group(1): m.group(2) for m in re.finditer(r"(\w+)=([^\s]+)", line)}


def cmd(c, wait=0.5):
    e.sh("am", "broadcast", "-a", e.PKG + ".DEBUG", "--es", "cmd", c)
    time.sleep(wait)


def launch(file, wait=20):
    e.sh("am", "force-stop", e.PKG)
    time.sleep(0.3)
    e.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", BASE + file,
         "-t", "video/*", "-n", e.MAIN)
    t0 = time.time()
    st = {}
    while time.time() - t0 < wait:
        st = state()
        if st.get("playing") == "true":
            break
        time.sleep(0.5)
    return st


def nodes_text():
    return [(n.get("text") or "", n.get("desc") or "", n.get("tap")) for n in e.nodes()
            if (n.get("text") or "").strip() or (n.get("desc") or "").strip()]


def results():
    out = {}

    # --- multi-audio switching, subtitles ---
    st = launch("multiaudio_subs.mkv")
    out["multiaudio_start"] = {k: st.get(k) for k in
                               ("playing", "tracks", "decoder", "sbVid", "sbFrames")}
    cmd("dialog:audio")
    time.sleep(0.8)
    audio_nodes = nodes_text()
    out["audio_dialog"] = [t for t, d, _ in audio_nodes][:12]
    # Select the Spanish AAC row when present.
    spanish = e.find(contains="Spanish") or e.find(contains="spa")
    switched = False
    if spanish:
        e.tap_node(spanish)
        switched = True
        time.sleep(0.8)
    st_after = state()
    out["audio_switch"] = {"selected": switched, "playing": st_after.get("playing"),
                           "pos": st_after.get("livePos"), "audio_decoder": st_after.get("sbAudBuf")}
    e.shot(str(SCREENS / "multiaudio_dialog.png"))
    cmd("dialog:subtitle")
    time.sleep(0.8)
    sub_nodes = nodes_text()
    out["subtitle_dialog"] = [t for t, d, _ in sub_nodes][:12]
    eng = e.find(contains="English") or e.find(contains="SRT")
    sub_selected = False
    if eng:
        e.tap_node(eng)
        sub_selected = True
        time.sleep(0.4)
    cmd("seek:0", 0.8)
    time.sleep(0.8)
    st_sub = state()
    out["subtitle_select"] = {"selected": sub_selected, "playing": st_sub.get("playing"),
                              "tracks": st_sub.get("tracks"), "pos": st_sub.get("livePos")}
    e.shot(str(SCREENS / "subtitle_rendered.png"))
    cmd("closedialog")

    # --- PiP ---
    st = launch("h264_720p.mp4")
    cmd("pip", 1.2)
    acts = e.sh_out("dumpsys", "activity", "activities")
    pip_in = ("pinned=true" in acts or "mInPictureInPictureMode=true" in acts
              or "PictureInPicture" in acts)
    out["pip"] = {"entered": pip_in, "playing": state().get("playing"),
                  "window": [l.strip() for l in acts.splitlines()
                             if "pinned=" in l or "topResumedActivity" in l][:3]}
    e.shot(str(SCREENS / "pip.png"))
    e.sh("input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.8)

    # --- background playback ---
    st = launch("h264_720p.mp4")
    cmd("bg:on", 0.5)
    bg_before = {}
    for _ in range(14):
        time.sleep(0.8)
        bg_before = state()
        if bg_before.get("owner") == "process" and bg_before.get("playing") == "true":
            break
    e.sh("input", "keyevent", "KEYCODE_HOME")
    time.sleep(3.0)
    svc = e.sh_out("dumpsys", "activity", "services", e.PKG)
    bg_after = state()
    out["background"] = {
        "before_owner": bg_before.get("owner"), "before_playing": bg_before.get("playing"),
        "service_present": "Player4NotificationService" in svc,
        "service_foreground": "isForeground=true" in svc or "foreground" in svc.lower(),
        "after_playing_via_bridge": bg_after.get("playing"),
        "after_pos": bg_after.get("livePos"),
        "after_owner": bg_after.get("owner"),
        "service_lines": [l.strip() for l in svc.splitlines() if "Player4" in l or "isForeground" in l][:4],
    }
    e.shot(str(SCREENS / "background.png"))
    # Bring the screen back without changing playback; stop background after check.
    e.sh("am", "start", "-n", e.MAIN)
    time.sleep(1.5)
    cmd("bg:off", 0.5)

    # --- decoder fallback (debug fault injection) ---
    st = launch("h264_1080p.mp4")
    dec_before = {"decoder": st.get("decoder"), "kind": st.get("kind")}
    frames_before = int(float(st.get("sbFrames") or 0))
    cmd("fault:decoder")
    dec_after = {}
    for _ in range(24):
        time.sleep(0.45)
        s = state()
        dec_after = {k: s.get(k) for k in
                     ("playing", "decoder", "kind", "sbRescue", "sbRec", "sbFrames", "sbSyncN")}
        if s.get("sbRescue") == "recovered" and s.get("sbRec", "0") != "0":
            break
    out["decoder_fallback"] = {
        "before": dec_before, "after": dec_after,
        "frames_before": frames_before,
        "frames_after": int(float(dec_after.get("sbFrames") or 0)),
        "ok": bool(dec_after.get("playing") == "true" and dec_after.get("kind") == "software"
                   and dec_after.get("sbRec", "0") != "0"),
    }
    e.shot(str(SCREENS / "decoder_fallback.png"))
    return out


def main():
    e.sh("pm", "grant", e.PKG, "android.permission.POST_NOTIFICATIONS")
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_off.xml", "shared_prefs/sk_test_entitlement.xml")
    e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_off.xml", "shared_prefs/sk_stream_boost.xml")
    out = results()
    (OUT / "features.json").write_text(json.dumps(out, indent=2) + "\n")
    print(json.dumps(out, indent=2))


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Emuly Android 16 hardening tests: software-decoder preference, real HLS/DASH/MP4/live,
seek/resume history, and optional network interruption/reconnect."""
import argparse
import json
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

OUT = ROOT / "research/4.2-evidence/hardening"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)
RESULTS = []

STREAMS = [
    ("hls-vod", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", True),
    ("dash-vod", "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd", True),
    ("mp4-direct", "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4", True),
    ("hls-live", "https://demo.unified-streaming.com/k8s/live/stable/live.isml/.m3u8", False),
]


def record(name, ok, detail):
    status = "PASS" if ok else "FAIL"
    RESULTS.append({"status": status, "name": name, "detail": detail})
    print(f"  {status} {name} ({detail})", flush=True)


def st():
    return e.debug_state()


def parse_state(line):
    import re
    return {m.group(1): m.group(2) for m in re.finditer(r"(\w+)=([^\s]+)", line)}


def current_state():
    line = e.debug_state()
    return parse_state(line) if line else {}


def wait_state(predicate, timeout=25.0):
    end = time.time() + timeout
    last = {}
    while time.time() < end:
        last = current_state()
        if last and predicate(last):
            return last, True
        time.sleep(0.6)
    return last, False


def launch_url(url):
    e.sh("am", "force-stop", e.PKG)
    e.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", url, "-n", e.MAIN)


def grant_and_home(timeout=15):
    e.sh("am", "force-stop", "in.indevbase.doorfix")
    e.sh("pm", "clear", e.PKG)
    e.sh("am", "start", "-n", e.MAIN)
    if e.wait_text("Grant access", 5):
        e.tap("Grant access")
        if e.wait_text("Allow all", 10):
            e.tap("Allow all", settle=0.5)
    return bool(e.wait_text("SK Player", timeout) or e.wait_text("Home", timeout))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-interrupt", action="store_true")
    args = ap.parse_args()
    tsv = OUT / "emuly-stream-mix.tsv"
    rec = e.req("POST", f"/v1/phones/{e.PHONE}/recording/start", {"max_s": 420, "timeline": True})
    e.mark("Emuly hardening stream matrix start")
    try:
        if not grant_and_home():
            raise AssertionError("permission/home not ready")

        # ── Software decoder preference regression ───────────────────────────
        e.sh("am", "force-stop", "in.indevbase.doorfix")
        e.tap(desc="Open B2OwnerTest, 2 videos")
        e.wait_text("ClipOne.mp4", 8)
        play_node = (e.find(desc="Play ClipOne.mp4") or e.find(desc="Resume ClipOne.mp4")
                     or e.find(desc="Replay ClipOne.mp4"))
        if not play_node:
            raise AssertionError("ClipOne play action missing")
        e.tap_node(play_node)
        wait_state(lambda s: s.get("playing") == "true" and int(float(s.get("dur", 0))) > 0, 15)
        time.sleep(1.5)
        base = current_state()
        base_decoder = base.get("decoder")
        base_kind = base.get("kind")
        # Open the player Settings sheet and toggle "Prefer software decoder".
        e.sh_out("am", "broadcast", "-a", f"{e.PKG}.DEBUG", "--es", "cmd", "dialog:settings")
        time.sleep(1.2)
        target = None
        for _ in range(4):
            for n in e.nodes():
                txt = (n.get("text") or "") + " " + (n.get("desc") or "")
                if "prefer software decoder" in txt.lower():
                    target = n
                    break
            if target:
                break
            e.sh("input", "swipe", "360", "1050", "360", "450", "300")
            time.sleep(0.5)
        toggled = False
        if target:
            e.tap_node(target)
            toggled = True
            time.sleep(4.0)
            after, ok = wait_state(
                lambda s: s.get("playing") == "true" and s.get("decoder") not in (None, "none"),
                15,
            )
            e.sh_out("am", "broadcast", "-a", f"{e.PKG}.DEBUG", "--es", "cmd", "dialog:settings")
        else:
            after = {}
        sw_decoder = after.get("decoder")
        sw_kind = after.get("kind")
        record(
            "software-decoder-preference",
            bool(base_kind == "hardware" and toggled and sw_kind == "software" and sw_decoder != base_decoder),
            f"default={base_decoder}/{base_kind} toggled={toggled} after={sw_decoder}/{sw_kind}",
        )
        e.shot(str(SCREENS / "emuly-decoder-toggle.png"))
        e.sh("input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)
        # Dismiss any leftover dialog / return to home.
        for _ in range(2):
            if e.find(text="Home"):
                break
            e.sh("input", "keyevent", "KEYCODE_BACK")
            time.sleep(0.5)

        # ── Enable StreamBoost via the real Network UI ───────────────────────
        e.tap(text="Network")
        e.wait_text("Stream any link", 8)
        sw = e.find(desc="StreamBoost", cls_not="TextView")
        if sw and "checked" not in sw.get("flags", []):
            e.tap_node(sw)
            time.sleep(0.6)
        boost_enabled = 'name="enabled" value="true"' in e.pref_text("sk_stream_boost.xml")
        record("streamboost-enabled-for-streams", boost_enabled, "StreamBoost pref true before stream tests")

        # ── Real streams ─────────────────────────────────────────────────────
        stream_results = []
        for name, url, is_vod in STREAMS:
            e.mark(f"Real stream {name}")
            t0 = time.time()
            launch_url(url)
            state, ok = wait_state(
                lambda s: s.get("playing") == "true" and (
                    int(float(s.get("dur", 0))) > 0 or int(float(s.get("livePos", 0))) > 500
                ) and s.get("err") == "-",
                timeout=30,
            )
            ttf = round(time.time() - t0, 2) if ok else None
            time.sleep(1.2)
            state = current_state() or state
            pos_before = int(float(state.get("livePos", 0)))
            dur = int(float(state.get("dur", 0)))
            seek_ok = False
            if ok and is_vod and dur > 5000:
                e.sh_out("am", "broadcast", "-a", f"{e.PKG}.DEBUG", "--es", "cmd", "seek:3000")
                time.sleep(2.5)
                after_seek = current_state()
                pos_after = int(float(after_seek.get("livePos", 0)))
                seek_ok = pos_after >= 2800 and after_seek.get("playing") == "true" and after_seek.get("err") == "-"
            else:
                pos_after = pos_before
            shot_name = f"emuly-stream-{name}.png"
            e.shot(str(SCREENS / shot_name))
            sb_kind = state.get("sbKind")
            sb_mode = state.get("sbMode")
            rescue = state.get("sbRescue")
            # verify resume history is written for the played URL
            e.sh("input", "keyevent", "KEYCODE_BACK")
            time.sleep(1.2)
            hist = e.pref_text("sk_positions.xml")
            hist_ok = "h_" in hist
            good = bool(ok and state.get("err") == "-" and (sb_kind in ("VOD", "LIVE")))
            if is_vod:
                good = good and seek_ok and hist_ok
            record(
                f"real-stream-{name}",
                good,
                f"ttf={ttf}s playing={state.get('playing')} dur={dur} pos={pos_before}->{pos_after} "
                f"seek={seek_ok} sb={sb_mode}/{sb_kind} decoder={state.get('decoder')}/{state.get('kind')} "
                f"rescue={rescue} history={hist_ok} err={state.get('err')}",
            )
            stream_results.append({
                "name": name, "url": url, "ttf_s": ttf, "state": state,
                "seek_ok": seek_ok, "history": hist_ok, "screenshot": shot_name,
            })

        # ── Optional interruption: toggle airplane mode during HLS playback ──
        if not args.skip_interrupt:
            e.mark("Network interruption test")
            launch_url(STREAMS[0][1])
            state, ok = wait_state(lambda s: s.get("playing") == "true", 25)
            time.sleep(1.5)
            e.sh("cmd", "connectivity", "airplane-mode", "enable")
            time.sleep(8)
            during = current_state()
            e.sh("cmd", "connectivity", "airplane-mode", "disable")
            time.sleep(12)
            after, recovered = wait_state(
                lambda s: s.get("playing") == "true" and s.get("err") == "-", 25
            )
            sb_net = int(float(after.get("sbNet", 0) or 0))
            sb_rec = int(float(after.get("sbRec", 0) or 0))
            record(
                "emuly-airplane-interruption-reconnect",
                bool(ok and recovered and (sb_net > 0 or sb_rec > 0)),
                f"started={ok} during={during.get('playing')}/{during.get('err')} "
                f"after={after.get('playing')}/{after.get('err')} net={sb_net} rec={sb_rec} rescue={after.get('sbRescue')}",
            )
            e.shot(str(SCREENS / "emuly-stream-interruption.png"))
            e.sh("input", "keyevent", "KEYCODE_BACK")
            time.sleep(1.0)
        OUT.joinpath("stream-results.json").write_text(json.dumps(stream_results, indent=2))
    except Exception as exc:
        import traceback
        traceback.print_exc()
        RESULTS.append({"status": "FAIL", "name": "unexpected-exception", "detail": str(exc)})
    finally:
        try:
            e.req("POST", f"/v1/phones/{e.PHONE}/recording/stop", {})
        except Exception:
            pass
        try:
            video = OUT / "emuly-real-streams.mp4"
            data = e.req("GET", f"/v1/phones/{e.PHONE}/recording/file", raw=True, timeout=180)
            video.write_bytes(data)
            print("recording saved", video, len(data))
        except Exception as exc:
            print("recording error", exc)
        with tsv.open("w") as fh:
            for r in RESULTS:
                fh.write(f"{r['status']}\t{r['name']}\t{r['detail']}\n")
        passed = sum(1 for r in RESULTS if r["status"] == "PASS")
        print(f"SUMMARY {passed}/{len(RESULTS)} passed")
        if passed != len(RESULTS):
            sys.exit(1)


if __name__ == "__main__":
    main()

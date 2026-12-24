#!/usr/bin/env python3
"""Authorized test-entitlement verification of StreamBoost Pro on Emuly Android 16.

Debug/preview build only: writes the app-private QA entitlement prefs via adb run-as.
Verifies unlocked Pro UI, extended buffer target, bounded cache writes, and diagnostics.
"""
import base64
import json
import re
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


def record(name, ok, detail):
    RESULTS.append(("PASS" if ok else "FAIL", name, detail))
    print(("PASS" if ok else "FAIL"), name, detail, flush=True)


def copy_pref(src, name):
    e.sh("run-as", e.PKG, "mkdir", "-p", "shared_prefs")
    return e.sh("run-as", e.PKG, "cp", src, f"shared_prefs/{name}")


def current_state():
    line = e.debug_state()
    if not line:
        return {}
    return {m.group(1): m.group(2) for m in re.finditer(r"(\w+)=([^\s]+)", line)}


def main():
    e.sh("am", "force-stop", "in.indevbase.doorfix")
    e.sh("am", "force-stop", e.PKG)
    # QA-only test entitlement + StreamBoost/Pro enabled.
    copy_pref("/data/local/tmp/ent_on.xml", "sk_test_entitlement.xml")
    copy_pref("/data/local/tmp/boost_on.xml", "sk_stream_boost.xml")
    print("prefs:", e.pref_text("sk_test_entitlement.xml"), e.pref_text("sk_stream_boost.xml"))
    e.sh("am", "start", "-n", e.MAIN)
    e.wait_text("SK Player", 15)
    e.tap(text="Network")
    e.wait_text("Stream any link", 8)
    pro_text = e.wait_for(lambda: e.find(contains="Premium entitlement active"), 8)
    ext_switch = e.find(desc="Extended buffering", cls_not="TextView")
    disk_switch = e.find(desc="Disk cache", cls_not="TextView")
    pro_ui = bool(pro_text and ext_switch and disk_switch
                  and "checked" in ext_switch.get("flags", [])
                  and "checked" in disk_switch.get("flags", []))
    e.shot(str(SCREENS / "emuly-pro-active.png"))
    record("pro-test-entitlement-unlocks-ui", pro_ui,
           f"text={bool(pro_text)} ext={bool(ext_switch)} disk={bool(disk_switch)}")

    # Play a real direct MP4 with Pro enabled and capture engine + cache evidence.
    url = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"
    e.sh("am", "force-stop", e.PKG)
    e.sh("am", "start", "-a", "android.intent.action.VIEW", "-d", url, "-n", e.MAIN)
    end = time.time() + 30
    state = {}
    ok = False
    while time.time() < end:
        state = current_state()
        if state.get("playing") == "true" and state.get("err") == "-" and state.get("sbMode") == "PRO":
            ok = True
            break
        time.sleep(0.7)
    time.sleep(4.5)
    state2 = current_state() or state
    buf_target = int(float(state2.get("sbBufTarget", 0) or 0))
    mode = state2.get("sbMode")
    e.shot(str(SCREENS / "emuly-pro-playback.png"))
    e.sh("input", "keyevent", "KEYCODE_BACK")
    time.sleep(1.5)
    # Cache files are app-private under cache/stream_boost_cache.
    cache_list = e.sh_out("run-as", e.PKG, "sh", "-c",
                          "find cache/stream_boost_cache -type f -printf '%s\\n' 2>/dev/null")
    sizes = [int(x) for x in cache_list.splitlines() if x.strip().isdigit()]
    cache_bytes = sum(sizes)
    diag = e.pref_text("sk_stream_boost_diag.xml")
    cache_diag = 'name="cache" value="true"' in diag
    record(
        "pro-extended-buffer-and-disk-cache",
        bool(ok and mode == "PRO" and buf_target > 50_000 and cache_bytes > 0 and cache_diag),
        f"playing={ok} mode={mode} bufTargetMs={buf_target} cacheFiles={len(sizes)} "
        f"cacheBytes={cache_bytes} diagCache={cache_diag} err={state2.get('err')}",
    )
    # Return to Network and verify diagnostics card shows PRO + cache on.
    e.tap(text="Network")
    e.wait_text("Stream any link", 8)
    # wait for refresh diagnostics
    diag_title = e.wait_for(lambda: e.find(text="Playback diagnostics"), 8)
    pro_label = e.wait_for(lambda: e.find(text="PRO"), 8)
    e.shot(str(SCREENS / "emuly-network-pro-diagnostics.png"))
    record("pro-diagnostics-visible", bool(diag_title and pro_label),
           f"diagnostics={bool(diag_title)} pro={bool(pro_label)}")
    # Cleanup QA entitlement and turn StreamBoost/Pro off again.
    e.sh("am", "force-stop", e.PKG)
    copy_pref("/data/local/tmp/ent_off.xml", "sk_test_entitlement.xml")
    copy_pref("/data/local/tmp/boost_off.xml", "sk_stream_boost.xml")
    with (OUT / "emuly-pro-cache.tsv").open("w") as fh:
        for status, name, detail in RESULTS:
            fh.write(f"{status}\t{name}\t{detail}\n")


if __name__ == "__main__":
    main()

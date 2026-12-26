#!/usr/bin/env python3
"""Release-build check: sidecar SRT is auto-attached when a library video is opened.

Before the fix the library showed the "CC SRT" badge but the player reported
"No tracks in this clip" because the sidecar URI never reached MediaEntry.
This harness drives the real release build through the B2 library on the local
Android 16 emulator and records PASS/FAIL with a screenshot.
"""
import re
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import final_adb as f  # noqa: E402

OUT = ROOT / "research/4.2-evidence/final-cert/postfix"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)
TSV = OUT / "sidecar.tsv"


def rec(name, ok, detail=""):
    status = "PASS" if ok else "FAIL"
    with TSV.open("a") as fh:
        fh.write(f"{status}\t{name}\t{detail}\n")
    print(f"  {status} {name} {detail}", flush=True)


def dump():
    raw = f.dump_ui()
    root = ET.fromstring(raw[raw.find("<?xml"):])
    out = []
    for n in root.iter("node"):
        text = n.get("text") or ""
        desc = n.get("content-desc") or ""
        if not text and not desc:
            continue
        b = re.findall(r"\d+", n.get("bounds", ""))
        cx, cy = ((int(b[0]) + int(b[2])) // 2, (int(b[1]) + int(b[3])) // 2) if len(b) == 4 else (0, 0)
        out.append({"text": text, "desc": desc, "x": cx, "y": cy})
    return out


def find(nodes, needle):
    low = needle.lower()
    for n in nodes:
        if low in n["text"].lower() or low in n["desc"].lower():
            return n
    return None


def tap(node, settle=0.8):
    f.sh("input", "tap", str(node["x"]), str(node["y"]))
    time.sleep(settle)


def main():
    if TSV.exists():
        TSV.unlink()
    f.sh("am", "force-stop", f.PKG)
    time.sleep(0.5)
    f.sh("am", "start", "-n", f.MAIN)
    time.sleep(3)

    # Home -> folder -> ClipOne
    folder = find(dump(), "Open B2OwnerTest")
    rec("folder_visible", folder is not None)
    if not folder:
        return
    tap(folder, 1.5)
    nodes = dump()
    clip = find(nodes, "Replay ClipOne") or find(nodes, "ClipOne.mp4")
    badge = find(nodes, "CC SRT")
    rec("library_sidecar_badge", badge is not None, "CC SRT shown on the ClipOne card")
    if not clip:
        rec("clip_visible", False)
        return
    tap(clip, 3.0)
    # The chrome auto-hides; one tap on the video shows it.
    f.sh("input", "tap", "540", "960")
    time.sleep(0.5)
    rec("player_opened", find(dump(), "More options") is not None)

    # More options -> Select subtitle
    menu = find(dump(), "Select subtitle")
    for _ in range(4):
        if menu:
            break
        more = find(dump(), "More options")
        if more:
            tap(more, 0.9)
        menu = find(dump(), "Select subtitle")
    rec("subtitle_menu_reachable", menu is not None)
    if not menu:
        return
    tap(menu, 0.9)
    tracks = dump()
    text = " ".join(n["text"] for n in tracks)
    rec(
        "subtitle_sidecar_auto_attach",
        "no tracks in this clip" not in text.lower(),
        "player subtitle dialog: " + text[:120],
    )
    selected = find(tracks, "Selected")
    rec("subtitle_sidecar_selected", selected is not None, "sidecar track is selected")
    f.sh("screencap", "-p", "/sdcard/sidecar-attached.png")
    f.run("pull", "/sdcard/sidecar-attached.png", str(SCREENS / "sidecar-attached.png"))
    log = f.sh("logcat", "-d", "-t", "300")
    rec(
        "no_subtitle_decode_error",
        "SubtitleDecoderException" not in log and "No tracks in this clip" not in log,
        "no subtitle error in the recent log",
    )


if __name__ == "__main__":
    main()

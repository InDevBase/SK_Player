#!/usr/bin/env python3
"""Pick a file from the Android system document picker through real UI actions.

Used by harness/p6_suite.sh to verify that the preview build routes the system file picker to
the 4.2 player. The container's touch injection does not click DocumentsUI RecyclerView rows, so
navigation uses real DPAD key events on the focused row; dialog buttons (Show roots, Videos) are
tapped through the accessibility bounds. Every tap is verified against the resulting UI and
retried once, because this container drops the first touch after a uiautomator dump.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

A = ["adb", "-s", "localhost:5555"]


def sh(args, check=False):
    return subprocess.run(A + args, capture_output=True, text=True, check=check)


def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/pick.xml"])
    sh(["pull", "/sdcard/pick.xml", "/tmp/pick.xml"])
    try:
        return ET.parse("/tmp/pick.xml").getroot()
    except Exception:
        return None


def texts(root):
    return [n.attrib.get("text", "") for n in root.iter() if n.attrib.get("text")]


def bounds(node):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(root, attr, value):
    for n in root.iter():
        if n.attrib.get(attr) == value:
            b = bounds(n)
            if b:
                return b
    return None


def tap(x, y, settle=1.3):
    sh(["shell", "input", "swipe", str(x), str(y), str(x), str(y), "80"])
    time.sleep(settle)


def subtree_texts(node):
    return [n.attrib.get("text", "") for n in node.iter() if n.attrib.get("text")]


def in_videos_root(root):
    t = texts(root)
    return ("RECENT FILES" not in t) and ("Unknown" in t or "Movies" in t or "SKFixtures" in t)


def ensure_videos_root():
    for _ in range(6):
        root = dump()
        if root is None:
            time.sleep(0.4)
            continue
        t = texts(root)
        if in_videos_root(root):
            return True
        if "Open from" in t:
            b = find(root, "text", "Videos")
            if b:
                tap(*b, settle=1.6)
                continue
        # Recent (or another screen): open the roots drawer
        b = find(root, "content-desc", "Show roots")
        if b:
            tap(*b, settle=1.4)
            continue
        time.sleep(0.5)
    return False


def focus_and_open(target, attempts=45):
    """Press DPAD_DOWN until the focused row contains `target`, then DPAD_CENTER.

    If the focus does not move, try DPAD_UP in case the list was focused at its end.
    """
    last_bounds = None
    stuck = 0
    for _ in range(attempts):
        root = dump()
        if root is None:
            time.sleep(0.4)
            continue
        focused = None
        for n in root.iter():
            if n.attrib.get("focused") == "true":
                focused = n
                break
        if focused is not None:
            if any(target in t for t in subtree_texts(focused)):
                sh(["shell", "input", "keyevent", "KEYCODE_DPAD_CENTER"])
                time.sleep(1.8)
                return True
            b = focused.attrib.get("bounds")
            stuck = stuck + 1 if b == last_bounds else 0
            last_bounds = b
        key = "KEYCODE_DPAD_UP" if stuck >= 3 else "KEYCODE_DPAD_DOWN"
        sh(["shell", "input", "keyevent", key])
        time.sleep(0.35)
    return False


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else "Movies"
    filename = sys.argv[2] if len(sys.argv) > 2 else "long_60s.mp4"

    root = dump()
    if root is None:
        print("picker: cannot dump UI")
        return 1

    # The picker remembers the last directory, so a repeat run can already be in Movies.
    if filename in texts(root) and "RECENT FILES" not in texts(root):
        if focus_and_open(filename):
            print(f"picker: selected {filename} (already in folder)")
            return 0

    if not ensure_videos_root():
        print("picker: Videos root not reached")
        return 1
    if not focus_and_open(folder):
        print(f"picker: folder {folder} not reached")
        return 1
    if not focus_and_open(filename):
        print(f"picker: file {filename} not reached")
        return 1
    print(f"picker: selected {folder}/{filename}")
    return 0


if __name__ == "__main__":
    sys.exit(main())

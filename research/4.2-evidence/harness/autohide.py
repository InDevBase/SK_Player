#!/usr/bin/env python3
"""Measure MX Player's control auto-hide delay by polling the view hierarchy.

Shows the chrome with a tap, then polls `dumpsys activity top -a` for the
ScreenToolbar visibility flag until it flips to GONE. Reports wall-clock ms
from the tap to the last VISIBLE observation and to the first GONE one.
"""
import subprocess
import sys
import time

ADB = ["adb", "-s", "localhost:5555"]


def toolbar_state():
    out = subprocess.run(ADB + ["shell", "dumpsys activity top -a"],
                         capture_output=True, text=True).stdout
    for ln in out.splitlines():
        if "ScreenToolbar{" in ln:
            body = ln.split("ScreenToolbar{", 1)[1]
            flags = body.split()[1] if len(body.split()) > 1 else ""
            return "VISIBLE" if flags.startswith("V") else "GONE"
    return "ABSENT"


def main():
    runs = int(sys.argv[1]) if len(sys.argv) > 1 else 3
    for i in range(runs):
        # make sure chrome is up, then time from that tap
        for _ in range(4):
            subprocess.run(ADB + ["shell", "input", "tap", "540", "960"])
            time.sleep(0.25)
            if toolbar_state() == "VISIBLE":
                break
        t0 = time.time()
        last_visible = 0.0
        first_gone = None
        while time.time() - t0 < 12:
            st = toolbar_state()
            dt = (time.time() - t0) * 1000
            if st == "VISIBLE":
                last_visible = dt
            elif st == "GONE" and first_gone is None:
                first_gone = dt
                break
        print("run %d: last VISIBLE at %d ms, first GONE at %s ms"
              % (i + 1, int(last_visible), int(first_gone) if first_gone else "-"))


if __name__ == "__main__":
    main()

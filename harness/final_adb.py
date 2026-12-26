#!/usr/bin/env python3
"""Shared adb helpers for the final 4.2 quality-certification harnesses (local redroid)."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SERIAL = os.environ.get("SK_ADB_SERIAL", "localhost:5556")
ADB = ["adb", "-s", SERIAL]
PKG = os.environ.get("SK_PKG", "com.skplayer.app")
MAIN = f"{PKG}/com.skplayer.app.MainActivity"
PLAYER = f"{PKG}/com.skplayer.app.ui.player4.Player4Activity"


def sh(*args, timeout=45):
    return subprocess.run(ADB + ["shell", *args], capture_output=True, text=True,
                          timeout=timeout).stdout


def run(*args, timeout=45):
    return subprocess.run(ADB + list(args), capture_output=True, text=True, timeout=timeout)


def nodes():
    sh("uiautomator", "dump", "/sdcard/ui.xml")
    xml = sh("cat", "/sdcard/ui.xml")
    try:
        root = ET.fromstring(xml[xml.find("<?xml"):])
    except Exception:
        return []
    out = []
    for n in root.iter("node"):
        text = n.get("text") or ""
        desc = n.get("content-desc") or ""
        if not text and not desc:
            continue
        b = re.findall(r"\d+", n.get("bounds", ""))
        if len(b) == 4:
            x1, y1, x2, y2 = map(int, b)
            cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
        else:
            cx, cy = 0, 0
        out.append({"text": text, "desc": desc, "x": cx, "y": cy,
                    "cls": n.get("class", ""), "checked": n.get("checked", "false")})
    return out


def texts():
    return [n["text"] for n in nodes() if n["text"]]


def tap_and_nodes(x, y):
    """Tap and dump in one shell invocation so the chrome cannot auto-hide in between."""
    raw = sh("input", "tap", str(x), str(y),
             ";", "uiautomator", "dump", "/sdcard/ui.xml", "2>/dev/null",
             ";", "cat", "/sdcard/ui.xml")
    try:
        root = ET.fromstring(raw[raw.find("<?xml"):])
    except Exception:
        return []
    out = []
    for n in root.iter("node"):
        text = n.get("text") or ""
        desc = n.get("content-desc") or ""
        if not text and not desc:
            continue
        b = re.findall(r"\d+", n.get("bounds", ""))
        if len(b) == 4:
            x1, y1, x2, y2 = map(int, b)
            cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
        else:
            cx, cy = 0, 0
        out.append({"text": text, "desc": desc, "x": cx, "y": cy,
                    "cls": n.get("class", ""), "checked": n.get("checked", "false")})
    return out


def dump_ui():
    return sh("uiautomator", "dump", "/sdcard/ui.xml", "2>/dev/null",
              ";", "cat", "/sdcard/ui.xml")


def find(text=None, desc=None, contains=None, cls=None):
    for n in nodes():
        if text is not None and n["text"] == text:
            return n
        if desc is not None and n["desc"] == desc:
            return n
        if contains is not None and (contains in n["text"] or contains in n["desc"]):
            return n
        if cls is not None and cls in n["cls"]:
            return n
    return None


def wait_for(fn, timeout=12):
    end = time.time() + timeout
    while time.time() < end:
        v = fn()
        if v:
            return v
        time.sleep(0.5)
    return None


def tap(text=None, desc=None, contains=None, settle=0.8):
    n = wait_for(lambda: find(text=text, desc=desc, contains=contains), 12)
    if not n:
        return False
    sh("input", "tap", str(n["x"]), str(n["y"]))
    time.sleep(settle)
    return True


def shot(path):
    png = subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True).stdout
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    Path(path).write_bytes(png)
    return str(path)


def pid():
    out = sh("pidof", PKG).strip().split()
    return out[0] if out else ""


def pss():
    m = re.search(r"TOTAL\s+(\d+)", sh("dumpsys", "meminfo", PKG))
    return int(m.group(1)) if m else 0


def cpu_ticks(p):
    raw = sh("cat", f"/proc/{p}/stat")
    try:
        rest = raw[raw.rfind(")") + 2:].split()
        return int(rest[11]) + int(rest[12])
    except Exception:
        return 0


def prefs_dump(name):
    """Dump an app shared_prefs XML as text (root adb shell)."""
    return sh("cat", f"/data/user/0/{PKG}/shared_prefs/{name}.xml")


def logcat_clear():
    sh("logcat", "-c")


def logcat_tail(n=400):
    return sh("logcat", "-d", "-t", str(n))

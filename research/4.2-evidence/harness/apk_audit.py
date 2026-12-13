#!/usr/bin/env python3
"""Geometry and content audit of the SK Player 4.2 prototype APK.

Reads the uiautomator dumps written by harness/apk_capture.sh and compares every
control with the measured MX Player 3.7.1 values (research/4.2-evidence/arch/).
1 dp = 2.625 px at 420 dpi; the captured device is 1080x1920 portrait and 1920x1080
landscape.

    python3 harness/apk_audit.py [--round N]

Exit code 1 when a P0/P1 finding exists.
"""
import json
import os
import re
import sys

EV = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TREES = os.path.join(EV, "apk", "trees")
for i, a in enumerate(sys.argv):
    if a == "--trees" and i + 1 < len(sys.argv):
        TREES = sys.argv[i + 1]
DP = 2.625
findings = []


def nodes(name):
    """[(text, desc, x1, y1, x2, y2)] for one capture, in document order."""
    path = os.path.join(TREES, name + ".xml")
    if not os.path.exists(path):
        path = os.path.join(TREES, name + ".a11y.xml")
    if not os.path.exists(path):
        return []
    doc = open(path, encoding="utf-8", errors="ignore").read()
    out = []
    for tag in re.findall(r"<node\b[^>]*>", doc):
        def attr(name):
            m = re.search(name + r'="([^"]*)"', tag)
            return m.group(1) if m else ""
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if not b:
            continue
        x1, y1, x2, y2 = (int(v) for v in b.groups())
        out.append((attr("text"), attr("content-desc"), x1, y1, x2, y2))
    return out


def find_in(folder, name, desc=None, text=None):
    path = os.path.join(folder, name + ".xml")
    if not os.path.exists(path):
        path = os.path.join(folder, name + ".a11y.xml")
    if not os.path.exists(path):
        return None
    doc = open(path, encoding="utf-8", errors="ignore").read()
    for tag in re.findall(r"<node\b[^>]*>", doc):
        def attr(k):
            m = re.search(k + r'="([^"]*)"', tag)
            return m.group(1) if m else ""
        if (desc and attr("content-desc") == desc) or (text and attr("text") == text):
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
            if b:
                return tuple(int(v) for v in b.groups())
    return None


def find(name, desc=None, text=None):
    for t, d, x1, y1, x2, y2 in nodes(name):
        if desc and d == desc:
            return (x1, y1, x2, y2)
        if text and t == text:
            return (x1, y1, x2, y2)
    return None


def resolve(*names):
    """First capture name that exists in the current tree folder."""
    for nm in names:
        for suffix in (".xml", ".a11y.xml"):
            if os.path.exists(os.path.join(TREES, nm + suffix)):
                return nm
    return names[0]


def texts(name):
    return [t for t, d, x1, y1, x2, y2 in nodes(name) if t.strip()]


def check(cond, sev, area, msg, evidence=None):
    findings.append({"sev": sev, "area": area, "msg": msg, "ok": bool(cond), "evidence": evidence})
    return cond


def near(a, b, tol):
    return a is not None and abs(a - b) <= tol


# ---------------------------------------------------------------- portrait
def audit_portrait():
    n = "P01-chrome-playing"
    back = find(n, desc="Back")
    lock = find(n, desc="Lock screen")
    play = find(n, desc="Pause") or find(n, desc="Play")
    prev = find(n, desc="Previous")
    nxt = find(n, desc="Next")
    rew = find(n, desc="Rewind 10 seconds")
    fwd = find(n, desc="Forward 10 seconds")
    centre = lambda r: ((r[0] + r[2]) / 2, (r[1] + r[3]) / 2)
    check(back is not None and near(centre(back)[0], 73.5, 3) and near(centre(back)[1], 136.5, 6),
          "P1", "toolbar", "back control is not inside the 56 dp toolbar at the measured place", back)
    check(lock is not None and near(centre(lock)[0], 98.5, 3) and near(centre(lock)[1], 1733.5, 6),
          "P0", "transport", "lock is not pinned at the measured left slot", lock)
    check(play is not None and near((play[0] + play[2]) / 2, 540, 4),
          "P0", "transport", "play is not on the screen centre", play)
    if play and prev and nxt:
        pitch_r = (play[0] + play[2]) / 2 - (prev[0] + prev[2]) / 2
        pitch_l = (nxt[0] + nxt[2]) / 2 - (play[0] + play[2]) / 2
        check(near(pitch_r, 149, 4) and near(pitch_l, 149, 4),
              "P1", "transport", "prev/play/next pitch is not 56.8 dp", (pitch_r, pitch_l))
    if rew and fwd:
        check(near(centre(rew)[0], 832.5, 6) and near(centre(fwd)[0], 981.5, 6),
              "P1", "transport", "seek pair is not at the measured right-edge position", (rew, fwd))
        check(rew[2] <= fwd[0] + 1, "P2", "transport", "seek slots overlap each other", (rew, fwd))
    if play:
        check(near(centre(play)[1], 1733.5, 6), "P2", "transport",
              "transport row is not at the measured y (above the navigation bar)", play)

    # hidden chrome contains no controls at all
    hidden = [d for t, d, *_ in nodes("P02-chrome-hidden") if d]
    check(len(hidden) == 0, "P0", "chrome", "chrome is still interactive after hiding", hidden[:4])

    # paused chrome survives
    pause_play = find("P03-paused", desc="Play")
    check(pause_play is not None, "P0", "chrome", "chrome disappeared while paused", None)

    # drawer
    root = "P04-drawer-root"
    rows = [t for t in texts(root) if t.strip()]
    for expected in ["Select subtitle", "Play", "Display", "Audio", "Subtitle", "Tools", "Help"]:
        check(expected in rows, "P0", "drawer", f"drawer row missing: {expected}", rows)
    label_rows = [find(root, text=t) for t in ["Play", "Display", "Audio", "Subtitle", "Tools"]]
    label_rows = [r for r in label_rows if r]
    check(bool(label_rows) and label_rows[0][0] > 500, "P1", "drawer",
          "drawer is not anchored on the right", label_rows[:1])
    if len(label_rows) >= 2:
        pitches = [(label_rows[i + 1][1] - label_rows[i][1]) for i in range(len(label_rows) - 1)]
        check(all(abs(p - 126) <= 6 for p in pitches), "P1", "drawer",
              "drawer row pitch is not 48 dp", pitches)
        width = max(r[2] for r in label_rows) - min(r[0] for r in label_rows)
        check(width <= 515, "P2", "drawer", "drawer is wider than 196 dp", width)

    # aspect dialog: 13 rows measured (Default + 11 ratios + Custom) + footer
    aspect_rows = [t for t in texts("P06-aspect-dialog")]
    expected_ratios = ["Default", "1:1", "4:3", "16:9", "16:10", "21:9 (2.33:1)",
                       "64:27 (2.37:1)", "2.21:1", "2.35:1", "2.39:1", "5:4", "Custom"]
    missing = [r for r in expected_ratios if r not in aspect_rows]
    check(not missing, "P0", "aspect", "aspect dialog rows missing", missing)
    check(any("Apply to all videos" in t for t in aspect_rows), "P2", "aspect",
          "footer checkbox missing", aspect_rows)

    # audio track dialog on the multi-track clip
    audio = texts("P21-multitrack-audio")
    check(any("English" in t for t in audio) and any("Tamil" in t for t in audio),
          "P0", "tracks", "real audio tracks are not listed", audio)
    check(any("Disable" in t for t in audio), "P2", "tracks", "Disable row missing", audio)

    # lock: no controls, only the unlock chip
    chip = find("P15-locked", desc="Unlock screen")
    check(chip is not None and near((chip[0] + chip[2]) / 2, 98.5, 4) and near((chip[1] + chip[3]) / 2, 1733.5, 8),
          "P0", "lock", "unlock chip is not in the measured transport slot", chip)
    locked_desc = [d for t, d, *_ in nodes("P15-locked") if d]
    check(locked_desc == ["Unlock screen"], "P0", "lock",
          "locked screen exposes more than the unlock chip", locked_desc)
    check(find("P16-unlocked", desc="Pause") is not None or find("P16-unlocked", desc="Play") is not None,
          "P0", "lock", "unlock does not restore the chrome", texts("P16-unlocked")[:4])

    # gesture HUDs
    seek_hud = [t for t in texts("P17-seek-hud") if "/" in t or t.startswith("+") or t.startswith("-")]
    check(bool(seek_hud), "P1", "hud", "seek preview did not render", texts("P17-seek-hud")[:6])
    vol = [t for t in texts("P19-volume-hud") if "%" in t]
    bright = [t for t in texts("P18-brightness-hud") if "%" in t]
    check(bool(vol), "P1", "hud", "volume HUD did not render", texts("P19-volume-hud")[:6])
    check(bool(bright), "P1", "hud", "brightness HUD did not render", texts("P18-brightness-hud")[:6])


# ---------------------------------------------------------------- landscape
def audit_landscape():
    n = resolve("S01-landscape-chrome", "L01-chrome")
    n_hidden = resolve("S02-landscape-hidden", "L02-hidden")
    n_drawer = resolve("S03-landscape-drawer", "L12-overflow")
    back = find(n, desc="Back")
    play = find(n, desc="Pause") or find(n, desc="Play")
    prev = find(n, desc="Previous")
    nxt = find(n, desc="Next")
    rew = find(n, desc="Rewind 10 seconds")
    fwd = find(n, desc="Forward 10 seconds")
    # round 3: the -10/+10 pair is hidden in landscape by default, like the reference
    check(rew is None and fwd is None, "P0", "landscape",
          "landscape seek pair is still visible by default", (rew, fwd))
    bar = find(n, desc="Seek bar")
    check(bar is not None and bar[0] == 141 and bar[2] == 1779, "P0", "landscape",
          "seek bar is not at the measured 141-1779", bar)
    decoder = find(n, desc="Decoder")
    check(decoder is not None and (decoder[2] - decoder[0]) >= 126 and near(
              (decoder[0] + decoder[2]) / 2, 1479, 4), "P1", "landscape",
          "decoder action is not a >=48 dp icon target", decoder)
    more = find(n, desc="More options")
    check(more is not None and more[2] == 1920 and (more[2] - more[0]) >= 126, "P1", "landscape",
          "overflow target is below 48 dp or not on the screen edge", more)
    # audit P1-1: every toolbar target must reach 48 dp (126 px)
    small = [d for d, b in ((d, (x1, y1, x2, y2)) for t, d, x1, y1, x2, y2 in nodes(n)
                            if d in ("Playlist", "Decoder", "Subtitle", "Audio track", "More options"))
             if (b[2] - b[0]) < 126]
    check(not small, "P0", "landscape", "a toolbar target is narrower than 48 dp", small)
    check(back is not None and near((back[1] + back[3]) / 2, 126, 6), "P0", "landscape",
          "landscape toolbar is not 48 dp at the measured place", back)
    check(play is not None and near((play[0] + play[2]) / 2, 960, 4), "P0", "landscape",
          "play is not on the screen centre in landscape", play)
    if prev and play and nxt:
        pitch = (play[0] + play[2]) / 2 - (prev[0] + prev[2]) / 2
        check(near(pitch, 269, 6), "P1", "landscape",
              "landscape transport pitch is not 102.5 dp", pitch)

    spotify = [d for t, d, *_ in nodes(n) if d]
    for control in ["Playlist", "Subtitle", "Audio track", "More options"]:
        check(control in spotify, "P1", "landscape",
              f"landscape toolbar action missing: {control}", spotify)
    drawer = texts(n_drawer)
    check("Tools" in drawer, "P1", "landscape", "landscape drawer does not open", drawer)
    hidden = [d for t, d, *_ in nodes(n_hidden) if d]
    check(len(hidden) == 0, "P0", "landscape", "landscape chrome does not hide", hidden[:4])


def main():
    if not os.path.isdir(TREES):
        print("no captures in", TREES)
        return 2
    only = None
    for i, a in enumerate(sys.argv):
        if a == "--only" and i + 1 < len(sys.argv):
            only = sys.argv[i + 1]
    if only in (None, "portrait"):
        audit_portrait()
    if only in (None, "landscape"):
        audit_landscape()
    counts = {s: sum(1 for f in findings if f["sev"] == s and not f["ok"]) for s in ["P0", "P1", "P2", "P3"]}
    failures = [f for f in findings if not f["ok"]]
    print(json.dumps(counts))
    for f in failures:
        print(f"{f['sev']} {f['area']}: {f['msg']}  {str(f['evidence'])[:160]}")
    print(f"\n{len(findings) - len(failures)}/{len(findings)} checks passed")
    suffix = f"-{only}" if only else ""
    out = os.path.join(EV, "apk", "audit" + suffix + ".json")
    json.dump({"counts": counts, "findings": findings}, open(out, "w"), indent=1)
    return 1 if any(f["sev"] in ("P0", "P1") and not f["ok"] for f in findings) else 0


if __name__ == "__main__":
    sys.exit(main())

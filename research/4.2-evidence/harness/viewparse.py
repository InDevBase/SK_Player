#!/usr/bin/env python3
"""Parse the `dumpsys activity top -a` View Hierarchy block for one activity.

Unlike uiautomator, this shows every View even when the app marks it not
important for accessibility - which is how MX Player draws its player chrome.

Usage: viewparse.py <dumpsys.txt> [--all] [--activity substr]
Only VISIBLE nodes are printed unless --all.

Line format in the dump:
  <indent>com.pkg.Class{hash FLAGS_1 FLAGS_2 x1,y1-x2,y2 #id app:id/name}
"""
import re
import sys

LINE_RE = re.compile(r"^(?P<indent>\s*)(?P<cls>[\w.$]+)\{(?P<body>[^}]*)\}\s*$")
BOUNDS_RE = re.compile(r"^-?\d+,-?\d+-?-?\d+,-?\d+$")


def activity_block(lines, needle):
    start = None
    for i, ln in enumerate(lines):
        if ln.startswith("  ACTIVITY ") and needle in ln:
            start = i
            break
    if start is None:
        return []
    out = []
    for ln in lines[start + 1:]:
        if ln.startswith("  ACTIVITY "):
            break
        out.append(ln)
    return out


def main():
    path = sys.argv[1]
    needle = "com.mxtech.videoplayer.ad"
    if "--activity" in sys.argv:
        needle = sys.argv[sys.argv.index("--activity") + 1]
    show_all = "--all" in sys.argv
    lines = open(path, encoding="utf-8", errors="replace").read().splitlines()
    block = activity_block(lines, needle)
    in_tree = False
    root_indent = None
    rows = 0
    # dumpsys prints each view's frame relative to its parent; accumulate offsets
    # by depth so every printed bound is an absolute screen rectangle.
    offsets = {}
    hidden_depths = set()
    for ln in block:
        if not in_tree:
            if ln.strip() == "View Hierarchy:":
                in_tree = True
            continue
        m = LINE_RE.match(ln)
        if not m:
            if rows and not ln.startswith("        "):
                break
            continue
        indent = len(m.group("indent"))
        if root_indent is None:
            root_indent = indent
        depth = max(0, (indent - root_indent) // 2)
        cls = m.group("cls").split(".")[-1]
        body = m.group("body").split()
        # body: hash, flagA, flagB, [bounds], [#id, app:id/name]
        hash_, flags = (body[0] if body else ""), []
        i = 1
        while i < len(body) and re.match(r"^[A-Z.]{6,}$", body[i]):
            flags.append(body[i])
            i += 1
        vis = "VISIBLE"
        fa = flags[0] if flags else "?"
        if fa.startswith("G"):
            vis = "GONE"
        elif fa.startswith("I"):
            vis = "INVISIBLE"
        rel = body[i] if i < len(body) and BOUNDS_RE.match(body[i]) else None
        rid = ""
        if "id/" in " ".join(body):
            rid = " ".join(body).split("id/")[-1]
        extra = []
        if len(flags) > 1 and "C" in flags[1]:
            extra.append("clickable")
        if len(flags) > 1 and "L" in flags[1]:
            extra.append("long-click")
        if len(flags) > 1 and "F" in flags[1]:
            extra.append("focusable")
        bounds = "-"
        if rel:
            m2 = re.match(r"^(-?\d+),(-?\d+)-(-?\d+),(-?\d+)$", rel)
            x1, y1, x2, y2 = (int(m2.group(1)), int(m2.group(2)), int(m2.group(3)), int(m2.group(4)))
            ox, oy = offsets.get(depth - 1, (0, 0))
            ax1, ay1, ax2, ay2 = x1 + ox, y1 + oy, x2 + ox, y2 + oy
            offsets[depth] = (ax1, ay1)
            bounds = "%d,%d-%d,%d" % (ax1, ay1, ax2, ay2)
            if ax2 <= ax1 or ay2 <= ay1:
                vis = "ZERO-SIZE"
        else:
            offsets[depth] = offsets.get(depth - 1, (0, 0))
        # a view whose ancestor is GONE/INVISIBLE is not drawn either
        if any(d in hidden_depths for d in range(0, depth)):
            if vis == "VISIBLE":
                vis = "VISIBLE*"
        if vis in ("GONE", "INVISIBLE"):
            hidden_depths.add(depth)
        if not show_all and vis != "VISIBLE":
            continue
        print("%2d | %-26s | %-30s | %-18s | %-9s | %s"
              % (depth, cls[:26], rid[:30], bounds, vis, ",".join(extra)))
        rows += 1
    print("--- %d nodes" % rows)


if __name__ == "__main__":
    main()

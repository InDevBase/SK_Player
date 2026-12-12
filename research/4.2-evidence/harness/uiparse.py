#!/usr/bin/env python3
"""Parse a uiautomator XML dump into a compact, greppable node table.

Usage: uiparse.py <dump.xml> [--all]
  default: only nodes that carry text, content-desc, an id, or are clickable
  --all  : every node

Prints one line per node:
  depth | class | id | text | desc | bounds | flags
Measured evidence only: nothing here is inferred.
"""
import re
import sys
import xml.etree.ElementTree as ET

SCREEN = None


def parse(path):
    with open(path, "r", encoding="utf-8", errors="replace") as fh:
        return ET.fromstring(fh.read())


def walk(node, depth, out, show_all):
    a = node.attrib
    cls = (a.get("class") or "").split(".")[-1]
    rid = (a.get("resource-id") or "").split("/")[-1]
    text = a.get("text") or ""
    desc = a.get("content-desc") or ""
    bounds = a.get("bounds") or ""
    flags = []
    for k in ("clickable", "long-clickable", "scrollable", "focusable", "checked", "selected", "enabled"):
        if a.get(k) == "true":
            flags.append(k)
    interesting = show_all or text or desc or rid or "clickable" in flags or "scrollable" in flags
    if interesting:
        out.append(
            "%2d | %-18s | %-28s | %-34s | %-34s | %-22s | %s"
            % (depth, cls[:18], rid[:28], text.replace("\n", "\\n")[:34],
               desc.replace("\n", "\\n")[:34], bounds, ",".join(flags))
        )
    for ch in list(node):
        walk(ch, depth + 1, out, show_all)


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    root = parse(sys.argv[1])
    out = []
    walk(root, 0, out, "--all" in sys.argv)
    print("\n".join(out))
    print("--- %d nodes listed" % len(out))


if __name__ == "__main__":
    main()

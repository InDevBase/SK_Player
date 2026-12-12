#!/usr/bin/env python3
"""Find a UI element by text/content-desc in the current uiautomator dump.

Usage: tap_text.py <xml> <needle> [--contains] [--index N]
Prints "<x> <y>" of the element centre, or "NOTFOUND: <needle>".
Only elements with non-zero bounds are considered, so a stale hidden node
cannot be tapped by accident.
"""
import sys
import xml.etree.ElementTree as ET


def centre(bounds):
    try:
        a, b = bounds.split("][")
        x1, y1 = [int(v) for v in a.strip("[").split(",")]
        x2, y2 = [int(v) for v in b.strip("]").split(",")]
        return (x1 + x2) // 2, (y1 + y2) // 2, (x1, y1, x2, y2)
    except Exception:
        return None


def walk(node, out):
    a = node.attrib
    text = a.get("text") or ""
    desc = a.get("content-desc") or ""
    if text or desc:
        c = centre(a.get("bounds") or "")
        if c and c[2][2] > c[2][0] and c[2][3] > c[2][1]:
            out.append((text, desc, c))
    for ch in list(node):
        walk(ch, out)


def main():
    xml_path, needle = sys.argv[1], sys.argv[2]
    contains = "--contains" in sys.argv
    index = int(sys.argv[sys.argv.index("--index") + 1]) if "--index" in sys.argv else 0
    root = ET.parse(xml_path).getroot()
    out = []
    walk(root, out)
    hits = [o for o in out if (needle in o[0] or needle in o[1] or needle.lower() in o[0].lower())]
    if not contains:
        exact = [o for o in hits if o[0] == needle or o[1] == needle]
        hits = exact or hits
    if not hits:
        print("NOTFOUND: %s" % needle)
        sys.exit(3)
    pick = hits[min(index, len(hits) - 1)]
    print("%d %d  # text=%r desc=%r bounds=%s" % (pick[2][0], pick[2][1], pick[0], pick[1], pick[2]))


if __name__ == "__main__":
    main()

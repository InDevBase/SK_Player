#!/usr/bin/env python3
"""Finds declarations that nothing outside their own file references (release-candidate cleanup).

It is a heuristic, not a compiler: it collects top-level and private declarations, then counts
references to each name across the rest of the codebase (main, test, androidTest). A name with zero
references elsewhere is a candidate for deletion - a human still has to decide, because reflection,
`@Composable` previews and string-based lookups do not show up here.

Usage: python3 tools/find_dead_code.py [--limit N]
"""

import collections
import re
import sys
from pathlib import Path

ROOTS = ["app/src/main/java", "app/src/test/java", "app/src/androidTest/java"]
DECL = re.compile(
    r"^\s*(?:@\w+\s+)*(?:public |internal |private |protected )?"
    r"(?:inline\s+|suspend\s+|operator\s+|tailrec\s+)?"
    r"(?:fun|val|var|class|object|interface|enum class|data class|sealed class)\s+"
    r"([A-Za-z_][A-Za-z0-9_]*)",
)


def main() -> int:
    limit = 60
    if "--limit" in sys.argv:
        limit = int(sys.argv[sys.argv.index("--limit") + 1])

    files = []
    for root in ROOTS:
        files.extend(sorted(Path(root).rglob("*.kt")))

    texts = {f: f.read_text(encoding="utf-8", errors="replace") for f in files}
    declared = collections.defaultdict(set)
    for path, text in texts.items():
        for match in DECL.finditer(text):
            declared[match.group(1)].add(path)

    rows = []
    for name, owners in declared.items():
        if len(name) <= 3 or name in {"toString", "equals", "hashCode", "invoke", "get", "set"}:
            continue
        pattern = re.compile(r"\b" + re.escape(name) + r"\b")
        uses = 0
        for path, text in texts.items():
            hits = len(pattern.findall(text))
            # Ignore the declaration itself (one hit) when this is its only file.
            if path in owners:
                hits -= 1
            uses += max(hits, 0)
        if uses == 0:
            rows.append((name, sorted(str(p) for p in owners)))

    rows.sort()
    print(f"{len(rows)} declarations with no reference outside their own file:")
    for name, owners in rows[:limit]:
        print(f"  {name:32s} {', '.join(owners)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

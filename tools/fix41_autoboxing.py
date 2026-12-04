"""Phase 3: stop boxing every state write on the player's hot paths.

Lint reports 28 `AutoboxingStateCreation` infos, all in the composition of the player and the
library. They are not errors, but three of them are written on a 500 ms ticker (position, duration,
buffered) and four more on every pointer move (seek preview, zoom, pan). Each write of a boxed
`mutableStateOf(0L)` allocates a `Long` and, with structural equality disabled for primitives,
costs an extra snapshot registration.

The replacements are mechanical (`mutableStateOf` -> `mutableLongStateOf`/`mutableIntStateOf`/
`mutableFloatStateOf`), keep the same `by remember { }` delegate, and are applied exactly at the
lines lint names, so nothing else changes.
"""

import re

ROOT = "app/src/main/java/com/skplayer/app"

issues = []
report = open("app/build/reports/lint-results-debug.xml", encoding="utf-8").read()
for m in re.finditer(
    r'<issue\s+id="AutoboxingStateCreation"[^>]*message="Prefer `(\w+)`[^"]*"[^>]*>.*?'
    r'file="([^"]*)"\s+line="(\d+)"',
    report,
    re.S,
):
    issues.append((m.group(1), m.group(2), int(m.group(3))))

by_file = {}
for fn, path, line in issues:
    by_file.setdefault(path, []).append((line, fn))

changed = 0
for path, entries in by_file.items():
    lines = open(path, encoding="utf-8").read().split("\n")
    for line_no, fn in entries:
        index = line_no - 1
        if index >= len(lines):
            continue
        if "mutableStateOf(" in lines[index]:
            lines[index] = lines[index].replace("mutableStateOf(", fn + "(", 1)
            changed += 1
        else:
            print("skipped (no mutableStateOf on the line):", path, line_no)
    text = "\n".join(lines)
    # Imports, only for the variants actually used in this file.
    for fn in {f for _, f in entries}:
        imp = "import androidx.compose.runtime.%s" % fn
        if imp not in text:
            anchor = "import androidx.compose.runtime.mutableStateOf"
            if anchor in text:
                text = text.replace(anchor, imp + "\n" + anchor, 1)
            else:
                text = text.replace(
                    "import androidx.compose.runtime.remember",
                    imp + "\nimport androidx.compose.runtime.remember",
                    1,
                )
    open(path, "w", encoding="utf-8").write(text)

print("replaced", changed, "state creations in", len(by_file), "files")

#!/usr/bin/env python3
"""Pull the emulator QA artefacts for a run and lay them out as committed evidence.

The screenshots only count as evidence when they are tied to the step manifest the device wrote,
so this script copies the images it can find, writes `qa/screenshots-4.1/manifest.txt` and
`qa/screenshots-4.1/missing.txt`, and refuses to invent a line for an image it did not see.

Usage:
    python3 tools/pull_qa_evidence.py                 # newest run of android-verify
    python3 tools/pull_qa_evidence.py --run 47030833548
"""

from __future__ import annotations

import argparse
import glob
import json
import os
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEST = os.path.join(ROOT, "qa/screenshots-4.1")


def gh(*args: str, timeout: int = 300) -> tuple[int, str]:
    p = subprocess.run(["gh", *args], cwd=ROOT, capture_output=True, text=True, timeout=timeout)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def newest_run() -> str | None:
    code, out = gh("run", "list", "--workflow=android-verify.yml", "--limit", "20",
                   "--json", "databaseId,headSha,conclusion")
    if code != 0:
        return None
    for run in json.loads(out):
        # Any run can carry screenshots; a red run is often the honest one (guards failed).
        return str(run["databaseId"])
    return None


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--run", default=None)
    ap.add_argument("--keep", action="store_true", help="keep the temporary download folder")
    args = ap.parse_args()

    run_id = args.run or newest_run()
    if not run_id:
        print("could not determine a run id", file=sys.stderr)
        return 1
    print(f"run {run_id}")

    work = tempfile.mkdtemp(prefix="skqa-")
    # A run that failed the test still uploads: `--allow-failed` is not needed for artifacts,
    # but the artifacts must be requested explicitly when the run is red.
    code, out = gh("run", "download", run_id, "--dir", work, "--name", "screenshots-4.1")
    if code != 0:
        print("screenshots-4.1 not downloadable:", out.strip()[:400], file=sys.stderr)
    gh("run", "download", run_id, "--dir", work, "--name", "instrumentation-results")

    images = sorted(glob.glob(os.path.join(work, "**", "*.png"), recursive=True))
    if not images:
        print(f"no PNG in the artefacts (looked under {work})", file=sys.stderr)
        return 1
    os.makedirs(DEST, exist_ok=True)

    # The device writes manifest.txt / missing.txt next to the screenshots.
    for name in ("manifest.txt", "missing.txt"):
        found = glob.glob(os.path.join(work, "**", name), recursive=True)
        if found:
            shutil.copy2(found[0], os.path.join(DEST, name))
            print(f"{name}: {sum(1 for _ in open(found[0], encoding='utf-8'))} lines")

    copied = 0
    for src in images:
        base = os.path.basename(src)
        shutil.copy2(src, os.path.join(DEST, base))
        copied += 1
    print(f"copied {copied} screenshots into {os.path.relpath(DEST, ROOT)}")

    # Also keep the hierarchy dumps and logcat: they are how a claim gets checked later.
    for pattern in ("*.xml", "*.txt"):
        for src in glob.glob(os.path.join(work, "**", pattern), recursive=True):
            base = os.path.basename(src)
            if base in ("manifest.txt", "missing.txt"):
                continue
            target = os.path.join(DEST, base)
            if not os.path.exists(target):
                shutil.copy2(src, target)

    if not args.keep:
        shutil.rmtree(work, ignore_errors=True)
    else:
        print("kept at", work)
    return 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""Persistent, resumable independent-audit runner.

Runs the FreePi CLI (GLM Flash, a free model) in an isolated session and asks it to audit
the actual changed files, then write a structured report into docs/4.2/audit/.

Design points required by the mission:
  * checkpoints + resume          -> docs/4.2/audit/state.json (scope hash per round)
  * bounded retries with back-off -> --retries, exponential sleep
  * timeouts                      -> --timeout per attempt, hard kill of the pty
  * structured reports            -> round-<N>-glm.md with a required finding format
  * no credential handling        -> the CLI authenticates itself; nothing here reads a key

Usage:
  python3 harness/audit_runner.py --round 1 --base 791769c
  python3 harness/audit_runner.py --round 2 --files app/src/main/java/.../Player2.kt
  python3 harness/audit_runner.py --status
  python3 harness/audit_runner.py --round 1 --resume      # skip if already done
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
AUDIT = ROOT / "docs/4.2/audit"
STATE = AUDIT / "state.json"
LOG = AUDIT / "runner.log"

REQUIRED_HEADER = "## Findings"

PROMPT = """You are the independent auditor for SK Player 4.2 (Android, Compose, Media3 1.4.1).
Work in this repository. Read the REAL source files listed below with your file tools before you
judge anything - do not trust this summary and do not guess.

Files in scope:
{files}

Recent change summary:
{summary}

Audit these dimensions, in this order:
1. Correctness: would this actually work at runtime? Look for no-op code, wrong API use,
   Media3 misuse, missing listener wiring, state that never updates, values read back from the
   wrong object.
2. Honesty of features: any control that looks functional but does nothing, any claim in code or
   comments that the implementation does not support.
3. Lifecycle and stability: activity/process recreation, audio session lifetime, release paths,
   leaks, background/foreground, PiP.
4. Gestures and accessibility: touch target sizes, gesture conflicts, content descriptions,
   semantics.
5. Performance: unnecessary recomposition, per-frame allocations, duplicated collectors.

Write your report to this exact path: {report}
Format it exactly like this:

# GLM audit round {round}
model: <your model name>
scope: <short scope description>
## Findings
### G{round}-01 | <SEVERITY critical|high|medium|low> | <file:line>
- evidence: <what in the code proves it>
- repro: <how to trigger it>
- expected: <correct behaviour>
- actual: <what happens>
- suggested fix: <specific change>
- verification requirement: <how the fix must be proven>
(repeat for each finding; if you find nothing at a severity, say so)
## Not audited / limits
<what you could not check, and why>
## End
AUDIT-DONE

Rules: only report findings you can point to in the code. Never invent line numbers. Do not modify
any file other than the report. When the report file is written, reply with the single word:
AUDIT-DONE
"""


def now():
    return time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())


def load_state():
    if STATE.exists():
        return json.loads(STATE.read_text())
    return {"rounds": {}, "created": now()}


def save_state(state):
    AUDIT.mkdir(parents=True, exist_ok=True)
    STATE.write_text(json.dumps(state, indent=2) + "\n")


def log(line):
    AUDIT.mkdir(parents=True, exist_ok=True)
    with LOG.open("a") as fh:
        fh.write(f"{now()} {line}\n")


def scoped_files(args):
    files = list(args.files or [])
    if args.base:
        out = subprocess.run(
            ["git", "diff", "--name-only", args.base, "--", "*.kt", "*.kts"],
            cwd=ROOT, capture_output=True, text=True).stdout
        files += [f for f in out.splitlines() if f.strip()]
    if args.untracked:
        out = subprocess.run(["git", "ls-files", "--others", "--exclude-standard"],
                             cwd=ROOT, capture_output=True, text=True).stdout
        files += [f for f in out.splitlines() if f.endswith(".kt")]
    seen, uniq = set(), []
    for f in files:
        if f and f not in seen and (ROOT / f).exists():
            seen.add(f)
            uniq.append(f)
    return uniq


def git_summary(base):
    if not base:
        return "(not given)"
    out = subprocess.run(["git", "log", "--oneline", f"{base}..HEAD"], cwd=ROOT,
                         capture_output=True, text=True).stdout.strip()
    stat = subprocess.run(["git", "diff", "--stat", base], cwd=ROOT,
                          capture_output=True, text=True).stdout.strip().splitlines()
    return (out[:1200] + "\n" + "\n".join(stat[-6:])).strip()


def run_once(files, summary, round_no, report, timeout):
    prompt = PROMPT.format(files="\n".join(f"- {f}" for f in files),
                           summary=summary, report=str(report.relative_to(ROOT)),
                           round=round_no)
    env = dict(os.environ, GLM_CWD=str(ROOT))
    cmd = [sys.executable, str(ROOT / "harness/glm_pty.py"), "ask", prompt,
           "--model", os.environ.get("SK_AUDIT_MODEL", "GLM"),
           "--timeout", str(timeout), "--done-file", str(report)]
    t0 = time.time()
    p = subprocess.run(cmd, cwd=ROOT, env=env, capture_output=True, text=True, timeout=timeout + 240)
    dur = time.time() - t0
    log(f"attempt round={round_no} rc={p.returncode} dur={dur:.0f}s")
    (AUDIT / f"round-{round_no}-pty.log").write_text(p.stdout[-20000:] + "\n---stderr---\n" + p.stderr[-4000:])
    ok = report.exists() and report.stat().st_size > 200 and REQUIRED_HEADER in report.read_text(errors="replace")
    return ok, dur


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--round", type=int)
    ap.add_argument("--base")
    ap.add_argument("--files", nargs="*")
    ap.add_argument("--untracked", action="store_true")
    ap.add_argument("--retries", type=int, default=3)
    ap.add_argument("--timeout", type=int, default=900)
    ap.add_argument("--resume", action="store_true")
    ap.add_argument("--force", action="store_true")
    ap.add_argument("--status", action="store_true")
    args = ap.parse_args()

    AUDIT.mkdir(parents=True, exist_ok=True)
    state = load_state()
    if args.status or not args.round:
        print(json.dumps(state, indent=2))
        return 0

    files = scoped_files(args)
    if not files:
        print("no files in scope")
        return 2
    scope_hash = hashlib.sha256("\n".join(files).encode()).hexdigest()[:16]
    key = f"round-{args.round}"
    prev = state["rounds"].get(key)
    if prev and prev.get("status") == "done" and prev.get("scope") == scope_hash and not args.force:
        print(f"{key} already done for this scope ({scope_hash}); use --force to redo")
        return 0
    if args.resume and prev and prev.get("status") == "running":
        log(f"{key} resuming after interrupted attempt")

    report = AUDIT / f"round-{args.round}-glm.md"
    summary = git_summary(args.base)
    state["rounds"][key] = {"status": "running", "scope": scope_hash, "files": files,
                            "started": now(), "attempts": prev.get("attempts", 0) if prev else 0}
    save_state(state)
    log(f"{key} start files={len(files)} scope={scope_hash}")

    ok = False
    for attempt in range(1, args.retries + 1):
        state["rounds"][key]["attempts"] = state["rounds"][key].get("attempts", 0) + 1
        save_state(state)
        try:
            ok, dur = run_once(files, summary, args.round, report, args.timeout)
        except subprocess.TimeoutExpired:
            log(f"{key} attempt {attempt} hard timeout")
            ok, dur = False, args.timeout
        if ok:
            state["rounds"][key].update(status="done", finished=now(), duration_s=round(dur, 1),
                                        report=str(report.relative_to(ROOT)))
            save_state(state)
            print(f"{key} done -> {report.relative_to(ROOT)}")
            return 0
        wait = min(60, 10 * attempt)
        log(f"{key} attempt {attempt} failed, sleeping {wait}s")
        time.sleep(wait)

    state["rounds"][key].update(status="failed", finished=now())
    save_state(state)
    print(f"{key} FAILED after {args.retries} attempts; see {LOG.relative_to(ROOT)}")
    return 1


if __name__ == "__main__":
    sys.exit(main())

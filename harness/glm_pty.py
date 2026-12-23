#!/usr/bin/env python3
"""Drive the FreePi CLI in a pty so an isolated session can be used non-interactively.

Why this exists: the installed FreePi CLI (v0.6.30) is an interactive TUI with no headless
prompt flag, and the SDK route needs a provider credential store the SDK cannot build itself
(that is where "No API key found for undefined" came from). Driving the real CLI in a pty uses
the owner's existing authenticated provider, never reads or prints a credential, and gives a
genuine separate agent session.

Usage:
  glm_pty.py list                 # start a session, print the /model catalog, exit
  glm_pty.py ask "<prompt>" [--model NAME] [--timeout 900] [--out FILE]
  glm_pty.py send "<keys>"        # debugging helper

The script never prints environment variables or files from ~/.free-pi.
"""
import os
import pty
import re
import select
import signal
import subprocess
import sys
import time

ANSI = re.compile(rb"\x1b\[[0-9;?]*[a-zA-Z]|\x1b\][^\x07]*\x07|\x1b[()][B0]|\x1b[=>]|\x1b\[\?[0-9]+[hl]")
CTRL = re.compile(rb"[\x00-\x08\x0b-\x1f\x7f]")


def start(cwd, cols=200, rows=50):
    env = dict(os.environ)
    env.update({
        "TERM": "xterm-256color",
        "COLUMNS": str(cols),
        "LINES": str(rows),
        "FREEPI_NO_AUTO_UPDATE": "1",
        "FREEPI_NO_GRAVITY_PIXEL": "1",
        "FREEPI_HERDR": "0",
    })
    m, s = pty.openpty()
    p = subprocess.Popen(
        ["npx", "free-pi-cli", "--new"],
        cwd=cwd, env=env, stdin=s, stdout=s, stderr=s,
        preexec_fn=os.setsid, close_fds=True,
    )
    os.close(s)
    return p, m


def drain(fd, buf, quiet=6.0, hard=90.0):
    """Read until the pane has been quiet for `quiet` seconds (or `hard` seconds total)."""
    start = time.time()
    last = time.time()
    while True:
        r, _, _ = select.select([fd], [], [], 0.4)
        if r:
            try:
                chunk = os.read(fd, 65536)
            except OSError:
                break
            if not chunk:
                break
            buf += chunk
            last = time.time()
        now = time.time()
        if now - last > quiet or now - start > hard:
            break
    return buf


def clean(buf):
    txt = ANSI.sub(b"", buf)
    txt = CTRL.sub(b"", txt)
    return txt.decode("utf-8", "replace")


def screen(text, rows=50):
    lines = [l.rstrip() for l in text.splitlines()]
    lines = [l for l in lines if l.strip()]
    return "\n".join(lines[-rows:])


def type_text(fd, text, enter=True, chunk=48):
    data = text.encode()
    for i in range(0, len(data), chunk):
        os.write(fd, data[i:i + chunk])
        time.sleep(0.02)
    if enter:
        time.sleep(0.2)
        os.write(fd, b"\r")


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 2
    mode = args[0]
    model = None
    timeout = 900
    out = None
    done_file = None
    prompt_parts = []
    i = 1
    while i < len(args):
        a = args[i]
        if a == "--model":
            model = args[i + 1]; i += 2; continue
        if a == "--timeout":
            timeout = int(args[i + 1]); i += 2; continue
        if a == "--out":
            out = args[i + 1]; i += 2; continue
        if a == "--done-file":
            done_file = args[i + 1]; i += 2; continue
        prompt_parts.append(a); i += 1
    prompt = " ".join(prompt_parts)

    cwd = os.environ.get("GLM_CWD", "/tmp/glm-session")
    os.makedirs(cwd, exist_ok=True)
    p, fd = start(cwd)
    buf = b""
    try:
        buf = drain(fd, buf, quiet=8.0, hard=120.0)
        if mode == "list":
            type_text(fd, "/model")
            buf = drain(fd, buf, quiet=8.0, hard=90.0)
        else:
            if model:
                # the v0.6.30 CLI has no --model flag, so pick from the selector by filter text
                type_text(fd, "/model")
                buf = drain(fd, buf, quiet=7.0, hard=90.0)
                type_text(fd, model)
                buf = drain(fd, buf, quiet=5.0, hard=45.0)
                os.write(fd, b"\r")
                buf = drain(fd, buf, quiet=6.0, hard=45.0)
                # Do not let a silently ignored selector turn this into an audit by another model:
                # the header must name the model we asked for.
                header = clean(buf)
                if model.upper() not in header.upper():
                    print(f"MODEL-NOT-SELECTED: asked for {model}", flush=True)
                    print(screen(header, rows=60))
                    return 3
            type_text(fd, prompt)
            deadline = time.time() + timeout
            idle_since = None
            last_pause_reply = 0.0
            while time.time() < deadline:
                buf = drain(fd, buf, quiet=2.0, hard=5.0)
                tail_now = clean(buf)[-6000:]
                if "paused after" in tail_now and "Continue" in tail_now and time.time() - last_pause_reply > 3.0:
                    # The CLI pauses interactive sessions after 40 turns; keep the audit moving
                    # until its own deadline/report completion.
                    os.write(fd, b"\r")
                    last_pause_reply = time.time()
                    idle_since = None
                    continue
                if done_file:
                    try:
                        done_path = os.path.join(cwd, done_file)
                        if os.path.exists(done_path) and os.path.getsize(done_path) > 200:
                            with open(done_path, errors="replace") as fh:
                                if "## Findings" in fh.read():
                                    break
                    except OSError:
                        pass
                tail = clean(buf)[-12000:]
                working = any(marker in tail for marker in (
                    "Working", "Waiting for model", "Writing response", "Running ", "Reading ",
                    "Read ", "Thought", "esc to interrupt", "Thinking",
                ))
                if working:
                    idle_since = None
                elif idle_since is None:
                    idle_since = time.time()
                elif time.time() - idle_since > (90.0 if done_file else 6.0):
                    break
        text = clean(buf)
        view = screen(text, rows=60)
        if out:
            with open(out, "w") as fh:
                fh.write(view)
        print(view)
        return 0
    finally:
        try:
            os.killpg(os.getpgid(p.pid), signal.SIGTERM)
        except ProcessLookupError:
            pass
        time.sleep(0.5)
        try:
            os.killpg(os.getpgid(p.pid), signal.SIGKILL)
        except ProcessLookupError:
            pass
        os.close(fd)


if __name__ == "__main__":
    sys.exit(main())

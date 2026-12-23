#!/usr/bin/env python3
"""Deterministic local media server for SK Player StreamBoost / Rescue benchmarks.

Supports HTTP Range (needed for seeking), per-profile throttling and one forced
mid-stream outage followed by recovery. Control endpoint: /control?profile=...&...
"""
import argparse
import json
import os
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

STATE = {
    "profile": "clean",
    "rate_bps": 0,
    "drop_at": 0,
    "outage_s": 0,
    "dropped": False,
    "blocked_until": 0.0,
    "requests": 0,
    "bytes": 0,
    "events": [],
}
LOCK = threading.Lock()
FILE_PATH = ""


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *args):
        pass

    def _json(self, obj, status=200):
        data = json.dumps(obj).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        parsed = urlparse(self.path)
        if parsed.path == "/control":
            q = parse_qs(parsed.query)
            with LOCK:
                STATE["profile"] = q.get("profile", ["clean"])[0]
                STATE["rate_bps"] = int(q.get("rate_bps", ["0"])[0])
                STATE["drop_at"] = int(q.get("drop_at", ["0"])[0])
                STATE["outage_s"] = float(q.get("outage_s", ["0"])[0])
                STATE["dropped"] = False
                STATE["blocked_until"] = 0.0
                STATE["requests"] = 0
                STATE["bytes"] = 0
                STATE["events"] = []
            self._json(STATE)
            return
        if parsed.path == "/stats":
            with LOCK:
                self._json(STATE)
            return
        if parsed.path != "/b2bench.mp4":
            self.send_error(404)
            return
        with LOCK:
            profile = STATE["profile"]
            rate = STATE["rate_bps"]
            drop_at = STATE["drop_at"]
            outage = STATE["outage_s"]
            blocked_until = STATE["blocked_until"]
            STATE["requests"] += 1
            if profile == "drop" and not STATE["dropped"] and STATE["bytes"] >= drop_at > 0:
                STATE["dropped"] = True
                STATE["blocked_until"] = time.time() + outage
                STATE["events"].append({"t": time.time(), "event": "outage_start", "outage_s": outage})
                blocked_until = STATE["blocked_until"]
            if time.time() < blocked_until:
                STATE["events"].append({"t": time.time(), "event": "rejected_during_outage"})
                # Drop the TCP connection without an HTTP response: a real network outage,
                # not an HTTP 503 that clients classify as a permanent server refusal.
                try:
                    self.connection.shutdown(2)
                except OSError:
                    pass
                return

        size = os.path.getsize(FILE_PATH)
        start, end = 0, size - 1
        rng = self.headers.get("Range")
        if rng and rng.startswith("bytes="):
            spec = rng[6:].split(",")[0].strip()
            a, _, b = spec.partition("-")
            start = int(a) if a else 0
            if b:
                end = min(int(b), size - 1)
            elif not a:
                start = max(0, size - int(b))
        if start >= size or start < 0:
            self.send_response(416)
            self.send_header("Content-Range", f"bytes */{size}")
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        length = end - start + 1
        self.send_response(206 if rng else 200)
        self.send_header("Content-Type", "video/mp4")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.send_header("Content-Length", str(length))
        self.end_headers()

        chunk = 16 * 1024
        sent = 0
        with open(FILE_PATH, "rb") as fh:
            fh.seek(start)
            while sent < length:
                n = min(chunk, length - sent)
                if profile == "throttle" and rate > 0:
                    # Pace before sending so transfer stays at the configured byte rate.
                    pass
                t0 = time.time()
                data = fh.read(n)
                if not data:
                    break
                try:
                    self.wfile.write(data)
                    self.wfile.flush()
                except (BrokenPipeError, ConnectionResetError):
                    return
                with LOCK:
                    STATE["bytes"] += len(data)
                    should_drop = (profile == "drop" and not STATE["dropped"]
                                   and STATE["bytes"] >= STATE["drop_at"] > 0)
                    if should_drop:
                        STATE["dropped"] = True
                        STATE["blocked_until"] = time.time() + STATE["outage_s"]
                        STATE["events"].append({"t": time.time(), "event": "connection_dropped", "outage_s": STATE["outage_s"]})
                if should_drop:
                    # Abrupt close simulates a dropped connection (not a clean HTTP end).
                    try:
                        self.connection.shutdown(2)
                    except OSError:
                        pass
                    return
                sent += len(data)
                if profile == "throttle" and rate > 0:
                    target = sent / rate
                    elapsed = time.time() - t0
                    if target > elapsed:
                        time.sleep(min(0.25, target - elapsed))
                elif profile == "clean":
                    time.sleep(0.001)


def main():
    global FILE_PATH
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8765)
    ap.add_argument("--file", default="/tmp/b2bench.mp4")
    ap.add_argument("--profile", default="clean")
    ap.add_argument("--rate-kbps", type=int, default=0)
    args = ap.parse_args()
    FILE_PATH = args.file
    with LOCK:
        STATE["profile"] = args.profile
        STATE["rate_bps"] = args.rate_kbps * 1000
    server = ThreadingHTTPServer(("127.0.0.1", args.port), Handler)
    print(f"serving {FILE_PATH} on 127.0.0.1:{args.port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Local network media server for the final 4.2 network-streaming certification.

Serves:
  /mp4/stream.mp4   HTTP progressive with Range + drop/throttle control
  /hls/index.m3u8   HLS VOD (10 s + 2 s segments)
  /dash/manifest.mpd DASH VOD
  /live/index.m3u8  rolling live HLS playlist (no ENDLIST, advancing MEDIA-SEQUENCE)
  /control?profile=...&drop_at=...&outage_s=...&rate_bps=...
  /stats

Usage: python3 harness/final_net_server.py [port]
"""
import json
import os
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
NETFIX = "/tmp/netfix"
MP4 = os.environ.get("SK_NET_MP4", "/tmp/ClipOne.mp4")
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8099

STATE = {
    "profile": "clean", "rate_bps": 0, "drop_at": 0, "outage_s": 0.0,
    "dropped": False, "blocked_until": 0.0, "requests": 0, "bytes": 0, "events": [],
}
LOCK = threading.Lock()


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

    def _bytes(self, data, ctype, status=200):
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        p = urlparse(self.path)
        path = p.path
        q = parse_qs(p.query)
        if path not in ("/stats", "/control"):
            with LOCK:
                STATE["requests"] += 1
        if path == "/control":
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
        if path == "/stats":
            with LOCK:
                self._json(STATE)
            return
        if path == "/mp4/stream.mp4":
            self.serve_mp4()
            return
        if path == "/hls/index.m3u8":
            data = open(os.path.join(NETFIX, "hls", "index.m3u8"), "rb").read()
            self._bytes(data, "application/vnd.apple.mpegurl")
            return
        if path.startswith("/hls/"):
            name = os.path.basename(path)
            fp = os.path.join(NETFIX, "hls", name)
            if os.path.exists(fp):
                ctype = "video/mp2t" if name.endswith(".ts") else "application/octet-stream"
                self._bytes(open(fp, "rb").read(), ctype)
            else:
                self.send_error(404)
            return
        if path == "/dash/manifest.mpd":
            data = open(os.path.join(NETFIX, "dash", "manifest.mpd"), "rb").read()
            self._bytes(data, "application/dash+xml")
            return
        if path.startswith("/dash/"):
            name = os.path.basename(path)
            fp = os.path.join(NETFIX, "dash", name)
            if os.path.exists(fp):
                ctype = "video/iso.segment" if name.endswith(".m4s") else "application/octet-stream"
                self._bytes(open(fp, "rb").read(), ctype)
            else:
                self.send_error(404)
            return
        if path == "/live/index.m3u8":
            # rolling live HLS: two repeating segments, sequence advances every 10 s
            seq = int(time.time() // 10)
            lines = [
                "#EXTM3U",
                "#EXT-X-VERSION:3",
                "#EXT-X-TARGETDURATION:10",
                f"#EXT-X-MEDIA-SEQUENCE:{seq}",
                "#EXTINF:10.000000,",
                "/hls/seg_00.ts",
                "#EXTINF:2.000000,",
                "/hls/seg_01.ts",
            ]
            self._bytes(("\n".join(lines) + "\n").encode(), "application/vnd.apple.mpegurl")
            return
        self.send_error(404)

    def serve_mp4(self):
        with LOCK:
            profile = STATE["profile"]
            drop_at = STATE["drop_at"]
            outage = STATE["outage_s"]
            blocked_until = STATE["blocked_until"]
            if time.time() < blocked_until:
                STATE["events"].append({"t": time.time(), "event": "rejected_during_outage"})
                try:
                    self.connection.shutdown(2)
                except OSError:
                    pass
                return
            if profile == "drop" and not STATE["dropped"] and STATE["bytes"] >= drop_at > 0:
                STATE["dropped"] = True
                STATE["blocked_until"] = time.time() + outage
                STATE["events"].append({"t": time.time(), "event": "outage_start", "outage_s": outage})
                blocked_until = STATE["blocked_until"]
        if time.time() < blocked_until:
            try:
                self.connection.shutdown(2)
            except OSError:
                pass
            return
        size = os.path.getsize(MP4)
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
        sent = 0
        with open(MP4, "rb") as fh:
            fh.seek(start)
            while sent < length:
                n = min(32 * 1024, length - sent)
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
                                   and STATE["bytes"] >= drop_at > 0)
                    if should_drop:
                        STATE["dropped"] = True
                        STATE["blocked_until"] = time.time() + outage
                        STATE["events"].append({"t": time.time(), "event": "connection_dropped",
                                                "outage_s": outage})
                if should_drop:
                    try:
                        self.connection.shutdown(2)
                    except OSError:
                        pass
                    return
                sent += len(data)
                if profile == "throttle" and STATE["rate_bps"] > 0:
                    time.sleep(len(data) / STATE["rate_bps"])


if __name__ == "__main__":
    print(f"serving on 0.0.0.0:{PORT}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()

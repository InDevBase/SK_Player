#!/usr/bin/env python3
"""Generates the multi-track QA fixture used by the emulator harness.

Phase 4 of the 4.1 mission asks for local media with **multiple audio tracks and embedded
subtitle tracks**: without them the deck's Audio track and Subtitles controls can only ever open
the system picker, which is why those two states were recorded as N/A in earlier rounds.

The file is produced from ffmpeg's synthetic sources only - no downloaded media:

* video:  testsrc, 640x360, 120 s, H.264
* audio 1: 440 Hz sine (the muxed default)
* audio 2: 880 Hz sine, a second real audio track
* subs:   SubRip embedded in Matroska (Media3 reads SubRip from MKV as a text track)

Usage: python3 tools/make_track_fixture.py <output.mkv>
"""

import subprocess
import sys
import tempfile
from pathlib import Path

SRT = """1
00:00:00,000 --> 00:00:30,000
SK Player QA subtitle line one

2
00:00:30,000 --> 00:01:30,000
SK Player QA subtitle line two
"""


def main() -> int:
    out = Path(sys.argv[1] if len(sys.argv) > 1 else "fixture-tracks.mkv")
    out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        srt = Path(tmp) / "fixture.srt"
        srt.write_text(SRT, encoding="utf-8")
        cmd = [
            "ffmpeg", "-y", "-loglevel", "error",
            "-f", "lavfi", "-i", "testsrc=size=640x360:rate=25:duration=120",
            "-f", "lavfi", "-i", "sine=frequency=440:duration=120",
            "-f", "lavfi", "-i", "sine=frequency=880:duration=120",
            "-i", str(srt),
            "-map", "0:v:0", "-map", "1:a:0", "-map", "2:a:0", "-map", "3:s:0",
            "-c:v", "libx264", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "96k",
            "-c:s", "srt",
            "-metadata:s:a:0", "language=eng", "-metadata:s:a:0", "title=English",
            "-metadata:s:a:1", "language=tam", "-metadata:s:a:1", "title=Tamil",
            "-metadata:s:s:0", "language=eng",
            "-shortest", str(out),
        ]
        result = subprocess.run(cmd, capture_output=True, text=True)
        if result.returncode != 0:
            print("ffmpeg failed:", result.stderr.strip()[:500])
            return result.returncode
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-show_entries", "stream=index,codec_type,codec_name",
         "-of", "csv=p=0", str(out)],
        capture_output=True, text=True,
    )
    print(probe.stdout.strip())
    print(out, out.stat().st_size, "bytes")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

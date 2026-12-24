#!/usr/bin/env python3
"""Repeated cold-start benchmark on Emuly (app launch -> player playing).

Uses only SK Player's own process; does not touch unrelated apps. Emuly debug bridge is
used to read state. Writes raw per-run TSV + JSON with median/p95.
"""
import argparse
import json
import re
import statistics
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "harness"))
import b2_emuly_test as e  # noqa: E402

OUT = ROOT / "research/4.2-evidence/hardening"


def parse_state():
    line = e.debug_state() or ""
    d = {}
    for m in re.finditer(r"(\w+)=([^\s]+)", line):
        d[m.group(1)] = m.group(2)
    return d


def pss_kb():
    txt = e.sh_out("dumpsys", "meminfo", e.PKG)
    m = re.search(r"TOTAL\s+(\d+)", txt)
    return int(m.group(1)) if m else 0


def set_prefs(pro: bool):
    e.sh("run-as", e.PKG, "mkdir", "-p", "shared_prefs")
    if pro:
        e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_on.xml", "shared_prefs/sk_test_entitlement.xml")
        e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_on.xml", "shared_prefs/sk_stream_boost.xml")
    else:
        e.sh("run-as", e.PKG, "cp", "/data/local/tmp/ent_off.xml", "shared_prefs/sk_test_entitlement.xml")
        e.sh("run-as", e.PKG, "cp", "/data/local/tmp/boost_off.xml", "shared_prefs/sk_stream_boost.xml")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--label", required=True)
    ap.add_argument("--runs", type=int, default=10)
    ap.add_argument("--pro", action="store_true")
    ap.add_argument("--url", default="file:///sdcard/Movies/B2OwnerTest/ClipOne.mp4")
    args = ap.parse_args()
    set_prefs(args.pro)
    rows = []
    for i in range(args.runs):
        e.sh("am", "force-stop", e.PKG)
        time.sleep(0.5)
        t0 = time.time()
        out = e.sh_out("am", "start", "-W", "-a", "android.intent.action.VIEW",
                       "-d", args.url, "-t", "video/mp4", "-n", e.MAIN)
        start_wall = (time.time() - t0) * 1000
        m = re.search(r"WaitTime:\s*(\d+)", out)
        wait_ms = int(m.group(1)) if m else -1
        # sample state until playing; API roundtrip gives ~1s granularity
        st = {}
        for _ in range(18):
            st = parse_state()
            if st.get("playing") == "true" and int(float(st.get("dur", 0) or 0)) > 0:
                break
            time.sleep(0.4)
        total_ms = (time.time() - t0) * 1000
        pss = pss_kb()
        rows.append({
            "run": i + 1, "wait_ms": wait_ms, "start_cmd_ms": round(start_wall, 1),
            "total_to_playing_ms": round(total_ms, 1), "pss_kb": pss,
            "playing": st.get("playing"), "decoder": st.get("decoder"),
            "kind": st.get("kind"), "sbMode": st.get("sbMode"),
            "sbCache": st.get("sbCache"),
        })
        print(json.dumps(rows[-1]), flush=True)
        e.sh("am", "force-stop", e.PKG)
    waits = [r["wait_ms"] for r in rows if r["wait_ms"] >= 0]
    totals = [r["total_to_playing_ms"] for r in rows]
    summary = {
        "label": args.label, "pro": args.pro, "runs": args.runs, "url": args.url,
        "wait_median_ms": round(statistics.median(waits), 1) if waits else None,
        "wait_p95_ms": round(sorted(waits)[max(0, int(len(waits) * 0.95) - 1)], 1) if waits else None,
        "total_median_ms": round(statistics.median(totals), 1),
        "total_p95_ms": round(sorted(totals)[max(0, int(len(totals) * 0.95) - 1)], 1),
        "pss_median_kb": round(statistics.median([r["pss_kb"] for r in rows]), 1),
        "all_playing": all(r["playing"] == "true" for r in rows),
        "rows": rows,
    }
    OUT.mkdir(parents=True, exist_ok=True)
    prefix = f"startup-{args.label}-{'pro' if args.pro else 'normal'}"
    (OUT / f"{prefix}.json").write_text(json.dumps(summary, indent=2) + "\n")
    with (OUT / f"{prefix}.tsv").open("w") as fh:
        fh.write("run\twait_ms\tstart_cmd_ms\ttotal_to_playing_ms\tpss_kb\tplaying\tdecoder\tkind\tsbMode\tsbCache\n")
        for r in rows:
            fh.write("\t".join(str(r[k]) for k in
                ("run", "wait_ms", "start_cmd_ms", "total_to_playing_ms", "pss_kb",
                 "playing", "decoder", "kind", "sbMode", "sbCache")) + "\n")
    print(json.dumps({k: v for k, v in summary.items() if k != "rows"}, indent=2))


if __name__ == "__main__":
    main()

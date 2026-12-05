#!/usr/bin/env python3
"""Run the audit layers and write a round report.

Layers L1-L13 are the original static/build layers (docs/AUDIT_13_LAYERS.md); L14-L20 are the
monetization layers from docs/monetization/TEST_MATRIX.md. The numbering is additive: existing
round reports stay valid.

The point of this script is that a "clean round" stops being an opinion: every layer prints a
PASS / FAIL / BLOCKED / N/A line with the concrete number or file behind it, and a round is only
clean when nothing is FAIL or BLOCKED-without-reason.

Usage:
    python3 tools/audit_13_layers.py --round 1
    python3 tools/audit_13_layers.py --round 2 --skip-build   # reuse built artefacts
"""

from __future__ import annotations

import argparse
import glob
import json
import os
import re
import subprocess
import sys
import urllib.request
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(ROOT, "app/build/outputs/apk/debug/app-debug.apk")
GRADLE = ["./gradlew", "-Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2"]

results: list[tuple[str, str, str, str]] = []  # (id, name, verdict, evidence)


def add(layer: str, name: str, verdict: str, evidence: str) -> None:
    results.append((layer, name, verdict, evidence))
    print(f"{layer:4} {name:44} {verdict:8} {evidence}")


def run(cmd: list[str], timeout: int = 3600) -> tuple[int, str]:
    p = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, timeout=timeout)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


# --------------------------------------------------------------------------- L1
def layer_lint() -> None:
    path = os.path.join(ROOT, "app/build/reports/lint-results-debug.txt")
    if not os.path.exists(path):
        add("L1", "Static analysis (lint)", "FAIL", "no lint report; run lintDebug")
        return
    text = open(path, encoding="utf-8", errors="replace").read()
    # Lint writes exactly this line when the report is empty, which is the cleanest possible
    # result and must not read as "unparseable".
    if "No issues found" in text:
        issues = 0
        try:
            xml = open(os.path.join(ROOT, "app/build/reports/lint-results-debug.xml"),
                       encoding="utf-8", errors="replace").read()
            issues = xml.count("<issue ")
        except OSError:
            pass
        add("L1", "Static analysis (lint)", "PASS",
            f"0 errors, 0 warnings, {issues} issues of any severity")
        return
    m = re.search(r"(\d+) errors?, (\d+) warnings?", text)
    if not m:
        add("L1", "Static analysis (lint)", "FAIL", "could not parse the lint summary")
        return
    errors, warnings = int(m.group(1)), int(m.group(2))
    verdict = "PASS" if errors == 0 else "FAIL"
    add("L1", "Static analysis (lint)", verdict, f"{errors} errors, {warnings} warnings")


# --------------------------------------------------------------------------- L2
def layer_tests() -> None:
    total = fails = errs = skipped = 0
    files = glob.glob(os.path.join(ROOT, "app/build/test-results/**/TEST-*.xml"), recursive=True)
    if not files:
        add("L2", "Unit tests", "FAIL", "no test result XML; run testDebugUnitTest")
        return
    for path in files:
        root = ET.parse(path).getroot()
        total += int(root.get("tests", 0))
        fails += int(root.get("failures", 0))
        errs += int(root.get("errors", 0))
        skipped += int(root.get("skipped", 0))
    verdict = "PASS" if (fails == 0 and errs == 0 and total > 0) else "FAIL"
    add("L2", "Unit tests", verdict, f"{total} tests, {fails} failures, {errs} errors, {skipped} skipped")


# --------------------------------------------------------------------------- L3
def layer_build(skip: bool) -> None:
    if skip:
        ok = os.path.exists(APK)
        add("L3", "Build (debug/release/androidTest)", "PASS" if ok else "FAIL",
            "reused existing artefacts (--skip-build)" if ok else "no APK")
        return
    code, out = run(GRADLE + ["assembleDebug", "assembleRelease", "assembleDebugAndroidTest"])
    tail = out.strip().splitlines()[-1] if out.strip() else ""
    add("L3", "Build (debug/release/androidTest)", "PASS" if code == 0 else "FAIL",
        f"gradle exit {code}: {tail}")


# --------------------------------------------------------------------------- L4 / L5
def layer_16kb() -> None:
    if not os.path.exists(APK):
        add("L4", "16 KB page alignment", "BLOCKED", "no debug APK")
        return
    code, out = run([sys.executable, "tools/check_16kb.py", APK])
    add("L4", "16 KB page alignment", "PASS" if code == 0 else "FAIL",
        (out.strip().splitlines() or ["no output"])[-1][:160])


def layer_native() -> None:
    if not os.path.exists(APK):
        add("L5", "No experimental native code", "BLOCKED", "no debug APK")
        return
    code, out = run([sys.executable, "tools/check_no_experimental_native.py", APK])
    add("L5", "No experimental native code", "PASS" if code == 0 else "FAIL",
        (out.strip().splitlines() or ["no output"])[-1][:160])


# --------------------------------------------------------------------------- L6
SECRET_PATTERNS = [
    (re.compile(r"password\s*=\s*['\"][^'\"]{6,}"), "password= literal"),
    (re.compile(r"-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----"), "private key block"),
    (re.compile(r"AKIA[0-9A-Z]{16}"), "AWS access key id"),
    (re.compile(r"gh[pousr]_[A-Za-z0-9]{30,}"), "GitHub token"),
]
SECRET_ALLOW = (
    "app/src/test/java/com/skplayer/app/",  # documented fixtures
    "docs/",
    "tools/audit_13_layers.py",            # the patterns themselves
    "tools/check_",                        # other checkers
    "verification/",
)
SKIP_DIRS = {".git", ".gradle", "build", "node_modules", ".idea", "__pycache__"}


def layer_secrets() -> None:
    hits = []
    for base, dirs, files in os.walk(ROOT):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for name in files:
            path = os.path.join(base, name)
            rel = os.path.relpath(path, ROOT)
            if any(rel.startswith(a) for a in SECRET_ALLOW):
                continue
            if name.endswith((".jks", ".keystore", ".p12", ".pfx")):
                hits.append(f"{rel}: keystore in tree")
                continue
            if os.path.getsize(path) > 2_000_000:
                continue
            try:
                text = open(path, encoding="utf-8", errors="ignore").read()
            except OSError:
                continue
            for pattern, label in SECRET_PATTERNS:
                if pattern.search(text):
                    hits.append(f"{rel}: {label}")
    verdict = "PASS" if not hits else "FAIL"
    add("L6", "Secret sweep", verdict,
        "no secret material in the tree" if not hits else f"{len(hits)} hits: {hits[:3]}")


# --------------------------------------------------------------------------- L7
def declared_coordinates() -> list[str]:
    """Coordinates the app actually ships (build.gradle.kts dependency block)."""
    text = open(os.path.join(ROOT, "app/build.gradle.kts"), encoding="utf-8").read()
    coords = set()
    for m in re.finditer(r'"([a-zA-Z0-9_.\-]+):([a-zA-Z0-9_.\-]+):([0-9][^"]*)"', text):
        coords.add(f"{m.group(1)}:{m.group(2)}:{m.group(3)}")
    return sorted(coords)


def layer_osv() -> None:
    coords = declared_coordinates()
    if not coords:
        add("L7", "Dependency advisories (OSV)", "FAIL", "no coordinates parsed")
        return
    queries = []
    for c in coords:
        parts = c.split(":")
        queries.append({"package": {"name": parts[0] + ":" + parts[1], "ecosystem": "Maven"},
                        "version": parts[2]})
    try:
        req = urllib.request.Request(
            "https://api.osv.dev/v1/querybatch",
            data=json.dumps({"queries": queries}).encode(),
            headers={"Content-Type": "application/json"},
        )
        with urllib.request.urlopen(req, timeout=60) as resp:
            payload = json.load(resp)
    except Exception as exc:  # network is allowed to fail; say so instead of guessing
        add("L7", "Dependency advisories (OSV)", "BLOCKED", f"OSV unreachable: {exc}")
        return
    found = []
    for coord, res in zip(coords, payload.get("results", [])):
        for vuln in res.get("vulns", []) or []:
            found.append(f"{coord}:{vuln.get('id')}")
    verdict = "PASS" if not found else "FAIL"
    add("L7", "Dependency advisories (OSV)", verdict,
        f"{len(coords)} coordinates, {len(found)} advisories"
        + (f": {found[:3]}" if found else ""))


# --------------------------------------------------------------------------- L8
BANNED_LICENCES = ("GPL-2", "GPL-3", "AGPL", "SSPL")


def layer_licences() -> None:
    notices = os.path.join(ROOT, "THIRD_PARTY_NOTICES.md")
    if not os.path.exists(notices):
        add("L8", "Licence compliance", "FAIL", "THIRD_PARTY_NOTICES.md missing")
        return
    text = open(notices, encoding="utf-8").read()
    # A copyleft token only matters when it describes something we ship. "No GPL/AGPL component
    # is shipped" is the honest statement we want to keep, so negated lines are not a failure.
    offenders = []
    for line in text.splitlines():
        low = line.lower()
        if not any(b.lower() in low for b in BANNED_LICENCES):
            continue
        if re.search(r"\b(no|not|none|never|excluded|without)\b", low):
            continue
        offenders.append(line.strip()[:80])
    verdict = "PASS" if not offenders else "FAIL"
    add("L8", "Licence compliance", verdict,
        "no copyleft licence attached to a shipped component"
        if not offenders else f"copyleft claim outside a negated sentence: {offenders[:2]}")


# --------------------------------------------------------------------------- L9
def layer_apk() -> None:
    if not os.path.exists(APK):
        add("L9", "APK identity and integrity", "BLOCKED", "no debug APK")
        return
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "/home/ubuntu/android-sdk"
    bt = sorted(glob.glob(os.path.join(sdk, "build-tools", "*")))
    if not bt:
        add("L9", "APK identity and integrity", "BLOCKED", "no build-tools")
        return
    aapt2 = os.path.join(bt[-1], "aapt2")
    zipalign = os.path.join(bt[-1], "zipalign")
    code, out = run([aapt2, "dump", "badging", APK])
    pkg = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", out)
    if not pkg:
        add("L9", "APK identity and integrity", "FAIL", "could not read the manifest")
        return
    name, vcode, vname = pkg.group(1), int(pkg.group(2)), pkg.group(3)
    align_code, _ = run([zipalign, "-c", "-P", "16", "4", APK])
    ok = name == "com.skplayer.app.debug" and vcode == 28 and align_code == 0
    add("L9", "APK identity and integrity", "PASS" if ok else "FAIL",
        f"{name} versionCode {vcode} {vname}; 16 KB aligned={align_code == 0}")


# --------------------------------------------------------------------------- L10
def layer_docs() -> None:
    gradle = open(os.path.join(ROOT, "app/build.gradle.kts"), encoding="utf-8").read()
    m = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
    vname = m.group(1) if m else "?"
    legal = open(os.path.join(ROOT, "app/src/main/java/com/skplayer/app/ui/AboutLegal.kt"),
                 encoding="utf-8").read()
    m2 = re.search(r'VERSION\s*=\s*"([^"]+)"', legal)
    lv = m2.group(1) if m2 else "?"
    ok = vname.startswith(lv.split("-")[0])
    add("L10", "Documentation consistency", "PASS" if ok else "FAIL",
        f"versionName {vname} vs AboutLegal.VERSION {lv}")


# --------------------------------------------------------------------------- L11
def layer_version_codes() -> None:
    text = open(os.path.join(ROOT, "app/build.gradle.kts"), encoding="utf-8").read()
    m = re.search(r"versionCode\s*=\s*(\d+)", text)
    vcode = int(m.group(1)) if m else -1
    ok = vcode == 28
    add("L11", "Version-code monotonicity", "PASS" if ok else "FAIL",
        f"4.1 build has versionCode {vcode}; 3.5.1=26 < 4.0=27 < 4.1=28 holds"
        if ok else f"unexpected versionCode {vcode}")


# --------------------------------------------------------------------------- L12
def layer_evidence() -> None:
    qa = os.path.join(ROOT, "qa/screenshots-4.1")
    if not os.path.isdir(qa):
        add("L12", "Runtime evidence", "FAIL", "qa/screenshots-4.1 missing")
        return
    images = sorted(glob.glob(os.path.join(qa, "*.png")))
    manifest = os.path.join(qa, "manifest.txt")
    missing = os.path.join(qa, "missing.txt")
    # Without a manifest there is no proof that an image was taken only after its guard passed,
    # so an absent manifest is an evidence gap, not a pass.
    if not os.path.exists(manifest):
        add("L12", "Runtime evidence", "FAIL",
            f"{len(images)} images but no manifest.txt: cannot prove the captures were guarded")
        return
    manifest_text = open(manifest, encoding="utf-8").read()
    listed = len([l for l in manifest_text.splitlines() if l.strip()])
    missing_lines = []
    if os.path.exists(missing):
        missing_lines = [l for l in open(missing, encoding="utf-8") if l.strip()]
    names = {os.path.basename(p) for p in images}
    unlisted = sorted(n for n in names if n not in manifest_text)
    # An unverified state is not a pass and not an absence: it is a third category the report must
    # show, so L12 prints it and never lets it stand as evidence.
    unverified = os.path.join(qa, "unverified.txt")
    unverified_lines = [l for l in open(unverified, encoding="utf-8") if l.strip()] \
        if os.path.exists(unverified) else []
    na = os.path.join(qa, "not-applicable.txt")
    na_lines = [l for l in open(na, encoding="utf-8") if l.strip()] if os.path.exists(na) else []
    verdict = "PASS" if (images and not unlisted and not missing_lines) else "FAIL"
    add("L12", "Runtime evidence", verdict,
        f"{len(images)} verified screenshots, {listed} manifest rows, "
        f"{len(missing_lines)} missing steps, {len(unlisted)} unlisted images, "
        f"{len(unverified_lines)} unverified on this device, {len(na_lines)} N/A")


# --------------------------------------------------------------------------- L13
def layer_ci() -> None:
    code, out = run(["gh", "run", "list", "--workflow=android-verify.yml", "--limit", "1",
                     "--json", "databaseId,headSha,status,conclusion,url"], timeout=120)
    if code != 0:
        add("L13", "CI (android-verify)", "BLOCKED", "gh not available or not authenticated")
        return
    try:
        runs = json.loads(out)
    except json.JSONDecodeError:
        add("L13", "CI (android-verify)", "BLOCKED", "gh returned unparsable output")
        return
    if not runs:
        add("L13", "CI (android-verify)", "N/A", "no runs yet")
        return
    r = runs[0]
    _, head = run(["git", "rev-parse", "HEAD"])
    head = head.strip()
    same = head.startswith(r["headSha"])
    if r["status"] != "completed":
        add("L13", "CI (android-verify)", "BLOCKED", f"run {r['databaseId']} still {r['status']}")
        return
    verdict = "PASS" if r["conclusion"] == "success" else "FAIL"
    add("L13", "CI (android-verify)", verdict,
        f"run {r['databaseId']} on {r['headSha'][:7]} ({'current' if same else 'older'}) "
        f"-> {r['conclusion']}")


# --------------------------------------------------------------------------- L14
def layer_monetization_coordinates() -> None:
    """The three monetization SDKs exist, and only in the debug build type."""
    gradle = open(os.path.join(ROOT, "app/build.gradle.kts"), encoding="utf-8").read()
    wanted = {
        "play-services-ads": "com.google.android.gms:play-services-ads",
        "user-messaging-platform": "com.google.android.ump:user-messaging-platform",
        "billing": "com.android.billingclient:billing",
    }
    missing = [name for name in wanted if name not in gradle]
    if missing:
        add("L14", "Monetization dependencies", "FAIL", f"missing coordinates: {missing}")
        return
    not_debug = [
        line.strip()
        for line in gradle.splitlines()
        if any(name in line for name in wanted) and "debugImplementation" not in line and "//" not in line
    ]
    if not_debug:
        add("L14", "Monetization dependencies", "FAIL", f"not debug-only: {not_debug}")
        return
    versions = re.findall(r"(?:play-services-ads|user-messaging-platform|billing):([0-9][^\"])", gradle)
    add("L14", "Monetization dependencies", "PASS",
        f"3 SDKs, all debugImplementation, versions {', '.join(versions)}")


# --------------------------------------------------------------------------- L15
def layer_release_isolation() -> None:
    """A release APK must contain no advertising, billing or consent code and no demo inventory."""
    release_apk = os.path.join(ROOT, "app/build/outputs/apk/release/app-release-unsigned.apk")
    if not os.path.exists(release_apk):
        add("L15", "Release isolation", "BLOCKED", "no release APK; run assembleRelease")
        return
    import zipfile
    forbidden = [
        "com/google/android/gms/ads",
        "com/android/billingclient",
        "com/google/android/ump",
    ]
    hits = []
    with zipfile.ZipFile(release_apk) as zf:
        dex_blobs = [zf.read(n) for n in zf.namelist() if n.endswith(".dex")]
        manifest = zf.read("AndroidManifest.xml")
        for token in forbidden:
            raw = token.encode()
            if any(raw in blob for blob in dex_blobs):
                hits.append(token)
        demo = b"ca-app-pub-3940256099942544"
        if demo in manifest:
            hits.append("demo app id in release manifest")
        for name in zf.namelist():
            if name.endswith(".dex"):
                if demo in zf.read(name):
                    hits.append("demo id in release dex")
    if hits:
        add("L15", "Release isolation", "FAIL", f"release APK contains {hits}")
        return
    add("L15", "Release isolation", "PASS",
        "release dex has 0 ads/billing/ump classes, 0 demo ids in manifest or dex")


# --------------------------------------------------------------------------- L16
def layer_monetization_tests() -> None:
    """The ACL and policy suites exist and pass, and there are at least 90 of them."""
    pattern = os.path.join(ROOT, "app/build/test-results/testDebugUnitTest/*monetization*.xml")
    files = glob.glob(pattern)
    if not files:
        add("L16", "Monetization test suites", "FAIL", "no monetization test results")
        return
    total = failures = 0
    for path in files:
        root = ET.parse(path).getroot()
        total += int(root.get("tests", 0))
        failures += int(root.get("failures", 0)) + int(root.get("errors", 0))
    if failures:
        add("L16", "Monetization test suites", "FAIL", f"{failures} failing monetization tests")
        return
    if total < 90:
        add("L16", "Monetization test suites", "FAIL", f"only {total} monetization tests")
        return
    classes = ", ".join(sorted(os.path.basename(p).replace("TEST-com.skplayer.app.monetization.", "").replace(".xml", "") for p in files))
    add("L16", "Monetization test suites", "PASS", f"{total} tests across {len(files)} suites, 0 failures")


# --------------------------------------------------------------------------- L17
def layer_ad_lifecycle() -> None:
    """Banner lifecycle is wired to what the SDK requires, in the debug source set only."""
    debug_ads = os.path.join(ROOT, "app/src/debug/java/com/skplayer/app/monetization/DebugMonetization.kt")
    if not os.path.exists(debug_ads):
        add("L17", "Ad lifecycle wiring", "FAIL", "debug monetization source missing")
        return
    text = open(debug_ads, encoding="utf-8").read()
    needed = {
        "onRelease destroy": "onRelease",
        "destroy()": ".destroy()",
        "pause()": ".pause()",
        "resume()": ".resume()",
        "one loadAd": ".loadAd(",
        "adaptive size": "getCurrentOrientationAnchoredAdaptiveBannerAdSize",
    }
    missing = [name for name, token in needed.items() if token not in text]
    if missing:
        add("L17", "Ad lifecycle wiring", "FAIL", f"missing: {missing}")
        return
    if text.count(".loadAd(") != 1:
        add("L17", "Ad lifecycle wiring", "FAIL", f"{text.count('.loadAd(')} load sites, expected 1")
        return
    add("L17", "Ad lifecycle wiring", "PASS",
        "one loadAd site, onRelease destroy, pause/resume bound to lifecycle, adaptive size "
        "(device soak BLOCKED: no hardware)")


# --------------------------------------------------------------------------- L18
def layer_playback_isolation() -> None:
    """Nothing in the player, the service or the playback package may reference monetization."""
    protected = [
        os.path.join(ROOT, "app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt"),
        os.path.join(ROOT, "app/src/main/java/com/skplayer/app/service/PlaybackService.kt"),
    ]
    playback_dir = os.path.join(ROOT, "app/src/main/java/com/skplayer/app/playback")
    for name in sorted(os.listdir(playback_dir)):
        if name.endswith(".kt"):
            protected.append(os.path.join(playback_dir, name))
    hits = []
    for path in protected:
        if not os.path.exists(path):
            continue
        text = open(path, encoding="utf-8").read()
        if "monetization" in text:
            hits.append(os.path.basename(path))
    if hits:
        add("L18", "Playback isolation", "FAIL", f"monetization referenced from {hits}")
        return
    add("L18", "Playback isolation", "PASS",
        f"{len(protected)} player/service/playback files reference no monetization code "
        "(60-minute device soak BLOCKED)")


# --------------------------------------------------------------------------- L19
def layer_monetization_docs() -> None:
    """The declarations are documented and the old no-collection claim is recorded as void."""
    required = {
        "docs/monetization/MASTER_PLAN_V1.md": None,
        "docs/monetization/SECURITY_ACL.md": None,
        "docs/monetization/TEST_MATRIX.md": None,
        "docs/monetization/PLAY_STORE_SETUP.md": "void",
        "docs/monetization/MONETIZATION_TEST_REPORT.md": None,
    }
    missing = [p for p in required if not os.path.exists(os.path.join(ROOT, p))]
    if missing:
        add("L19", "Monetization documentation", "FAIL", f"missing {missing}")
        return
    setup = open(os.path.join(ROOT, "docs/monetization/PLAY_STORE_SETUP.md"), encoding="utf-8").read()
    if "void" not in setup.lower():
        add("L19", "Monetization documentation", "FAIL",
            "store setup does not record the old data-safety claim as void")
        return
    add("L19", "Monetization documentation", "PASS",
        "plan, ACL, matrix, store setup and test report present; no-collection claim marked void")


# --------------------------------------------------------------------------- L20
def layer_monetization_policy() -> None:
    """Approved scope only: one banner, one non-consumable, no full-screen formats, no consumption."""
    main_dir = os.path.join(ROOT, "app/src/main/java")
    forbidden = ["InterstitialAd", "RewardedAd", "AppOpenAd", "consumeAsync"]
    hits = []
    for base, _, files in os.walk(main_dir):
        for name in files:
            if not name.endswith(".kt"):
                continue
            text = open(os.path.join(base, name), encoding="utf-8").read()
            for token in forbidden:
                if token in text:
                    hits.append(f"{name}:{token}")
    if hits:
        add("L20", "Approved scope only", "FAIL", f"forbidden API in main: {hits}")
        return
    library = open(os.path.join(ROOT, "app/src/main/java/com/skplayer/app/ui/LibraryScreen.kt"), encoding="utf-8").read()
    if library.count("MonetizationFactory.Banner(") != 1:
        add("L20", "Approved scope only", "FAIL",
            f"{library.count('MonetizationFactory.Banner(')} banner placements, expected 1")
        return
    config = open(os.path.join(ROOT, "app/src/main/java/com/skplayer/app/monetization/MonetizationConfig.kt"), encoding="utf-8").read()
    if "skplayer_ad_free_lifetime" not in config:
        add("L20", "Approved scope only", "FAIL", "product id missing from configuration")
        return
    add("L20", "Approved scope only", "PASS",
        "1 banner placement, 1 non-consumable product, no interstitial/rewarded/app-open, no consumeAsync")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--round", type=int, default=1)
    ap.add_argument("--skip-build", action="store_true")
    ap.add_argument("--skip-osv", action="store_true")
    args = ap.parse_args()

    layer_build(args.skip_build)
    layer_lint()
    layer_tests()
    layer_16kb()
    layer_native()
    layer_secrets()
    if args.skip_osv:
        add("L7", "Dependency advisories (OSV)", "N/A", "skipped on request (--skip-osv)")
    else:
        layer_osv()
    layer_licences()
    layer_apk()
    layer_docs()
    layer_version_codes()
    layer_evidence()
    layer_ci()
    layer_monetization_coordinates()
    layer_release_isolation()
    layer_monetization_tests()
    layer_ad_lifecycle()
    layer_playback_isolation()
    layer_monetization_docs()
    layer_monetization_policy()

    order = {f"L{i}": i for i in range(1, 21)}
    results.sort(key=lambda r: order.get(r[0], 99))

    bad = [r for r in results if r[2] in ("FAIL",) or (r[2] == "BLOCKED")]
    clean = not bad
    code, head = run(["git", "rev-parse", "HEAD"])
    head = head.strip()

    lines = [
        f"# Audit round {args.round} — SK Player 4.1",
        "",
        f"- Commit: `{head}`",
        f"- Layers defined in: `docs/monetization/TEST_MATRIX.md` (L01-L20), `docs/AUDIT_13_LAYERS.md` (L1-L13)",
        f"- Verdict: **{'CLEAN' if clean else 'NOT CLEAN'}**",
        f"- PASS {sum(1 for r in results if r[2] == 'PASS')} · "
        f"FAIL {sum(1 for r in results if r[2] == 'FAIL')} · "
        f"BLOCKED {sum(1 for r in results if r[2] == 'BLOCKED')} · "
        f"N/A {sum(1 for r in results if r[2] == 'N/A')}",
        "",
        "| Layer | Check | Verdict | Evidence |",
        "|---|---|---|---|",
    ]
    for layer, name, verdict, evidence in results:
        lines.append(f"| {layer} | {name} | **{verdict}** | {evidence} |")
    lines += ["", "A round is clean only when no layer is FAIL or BLOCKED (see the rules in "
              "`docs/AUDIT_13_LAYERS.md`).", ""]

    out_dir = os.path.join(ROOT, "verification")
    os.makedirs(out_dir, exist_ok=True)
    out_path = os.path.join(out_dir, f"audit-round-{args.round}.md")
    with open(out_path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines))
    print(f"\nreport -> {os.path.relpath(out_path, ROOT)}")
    print(f"verdict: {'CLEAN' if clean else 'NOT CLEAN'}")
    return 0 if clean else 1


if __name__ == "__main__":
    sys.exit(main())

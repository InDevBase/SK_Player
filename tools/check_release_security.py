#!/usr/bin/env python3
"""Verify release APK contains zero debug entitlement overrides or debug bridge code."""
import sys
import zipfile


FORBIDDEN_DEX_STRINGS = [
    b"sk_test_entitlement",
    b"registerDebugBridge",
    b"Debug bridge is disabled in release builds",
    b"com.skplayer.app.DEBUG",
    b"Premium Feature Tester",
    b"PREVIEW BUILD ONLY",
    b"SKDEBUG",
]


def main() -> int:
    if len(sys.argv) != 2:
        print(f"Usage: {sys.argv[0]} <app-release-unsigned.apk>", file=sys.stderr)
        return 2
    apk_path = sys.argv[1]
    dex_count = 0
    hits = []
    with zipfile.ZipFile(apk_path, "r") as zf:
        for name in zf.namelist():
            if name.startswith("classes") and name.endswith(".dex"):
                dex_count += 1
                data = zf.read(name)
                for needle in FORBIDDEN_DEX_STRINGS:
                    if needle in data:
                        hits.append((name, needle.decode("utf-8", "replace")))
    assert dex_count > 0, f"No classes*.dex found in {apk_path}"
    if hits:
        print(f"FAIL release security scan ({apk_path}): forbidden debug strings found: {hits}", file=sys.stderr)
        return 1
    print(f"PASS release security scan ({apk_path}): {dex_count} DEX files scanned, 0 debug entitlement/bridge symbols")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

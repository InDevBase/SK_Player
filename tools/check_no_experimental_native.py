#!/usr/bin/env python3
"""Fail if an experimental native library is packaged into a production artifact.

libass is built and verified in CI but must stay **experimental** until (a) ASS/SSA rendering
has passed a device test and (b) the bundled licences are reviewed. This guard makes that a
machine-checked rule instead of a promise: the APK/AAB is scanned for native objects and any
`.so` outside the allow-list (the Compose graphics path library) fails the build job.

Usage: tools/check_no_experimental_native.py <apk-or-aab>
"""
import sys
import zipfile

# Libraries that are part of the verified baseline. Anything else needs a licence review and
# a device test before it may ship.
ALLOWED = {
    "libandroidx.graphics.path.so",
}


def main(path: str) -> int:
    with zipfile.ZipFile(path) as z:
        libs = [n for n in z.namelist() if n.endswith(".so")]
    unexpected = []
    for name in libs:
        base = name.rsplit("/", 1)[-1]
        if base in ALLOWED:
            print(f"  allowed   {name}")
        else:
            unexpected.append(name)
            print(f"  REJECTED  {name}")
    if unexpected:
        print(
            f"FAIL: {len(unexpected)} experimental native library/libraries would ship; "
            "libass stays out until it passes a device test and licence review.",
        )
        return 1
    print(f"OK: {len(libs)} native library/libraries packaged, all on the allow-list")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))

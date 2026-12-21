#!/usr/bin/env bash
# Verify a built AAB/APK: checksums, bundle structure, signature and certificate.
set -uo pipefail
fail=0
for f in "$@"; do
  echo "=== $f"
  sha256sum "$f"
  case "$f" in
    *.aab)
      python3 - "$f" <<'PYEOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1]); n = z.namelist()
ok = True
for label, pred in (("base module", lambda x: 'base/manifest/AndroidManifest.xml' in x),
                    ("BundleConfig.pb", lambda x: 'BundleConfig.pb' in x),
                    ("DEX in base", lambda x: any(v.startswith('base/dex/') for v in x))):
    hit = bool(pred(n))
    print(f"  {label}: {'present' if hit else 'MISSING'}"); ok &= hit
sig = [v for v in n if v.startswith('META-INF/') and v.endswith(('.RSA', '.DSA', '.EC'))]
print("  upload signature:", sig if sig else "ABSENT (unsigned)")
ok &= bool(sig)
sys.exit(0 if ok else 1)
PYEOF
      [ $? -eq 0 ] || fail=1
      jarsigner -verify "$f" >/dev/null 2>&1 && echo "  jarsigner: verified" || { echo "  jarsigner: NOT verified"; fail=1; }
      ;;
    *.apk)
      apksigner_bin="${APKSIGNER:-$(command -v apksigner || true)}"
      if [ -z "$apksigner_bin" ] && [ -d "$HOME/android-sdk/build-tools" ]; then
        apksigner_bin="$(find "$HOME/android-sdk/build-tools" -maxdepth 2 -type f -name apksigner | sort -V | tail -1)"
      fi
      if [ -n "$apksigner_bin" ] && [ -x "$apksigner_bin" ]; then
        "$apksigner_bin" verify --print-certs "$f" || fail=1
      else
        echo "  apksigner not available"; fail=1
      fi
      ;;
  esac
done
exit $fail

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
                    ("BundleConfig.pb", lambda x: x == 'BundleConfig.pb'),
                    ("DEX in base", lambda x: any(v.startswith('base/dex/') for v in x))):
    hit = any(pred(v) for v in n)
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
      if command -v apksigner >/dev/null; then apksigner verify --print-certs "$f" || fail=1
      else echo "  apksigner not available"; fi
      ;;
  esac
done
exit $fail

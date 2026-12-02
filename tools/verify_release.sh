#!/usr/bin/env bash
# Verify a built AAB/APK: checksums, bundle structure, signature and certificate.
set -uo pipefail
fail=0
for f in "$@"; do
  echo "=== $f"
  sha256sum "$f"
  case "$f" in
    *.aab)
      unzip -l "$f" | grep -qE "base/manifest/AndroidManifest.xml" && echo "  bundle contains base module" || { echo "  MISSING base module"; fail=1; }
      unzip -l "$f" | grep -q "BundleConfig.pb" && echo "  BundleConfig.pb present" || { echo "  MISSING BundleConfig.pb"; fail=1; }
      if unzip -p "$f" META-INF/UPLOAD.RSA >/dev/null 2>&1; then echo "  upload signature: present"; else echo "  upload signature: ABSENT (unsigned)"; fi
      ;;
    *.apk)
      if command -v apksigner >/dev/null; then apksigner verify --print-certs "$f" || fail=1
      else echo "  apksigner not available"; fi
      ;;
  esac
done
exit $fail

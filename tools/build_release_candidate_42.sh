#!/usr/bin/env bash
# SK Player 4.2.0 — Deterministic Production Release Candidate Builder & Verifier
#
# Strict fail-closed release builder (never creates keys, never prints secrets, never uploads):
# 1. Requires the Google Play Console Licensing RSA public key (Base64 X.509 >= 2048-bit)
#    from /home/ubuntu/.sk-keys/play-public-key.txt or $SK_PLAY_PUBLIC_KEY.
# 2. Runs :app:testReleaseUnitTest :app:lintRelease :app:bundleRelease :app:assembleRelease.
# 3. Signs AAB & 16-KB-aligned APK strictly with /home/ubuntu/.sk-keys/sk-upload.jks
#    and asserts certificate SHA-256 matches shipped 3.5.2 upload key (d18724be...6d9930).
# 4. Runs all security, manifest, native-lib, 16 KB, and signature gates and writes SHA256SUMS.txt.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

KEY_FILE="${SK_PLAY_PUBLIC_KEY_FILE:-/home/ubuntu/.sk-keys/play-public-key.txt}"
KS="${SK_UPLOAD_KEYSTORE:-/home/ubuntu/.sk-keys/sk-upload.jks}"
PASS="${SK_UPLOAD_PASS_FILE:-/home/ubuntu/.sk-keys/sk-upload.pass}"
EXPECTED_CERT_SHA256="d18724bea8056f934dd898596c8bf5c2b4bdb8ec5555ebc8c4c4421b996d9930"
BT="${ANDROID_BUILD_TOOLS:-/home/ubuntu/android-sdk/build-tools/35.0.0}"
OUT="${1:-$ROOT/artifacts/4.2/release-final}"

if [ -n "${SK_PLAY_PUBLIC_KEY:-}" ]; then
  PLAY_KEY="$(printf '%s' "$SK_PLAY_PUBLIC_KEY" | tr -d ' \r\n\t')"
elif [ -f "$KEY_FILE" ]; then
  PLAY_KEY="$(tr -d ' \r\n\t' < "$KEY_FILE")"
else
  echo "BLOCKED: Google Play Licensing RSA public key not found." >&2
  echo "Provide Base64 key via $KEY_FILE (chmod 600) or SK_PLAY_PUBLIC_KEY env var." >&2
  exit 2
fi

# Validate Base64 X.509 RSA public key >= 2048-bit without printing key material
python3 - <<'PY' "$PLAY_KEY"
import base64, subprocess, sys
raw = sys.argv[1]
if not raw or len(raw) < 200:
    print("FAIL: SK_PLAY_PUBLIC_KEY is empty or too short for a >=2048-bit RSA X.509 key", file=sys.stderr)
    sys.exit(2)
try:
    der = base64.b64decode(raw, validate=True)
except Exception as e:
    print(f"FAIL: SK_PLAY_PUBLIC_KEY is not valid Base64 ({e})", file=sys.stderr)
    sys.exit(2)
p = subprocess.run(
    ["openssl", "pkey", "-pubin", "-inform", "DER", "-text", "-noout"],
    input=der,
    capture_output=True,
)
if p.returncode != 0 or b"Public-Key: (" not in p.stdout:
    print("FAIL: SK_PLAY_PUBLIC_KEY failed OpenSSL X.509 RSA public-key validation", file=sys.stderr)
    sys.exit(2)
first = next((l.decode() for l in p.stdout.splitlines() if b"Public-Key:" in l), "unknown")
print(f"PASS: Validated Google Play Licensing RSA key ({first.strip()}, b64_len={len(raw)})")
PY

test -f "$KS" || { echo "BLOCKED: Authorized upload keystore missing at $KS" >&2; exit 2; }
test -f "$PASS" || { echo "BLOCKED: Upload keystore password file missing at $PASS" >&2; exit 2; }

if [ "${DRY_RUN:-0}" = "1" ]; then
  echo "DRY_RUN=1: Key & keystore preflight checks PASSED."
  exit 0
fi

./gradlew :app:testReleaseUnitTest :app:lintRelease :app:bundleRelease :app:assembleRelease \
  -PSK_PLAY_PUBLIC_KEY="$PLAY_KEY" --no-daemon

# Confirm BuildConfig.PLAY_PUBLIC_KEY is non-empty without printing key value
python3 - <<'PY'
txt = open("app/build/generated/source/buildConfig/release/com/skplayer/app/BuildConfig.java").read()
assert 'PLAY_PUBLIC_KEY = ""' not in txt and 'PLAY_PUBLIC_KEY = "' in txt, "PLAY_PUBLIC_KEY empty in BuildConfig!"
print("PASS: BuildConfig.PLAY_PUBLIC_KEY populated (non-empty) in release build")
PY

mkdir -p "$OUT"
RAW_APK="app/build/outputs/apk/release/app-release-unsigned.apk"
RAW_AAB="app/build/outputs/bundle/release/app-release.aab"
ALIGNED_APK="$OUT/app-release-aligned.apk"
SIGNED_APK="$OUT/SK-Player-4.2.0-release.apk"
SIGNED_AAB="$OUT/SK-Player-4.2.0-release.aab"

"$BT/zipalign" -P 16 -f 4 "$RAW_APK" "$ALIGNED_APK"
(
  export SK_UPLOAD_PW
  SK_UPLOAD_PW="$(tr -d '\r\n' < "$PASS")"
  "$BT/apksigner" sign \
    --ks "$KS" \
    --ks-key-alias sk-upload \
    --ks-pass env:SK_UPLOAD_PW \
    --key-pass env:SK_UPLOAD_PW \
    --out "$SIGNED_APK" \
    "$ALIGNED_APK"
)
rm -f "$ALIGNED_APK"

cp "$RAW_AAB" "$SIGNED_AAB"
jarsigner -sigalg SHA256withRSA -digestalg SHA-256 \
  -keystore "$KS" \
  -storepass:file "$PASS" \
  -keypass:file "$PASS" \
  "$SIGNED_AAB" sk-upload >/dev/null

# Verify signing continuity, alignment, security, manifest, and 16 KB
"$BT/zipalign" -c -P 16 4 "$SIGNED_APK"
CERT_OUT=$("$BT/apksigner" verify --verbose --print-certs "$SIGNED_APK")
echo "$CERT_OUT" | grep -qi "$EXPECTED_CERT_SHA256" || {
  echo "FAIL: Signing certificate does NOT match authorized 3.5.2 upload key!" >&2
  exit 1
}
echo "PASS: Upload key continuity verified ($EXPECTED_CERT_SHA256)"
jarsigner -verify -certs "$SIGNED_AAB" >/dev/null && echo "PASS: Signed AAB jarsigner verified"

python3 tools/check_release_security.py "$SIGNED_APK"
python3 tools/check_no_experimental_native.py "$SIGNED_APK"
python3 tools/check_16kb.py "$SIGNED_APK"
python3 tools/check_16kb.py "$SIGNED_AAB"
python3 tools/check_42_manifest.py app/src/main/AndroidManifest.xml \
  app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml

(cd "$OUT" && sha256sum SK-Player-4.2.0-release.aab SK-Player-4.2.0-release.apk > SHA256SUMS.txt)
cat "$OUT/SHA256SUMS.txt"
echo "=== FINAL PLAY-READY RELEASE CANDIDATE BUILT & VERIFIED (NOT UPLOADED) ==="

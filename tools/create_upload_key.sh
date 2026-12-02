#!/usr/bin/env bash
# Create the SK Player Google Play *upload* key. RUN THIS ON THE OWNER'S MACHINE,
# never in CI and never inside the repository working tree for the keystore itself.
#
#   ./create_upload_key.sh ~/keys/sk-upload.jks
#
# The keystore and its passwords must then be:
#   * backed up twice on offline media / a password manager,
#   * entered into the build only through the four SK_UPLOAD_* environment variables,
#   * never committed, never pasted into a chat, an issue or a build log.
set -euo pipefail
OUT="${1:?usage: $0 <path-to-new-keystore>}"
ALIAS="${SK_UPLOAD_KEY_ALIAS:-sk-upload}"
if [ -e "$OUT" ]; then echo "refusing to overwrite existing $OUT" >&2; exit 1; fi
mkdir -p "$(dirname "$OUT")"
read -r -s -p "new keystore password: " P1; echo
read -r -s -p "repeat password: " P2; echo
[ "$P1" = "$P2" ] || { echo "passwords differ" >&2; exit 1; }
keytool -genkeypair -v -keystore "$OUT" -storetype PKCS12 -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=SK Player Upload, OU=Release, O=SK Player, C=IN" \
  -storepass "$P1" -keypass "$P1"
keytool -list -v -keystore "$OUT" -storepass "$P1" | grep -E "Alias|SHA256|Valid"
cat <<EOF

Next steps:
1. Back up $OUT offline (two copies) and store the password in a password manager.
2. Export for this shell only:
     export SK_UPLOAD_KEYSTORE=$OUT
     export SK_UPLOAD_KEYSTORE_PASSWORD='***'
     export SK_UPLOAD_KEY_ALIAS=$ALIAS
     export SK_UPLOAD_KEY_PASSWORD='***'
3. Build the signed bundle: ./gradlew bundleRelease
4. Verify: tools/verify_release.sh artifacts/3.5.1/*.aab artifacts/3.5.1/*.apk
EOF

# SK Player 4.1 — installation, upgrade and signing checklist

**Package** `com.skplayer.app` · **versionName** 4.1.0 · **versionCode** 28 (Play has 26 from 3.5.1)
**Upload key certificate SHA-256** `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`
(same key that signed 3.5.1 — verified read-only with `keytool -list -v`; no key was created,
rotated or printed by this build).

## 1. Artifacts

| File | Purpose |
|---|---|
| `SK-Player-4.1.0-rc1-debug.apk` | Development build, id `com.skplayer.app.debug`, installs beside the published app |
| `SK-Player-4.1.0-rc1-release.apk` | Release build signed with the **upload** key, for sideload checks |
| `SK-Player-4.1.0-rc1-release-unsigned.apk` | Same build, unsigned, for the owner's own signing pipeline |
| `SK-Player-4.1.0-rc1-release.aab` | Signed bundle (upload key) for Play Console |
| `SK-Player-4.1.0-rc1-release-unsigned.aab` | Unsigned bundle if the owner prefers to sign elsewhere |
| `SHA256SUMS.txt` | Checksums for every file above |

Verify everything before installing:

```bash
cd artifacts/4.1
sha256sum -c SHA256SUMS.txt
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs SK-Player-4.1.0-rc1-release.apk | head -2
jarsigner -verify SK-Player-4.1.0-rc1-release.aab
```

## 2. Install decisions

| Situation | Use | Why |
|---|---|---|
| Try 4.1 next to the published app | `-rc1-debug.apk` | Different application id; the Play-installed app can never be replaced |
| Check the exact release binary on a device | `-rc1-release.apk` | Only works if the Play version is **not** installed; artifact signature differs from the Play app-signing key |
| Upgrade a device that already has 3.5.1 from Play | Upload the `.aab` to an internal/closed testing track and update from Play | An in-place update must carry the app signing key, which only Play holds |
| Store submission | `-rc1-release.aab` (signed) | Play accepts bundles only |

**Signature mismatch is expected**, not a defect: Google Play re-signs every uploaded bundle with
the app signing key. A sideloaded upload-key APK therefore cannot update a Play-installed app, and
`INSTALL_FAILED_UPDATE_INCOMPATIBLE` in that case is the correct answer, not a bug.

## 3. Upgrade path from 3.5.1 (versionCode 26)

1. 4.1.0 is `versionCode 28`, `versionName 4.1.0`, same package, same signing lineage → Play treats
   it as a normal update.
2. Local data is untouched: `SharedPreferences` for resume positions, hidden folders, queue,
   subtitle/audio timing, equalizer and background-playback opt-in keep their keys. 4.1 adds a
   resume-point snapshot path but still reads the legacy keys.
3. No downgrade migration is performed. Downgrading from 4.1 to 3.5.1 is safe (the formats are the
   same) but 4.1-only settings are simply ignored.
4. Nothing in 4.1 requests a new runtime permission. The first 4.1 launch therefore shows no new
   permission prompt.

## 4. Signing the bundle (only if the owner re-signs)

```bash
export SK_KEYSTORE="$HOME/keys/sk-upload.jks"
export SK_KEY_ALIAS="sk-upload"
# passwords: read from the owner's password manager, never from the repository
jarsigner -keystore "$SK_KEYSTORE" -signedjar SK-Player-4.1.0-release.aab \
  SK-Player-4.1.0-rc1-release-unsigned.aab "$SK_KEY_ALIAS"
jarsigner -verify -verbose -certs SK-Player-4.1.0-release.aab | tail -3
keytool -printcert -jarfile SK-Player-4.1.0-release.aab | grep SHA256
```

The last command must print the fingerprint at the top of this file. If it does not, **stop**: the
bundle would be rejected as belonging to a different app.

## 5. Pre-upload checklist

- [ ] `sha256sum -c SHA256SUMS.txt` passes for every file being uploaded.
- [ ] `jarsigner -verify` passes on the bundle; the certificate fingerprint matches the table above.
- [ ] `aapt2 dump badging` shows `com.skplayer.app`, `versionCode 28`, `versionName 4.1.0`,
      `targetSdkVersion 36`, `minSdkVersion 26`.
- [ ] `python3 tools/check_16kb.py` passes on the release APK and on every `.so`.
- [ ] `python3 tools/check_no_experimental_native.py` reports libass absent.
- [ ] `docs/store/DATA_SAFETY.md` and `docs/store/PERMISSIONS_DECLARATION.md` still match the
      manifest (no new permissions in 4.1).
- [ ] `docs/RELEASE_NOTES_4.1.md` is the text used for the Play release notes.
- [ ] `DEVICE_ACCEPTANCE_CHECKLIST.md` is signed off for at least one physical device.
- [ ] Staged rollout starts at a small percentage (see `docs/store/DEPLOYMENT_AND_ROLLBACK_4.1.md`).

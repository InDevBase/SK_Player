# SK Player 4.2 morning handover

The application code is on `InDevBase/SK_Player` branch `develop/4.2`. Work started at `8c967fa` and the packaged app sources end at `889fad3`. The other clone and both main branches were left alone. No Play publication, billing transaction or production signing took place.

## What changed

| Where | Result |
| --- | --- |
| Player → Audio → Stereo mode | Original, Mono, Left to both, Right to both and Swap. Changes take effect on the next processed stereo PCM16 buffer. Other formats pass through. The setting belongs to the engine. |
| Player → Audio → Synchronization | Opens audio timing. Subtitle synchronization remains separate. |
| Settings → SK Player Premium | One non-consumable product, localized Play price, checkout and restore. The app remains ad-free in both tiers. No advertising SDK, subscription or additional theme SKU was introduced. |
| Settings → Appearance | The original B2 Blue, Emerald, Violet and Amber remain free. Emerald Signature, Midnight AMOLED, Royal Sapphire and Obsidian Gold share the lifetime grant. New palettes require Premium by default. Selecting AMOLED chooses dark mode. |
| Network → StreamBoost | The existing free mode remains available. Pro adds adaptive extended buffering and bounded VOD caching. Metered connections, battery saver, low memory and low storage disable disk caching. Start a new engine after entitlement or streaming preference changes. |
| Settings → Premium | Change launcher icon, clear streaming cache or cycle 16, 32 and 64 MiB limits. The new limit applies when the process reopens the cache. |
| Player → Tools → Premium tools | Cycle long press speed and swipe distance. Save or remove a speed, aspect and stereo profile for the current video. Refresh diagnostics for buffer, decoder output, frame drops, sync and network counters. |
| Player → Audio → Equalizer | Three saved presets. Band counts must match the current device. Gains are bounded to its effect range. |

## Free audit

The default stereo path preserves samples. Tests cover sync padding, direct buffers, live switching, channel sums, opposite peaks and incomplete frames. The original gesture defaults remain a 60-second full-width swipe and 2× hold. Free palette fallback, local playback and StreamBoost restrictions have policy coverage. No ads run on startup, in playback or elsewhere. A launcher manifest error introduced during the icon change was caught before final packaging and corrected. The check rejects the original broken manifest and verifies the single default launcher, optional alternate and Media3 service in all merged variants.

## Premium audit

The 4.1 monetization checkpoint `65ad6aa` supplied the product ID `skplayer_ad_free_lifetime`, ownership policy, Keystore seal format and cache tests. Billing Library 8.3.0 queries INAPP, uses Play's formatted one-time offer price and rechecks inventory on resume and restore. The app verifies package, SKU, state, token and the signature of the original JSON. A pending purchase alone gives no access. The verified lifetime cache supports offline startup. An authoritative empty inventory removes the grant. Acknowledgement has bounded retries and the next ownership refresh retries unacknowledged purchases. This is client-side verification. No server-side verification is claimed.

## Evidence and limitations

- Phase 1 passed 406 tests per release and preview variant. Phase 2 passed 451 release tests. The integrated run passed 456 each in debug, preview and release, with zero failures, errors or skips. Counts overlap across variants. After the manifest correction Gradle reused unchanged JVM results.
- Release lint completed with zero errors and 31 warnings. These comprise 24 Kotlin extension suggestions, three redundant SDK guards, two synchronous preference writes, one service intent warning and one fixed-orientation warning. The first pass had 481 errors. Explicit Media3 opt-ins and Android version checks resolved them.
- Host rendering uses Robolectric 4.14.1 with Android 14 native graphics at 390 × 844 dp. The Free and Premium screens use fixture inputs. Review covers the appearance, Premium, settings, network, empty library, folder, search, hidden folders, playback preferences and About surfaces. Actual playback, every dialog, large font, accessibility services, rotations and OEM behavior still require device QA.
- Qwen2.5-Coder 0.5B Instruct ran locally on mixer, Free and Premium source excerpts. Raw responses are saved. The model raised buffer-order and start-offset concerns, checked against native-order output, silence padding and JVM tests. Its billing feedback was descriptive and provided no independent security certification.
- Earlier failed and superseded logs are retained in the evidence package. The final checks govern release readiness.

## BLOCKED before distribution

1. The Play catalog, account and licensing public key were unavailable. Confirm the existing one-time product ID against the published catalog, including any additional historic IDs. Set the approved US base price of $0.99 in Play Console. Supply the app's Base64 licensing public key via the Gradle property `SK_PLAY_PUBLIC_KEY`. These builds intentionally disable checkout without that verification key. No localized price, real transaction, acknowledgement, refund or reinstall restoration was observed.
2. Use an authorized Play test track and license testers for purchase, cancel, pending, already-owned, refund, offline startup, restore after reinstall and account change. Confirm other regional prices in checkout. Review hosted privacy disclosures, Play Data safety and the next version code before release. No hosted policy was changed.
3. No connected device or KVM acceleration was available. Verify audible stereo separation, unsupported output passthrough, hardware equalizer, TV/lock-screen session controls, background transitions, PiP, cache eviction, launcher switching, performance, upgrades and UI on target phones. Do not treat host screenshots or unsigned builds as install tests.

## Reproduction

Use JDK 17, Android platform 36, Build Tools 35.0.0 and Gradle 8.11.1. The project wrapper pins Gradle. The cloud run used the matching downloaded distribution with a temporary SDK.

```sh
bash gradlew :app:testDebugUnitTest :app:testPreviewUnitTest :app:testReleaseUnitTest :app:lintRelease
bash gradlew :app:assembleRelease :app:bundleRelease
python3 tools/check_42_manifest.py app/src/main/AndroidManifest.xml app/build/intermediates/merged_manifests/*/process*Manifest/AndroidManifest.xml
bash gradlew -PrenderQa :app:testPreviewUnitTest --tests '*PremiumRenderTest' --tests '*PremiumHostTest'
```

## Optimized unsigned release outputs

Both files use application ID `com.skplayer.app`, version 4.2.0 (29), target SDK 36. The release build ran R8, resource shrinking and optimization. Both archives passed ZIP integrity, native allow-list and 16 KiB ELF checks. The APK passed zipalign. Bundletool 1.17.2 validated the AAB and the exported manifest passed the component checks. APK signature verification failed as expected for an unsigned build, and jarsigner confirmed the AAB is unsigned. The APK requires signing before installation.

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| SK-Player-4.2-release-unsigned.apk | 8,266,991 | `af392cc6a3cca9140cd26d7b1491b11a3cc9e9d4cefd22a55c104ab6f5ff9c48` |
| SK-Player-4.2-release-unsigned.aab | 12,256,837 | `ee32cc126e17238e56464c3d5d30fb207c09b4a164305cb20c559b687db70ca0` |

The cloud handover folder is `/workspace/overnight`. It includes `final.log`, `regression.log`, per-variant XML, lint reports, signature results, the packaged manifest, `package-check.log`, screenshots, local review transcripts and checksums. Use `sha256sum -c SHA256SUMS` from that folder. The APK and AAB are delivered separately from the evidence archive. The repository contains the source and report. No production credentials or app binaries were committed in this run.

## Host startup and restore check

The additional host test started PlayerApplication without Play services, retried restore and verified checkout and ownership stayed off, the launcher rejected the Premium icon, saved EQ slots remained inaccessible and the original gesture settings were retained. It passed with zero skips. Robolectric logged a temporary font directory cleanup error after execution. This did not fail the test or affect the archives. The three opt-in host tests are separate from the 456-test variant counts.

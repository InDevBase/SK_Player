# Switching advertising from demo to live inventory

This build ships **development advertising only**: the official Google demo application id and demo
anchored-adaptive banner unit are compiled into the debug build type, and the release build type
contains no advertising SDK at all. Nothing below has been done — it is the owner's checklist for the
day real IDs exist.

---

## 1. What is in the tree today

| Item | Value | Where |
|---|---|---|
| Demo app id | `ca-app-pub-3940256099942544~3347511713` | `app/src/debug/AndroidManifest.xml` |
| Demo banner unit | `ca-app-pub-3940256099942544/9214589741` | debug `buildConfigField` in `app/build.gradle.kts` |
| Ads mode (debug) | `TEST` | debug `buildConfigField` |
| Ads mode (release) | `OFF` | release `buildConfigField` |
| SDK | `play-services-ads:24.5.0` + `user-messaging-platform:4.0.0`, `debugImplementation` only | `app/build.gradle.kts` |
| Placement | one banner, library `bottomBar`, above the now-playing bar | `ui/LibraryScreen.kt` |

## 2. Why 24.5.0 and not 25.x

AdMob 25.x is compiled with Kotlin 2.3 metadata. This project builds with Kotlin 2.0.20 (pinned by
Compose 2024.09), and Kotlin refuses that metadata: `Module was compiled with an incompatible version
of Kotlin`. 24.5.0 is the newest release whose metadata this toolchain accepts, and it is a supported
line (deprecated 2027-06-30, sunset 2028-06-30 — the same dates as 25.x). Moving to 25.x is a Kotlin
upgrade decision, not an advertising one, and is out of scope here.

## 3. Steps to go live (owner)

1. **AdMob** → add app `com.skplayer.app` → create a **Banner** unit, standard anchored adaptive (not
   collapsible, not large).
2. **Privacy & messaging** → publish a GDPR message for EEA/UK/CH and enable the privacy-options
   requirement. Without it the SDK asks nobody and the app will not request ads in the EEA.
3. Provide the two ids and change the build:

   ```bash
   ./gradlew bundleRelease \
     -Psk.ads.mode=LIVE \
     -Psk.ads.appId=ca-app-pub-XXXXXXXX~YYYYYYYY \
     -Psk.ads.bannerUnitId=ca-app-pub-XXXXXXXX/ZZZZZZZZ
   ```

   (The properties are not wired into Gradle yet: doing that is part of the release wiring change,
   together with moving the three `debugImplementation` lines to `implementation` and adding the
   AdMob `<meta-data>` to `src/main/AndroidManifest.xml` with a manifest placeholder.)
4. `tools/check_release_isolation.py`-equivalent gate (`ReleaseIsolationTest`, layer L15) must still
   pass: demo ids may never appear in a release build, and a release with demo ids must resolve OFF.
5. Play Console → **Contains ads = Yes** (already required from the first SDK-linked build) and the
   advertising-ID declaration.

## 4. What must be re-verified after the switch

| Check | Why |
|---|---|
| L15 release isolation | the release APK now legally contains the SDK — the layer must assert *no demo ids* rather than *no SDK* |
| L06 consent | a real EEA device must show the form before any request |
| L03/L17 lifecycle | one `AdView`, pause/resume/destroy on a real device |
| L16 CPU/battery | banner refresh cost, measured on hardware |
| L02 placement | the banner must not move the last grid row off screen at 320 dp |
| Policy | no accidental-click cluster near the banner |

## 5. What is deliberately not here

- No interstitial, rewarded, app-open or full-screen format, and no mediation adapter.
- No ad in the player, PiP, notification, background session, settings or search.
- No ad request for an ad-free user (verified by `AdsPolicy` + ACL-20).
- No `contentUrl`, keyword or user-media data in any request.

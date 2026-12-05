# SK Player 4.1 — release candidate verification record

**Branch** `develop/4.1` · **Start** `74c4c39` · **Release-candidate commit** `99776ec`
**Package** `com.skplayer.app` · **versionName** 4.1.0 · **versionCode** 28

Everything below was executed in this environment. Anything that needs hardware is named as
BLOCKED, never as a pass.

---

## 1. Application defects found and fixed in this pass

| # | Defect | Severity | Where |
|---|---|---|---|
| A11Y-1 | The time label is a control (tap = elapsed/remaining) but announced only a bare `0:12`; nothing told a screen-reader user that it does anything. | medium | `ui/PlaybackPolicy.kt` (`timeLabelDescription`), `ui/PlayerScreen.kt` |
| A11Y-2 | Choice pills and toggle buttons exposed a `stateDescription` but not the standard `selected` semantics, so assistive technology could not report the chosen preset or an active toggle. | medium | `ui/PlayerScreen.kt` (`ChoicePill`, `PlayerIconButton`) |
| UI-1 | The now-playing bar's play/pause control was a 40 dp clickable target - below the 48 dp minimum - and its description was overwritten with a bare "Pause", discarding "Pause background audio". | medium | `ui/NowPlayingBar.kt` |
| UI-2 | The audio/subtitle track pickers used a 22 dp corner radius while every other sheet uses 28 dp; visible the moment two sheets are compared. | low | `ui/PlayerScreen.kt` |
| REPO-1 | 95 one-shot patch scripts and a stale progress backup were committed as if they were tooling. | low | `tools/` |
| DEP-1 | Two dependencies were unused: `compose.ui:ui-tooling-preview` (no `@Preview` anywhere) and `lifecycle-runtime-compose` (no `androidx.lifecycle.compose` import). | low | `app/build.gradle.kts` |

No playback, queue, storage or lifecycle behaviour was touched. The release candidate contains no
new feature.

## 2. What was deliberately not changed

- Type scale, spacing and colour tokens: they cluster tightly (9-18 sp, 8/10/12/14/16/18/20 dp) and
  a token migration is a visual refactor that cannot be verified here without screenshots a human
  can look at. Recorded as a 4.2 item.
- The bottom-sheet drag handles still differ (44 dp on the subtitle-style sheet, 36 dp elsewhere);
  unifying them shifts layouts and was not worth the visual risk in a release candidate.
- `solib`/codec policy, Media3 version, queue semantics, record of any 3.5.1 behaviour.

## 3. Gates

| Gate | Command | Result |
|---|---|---|
| Unit tests | `./gradlew testDebugUnitTest` | **335 / 335 pass**, 0 failures, 0 errors, 0 skipped |
| Static analysis | `./gradlew lintDebug` | **0 errors, 0 warnings, 0 issues of any severity** |
| Debug build | `./gradlew assembleDebug` | BUILD SUCCESSFUL |
| Release build | `./gradlew assembleRelease` | BUILD SUCCESSFUL |
| Instrumentation APK | `./gradlew assembleDebugAndroidTest` | BUILD SUCCESSFUL |
| Bundle | `./gradlew bundleRelease` | BUILD SUCCESSFUL, 951 entries, `base/` + `BundleConfig.pb` |
| 16 KB ELF alignment | `tools/check_16kb.py` on APK and every `.so` | PASS (all `PT_LOAD` ≥ 0x4000) |
| Native allow-list | `tools/check_no_experimental_native.py` | PASS - 4 `.so`, all allow-listed, libass absent |
| Dependency advisories | layer L7 (OSV) | 0 advisories over 16 coordinates |
| Secret sweep | layer L6 | clean |
| Licence audit | layer L8 | no copyleft component shipped |
| Version-code monotonicity | layer L11 | 3.5.1 = 26 < 4.0 = 27 < 4.1 = 28 |
| Dead code | `tools/find_dead_code.py` | 0 declarations with no reference outside their own file |

## 4. Runtime evidence (emulator)

Green run **`47443291534`** on the release-candidate commit `99776ec` (the job was rerun once after
an emulator failure, see below):

| Measure | Value |
|---|---|
| Verified screenshots (manifest-backed) | **43** |
| Manifest rows (one per attempted capture) | 44 |
| Missing steps (`missing.txt`) | **0** |
| Unlisted images | 0 |
| Unverified states (`unverified.txt`) | 9, each with its reason |
| Not applicable (`not-applicable.txt`) | 1 (`player-video-clean` - this build keeps controls up) |

`verification/rc1-runs.md` records every run of this mission, including the five that failed and why.
They are part of the record, not hidden: three were harness regressions introduced and then reverted
in this session, one was the emulator losing its graphics device and adb daemon, and one was the
same emulator flakiness striking the player chapter (rerun of the identical tree: green).

## 5. 13-layer audits

`python3 tools/audit_13_layers.py --round N` over the delivered tree. Rounds and results are recorded
in `verification/audit-round-*.md`; the two most recent rounds on the release-candidate commit are
the ones that count.

## 6. Signing and Play compatibility

| Item | Value |
|---|---|
| Package | `com.skplayer.app` (release), `com.skplayer.app.debug` (dev builds only) |
| versionCode / versionName | **28** / 4.1.0 - updates the Play release 26 / 3.5.1 |
| minSdk / targetSdk / compileSdk | 26 / 36 / 36 (Play requires target 35+ for new uploads) |
| ABIs | `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` |
| Upload key certificate SHA-256 | `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30` - the same key that signed 3.5.1, verified read-only; no key was created or rotated |
| New permissions vs 3.5.1 | `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS` (all required by background playback; documented in `docs/store/PERMISSIONS_DECLARATION_4.1.md`) |
| Bundle signature | `jarsigner -verify` OK, `META-INF/SK-UPLOA.{SF,RSA}` present |
| Sideload behaviour | upload-key APK does **not** install over a Play-installed copy - expected, Play re-signs with the app signing key |

## 7. Still BLOCKED (needs hardware)

Every row in `DEVICE_ACCEPTANCE_CHECKLIST.md`: notification controls, lock screen, Bluetooth,
screen-off/Doze, PiP, lip-sync, equalizer audibility, real decoders (HEVC/VP9/HDR), install-over-Play,
thermal and battery behaviour, TalkBack with a real service, and all visual judgements - the vision
tool answers HTTP 403 in this environment, so no screenshot is claimed as visually reviewed.

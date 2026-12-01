# SK PLAYER 3.5 — TEST MATRIX

## 1. Commands

All Gradle invocations need the aapt2 override on this arm64 host:

```bash
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 <tasks>
```

| Purpose | Tasks |
|---|---|
| Clean + full verification | `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` |
| Unit tests only | `testDebugUnitTest` |
| Static analysis | `lintDebug` |
| Debug artifact | `assembleDebug` |
| Instrumentation APK | `assembleDebugAndroidTest` |
| Signed release | not possible (no keystore), see §6 |

## 2. Automated test inventory

| Suite | File | Tests | Covers |
|---|---|---:|---|
| Aspect mode | `test/.../AspectModeTest.kt` | 3 | Fit→Crop→Fill→Original cycle |
| Playback policy | `test/.../PlaybackPolicyTest.kt` | 20 | Status chip, auto-PiP gate, repeat queue, PiP ratio, sleep label, sort cycle, **auto-hide gating (BUG06)**, **single Play/Pause (BUG01)** |
| Stream links | `test/.../StreamLinksTest.kt` | 17 | Scheme/host/port/space validation, external intents, insecure HTTP |
| Gesture & seek math | `test/.../PlayerMathTest.kt` | 19 | Seek window, clamps, brightness/volume, zoom/pan, sleep maths, orientation, gesture classification, **long-press vs tap (BUG03)**, **double-tap zone + position validation (BUG04)** |
| Data policy | `test/.../DataPolicyTest.kt` | 45 | Folder keys incl. **negative bucket ids (BUG15)**, **migration gating (BUG14)**, hidden filtering, hashed history keys, **resume-completion policy (BUG11)**, **URL/query/bearer sanitising (BUG12)** |
| Permission policy | `test/.../PermissionPolicyTest.kt` | 3 | SDK 26/32/33/34/35 permission matrix |
| Transport layout | `test/.../TransportPlanTest.kt` | 8 | **Deck fits 320dp (BUG02)**, single play slot, **48dp targets (BUG08)**, 320–1200dp sweep |
| Playback session | `test/.../PlaybackSessionTest.kt` | 34 | **Session serialisation for process death (R07)**, **compact Bundle summary + merge (R11)** |
| Session writer | `test/.../SessionWriterTest.kt` | 6 | **Off-thread persistence, latest-write-wins coalescing, sync flush wins, clear cancels (issue #6)** |
| Compose UI (instrumented) | `androidTest/.../NetworkStreamScreenTest.kt` | 2 | Invalid scheme error, valid link starts playback |

Result: **157 JVM tests, 0 failures, 0 skipped**; **2 Compose UI tests compiled**
(not executed — no device).

Baseline comparison: 3 classes / 20 tests → 8 JVM classes / 157 tests + 1 UI class / 2 tests.
Nothing removed or disabled.

Round 6 additions (GitHub issues #1–#6): 5 queue-window cases, 6 restore-policy
cases, the compare-and-clear rule, 3 untrusted-label cases and 6 session-writer
ordering cases.

Round 5 additions (release candidate): 11 diagnostic-sanitising cases
(encoded introducers, matrix parameters, path assignments, scheme-less links,
unknown vendor headers, opaque assignments, bare JWTs, idempotency, malformed
input fuzz, host/path preservation, backup-rules policy), 9 session cases
(summary size bound, round-trip, hostile payloads, merge, clamp, ordering,
deleted file), 2 non-finite gesture cases.

### Remediation test map (BUG01–BUG18)

| Bug | Test that proves the production logic |
|---|---|
| BUG01 | `PlaybackPolicyTest.centrePlayNeverCoexistsWithTheTransportDeck` |
| BUG02 | `TransportPlanTest.deckFitsTheSmallestSupportedScreen`, `allSupportedWidthsProduceAFittingDeck` |
| BUG03 | `PlayerMathTest.longPressReleaseIsNeverATapCandidate` |
| BUG04 | `PlayerMathTest.doubleTapInTheSameZoneIsAccepted`, `doubleTapAcrossDifferentZonesIsTwoSingleTaps`, `doubleTapRejectsFarApartPositionsAndExpiredWindows` |
| BUG05 | code path; checklist P1-024 |
| BUG06 | `PlaybackPolicyTest.autoHideWaitsForGesturesToFinish` |
| BUG07 | instrumented compilation; actions wired to the player (device run BLOCKED) |
| BUG08 | `TransportPlanTest.everyInteractiveTargetIsAtLeast48Dp` |
| BUG09 | code path; checkpoint + ON_PAUSE + dispose saves (device run BLOCKED) |
| BUG10 | code path; checklist P3-002 |
| BUG11 | `DataPolicyTest.finishedVideosDoNotResumeIntoTheCredits` |
| BUG12 | `DataPolicyTest` ×4 (sanitise URL, signed links, error text, harmless values) |
| BUG13 | code path; checklist P3-044 |
| BUG14 | `DataPolicyTest.hiddenMigrationNeverRunsBeforeASuccessfulScan` + 2 |
| BUG15 | `DataPolicyTest.negativeBucketIdsAreValidAndStayDistinct`, `zeroBucketIdIsStillAnIdentity` |
| BUG16 | code path; checklist P3-010 |
| BUG17 | code path; checklist P1-035 |
| BUG18 | documented limitation; checklist P4-091 BLOCKED |

### Overnight remediation map (R01–R09 + self-audit)

| Finding | Test that proves the production logic |
|---|---|
| R01 migration safety | `DataPolicyTest.partialScanKeepsUnresolvedLegacyNamesAndExistingKeys`, `hiddenMigrationNeverRunsBeforeASuccessfulScan`, `storedKeysAlwaysWinOverLegacyNames` |
| R02 sanitisation | `httpAuthorizationHeadersAreRedacted`, `secretAssignmentsInProseAreRedacted`, `fragmentTokensAreRedacted`, `credentialsWithoutASchemeAreRemoved` |
| R03 completed history | `finishedVideosDoNotResumeIntoTheCredits` + `markCompleted` code path |
| R04 stale listener identity | code evidence (listener reads `currentUriKey`/`mediaId` at event time) |
| R05 menu/auto-hide | `autoHideWaitsForGesturesToFinish` |
| R06 2D double tap | `doubleTapRejectsAVerticalJumpInsideTheSameZone` + existing cases |
| R07 session restore | `PlaybackSessionTest` ×4 |
| R08 refresh feedback | code evidence (snackbar with Retry) |
| R09 available width | `TransportPlanTest.splitScreenWidthsStillFit`, `narrowSplitScreenKeepsPlayAndOverflowOnly` |
| A-04 history size | `historyRetentionKeepsTheNewestRecords`, `retentionPrunesThePairedPositionRecord` |
| R10 sanitising | `encodedQueryIntroducerCannotHideParameters`, `encodedFragmentIntroducerCannotHideTokens`, `matrixSessionParametersAreRemoved`, `unknownVendorParameterNamesAreRemovedWithTheWholeQuery`, `schemeLessLinkInProseLosesItsQuery`, `unknownVendorHeaderNamesAreRedactedByShape`, `opaqueValueWithAnUnknownNameIsStillRedacted`, `jwtIsRedactedEvenWithoutTheBearerPrefix`, `credentialsInTheMiddleOfTextAreRemoved`, `sanitisingIsIdempotentForEverySecretShape`, `sanitizingNeverThrowsAndNeverKeepsTheSecretOnMalformedInput`, `secretAssignmentInsideThePathIsRedactedNotCutAway` |
| R11 session summary | `bundleSummaryIsSmallEvenForAFullQueue`, `bundleSummaryRoundTripsEveryVolatileField`, `hostileBundleSummaryIsRejectedWithoutThrowing`, `mergeKeepsTheDurableQueueAndTakesTheFresherState`, `mergeClampsAnIndexPastTheSurvivingQueue`, `summaryAloneRestoresNothingBecauseTheQueueIsDurable`, `durableRecordAloneIsEnoughWhenTheBundleWasLost`, `restoredSubtitleAndAspectSurviveTheWholeProductionPath`, `deletedFileOnColdStartStillDropsTheQueueAndReportsIt` |
| S-14 backup policy | `durableSessionStoreIsExcludedFromBackupAndTransfer` |
| #1 queue window | `queueLargerThanTheWindowStillRestoresTheCurrentItem`, `windowKeepsTheCurrentItemWhenItSitsAtEitherEnd`, `aSmallQueueIsNotWindowed`, `aRecordDeclaringMoreItemsThanTheWindowStillDecodes`, `aHostileDeclaredCountIsStillRejected` |
| #2 restore precedence | `aRestoredZeroPositionIsNeverReplacedByStaleHistory`, `aRestoredPositionBeatsHistory`, `withoutARestoreTheHistoryPositionIsStillUsed`, `startFromBeginningBeatsHistoryAndRestore`, `theSameVideoKeepsItsLivePosition`, `aRestoredPausedStateStaysPaused` |
| #3 safe clear | `onlyTheExactProbedRecordMayBeDeleted` |
| #5 untrusted labels | `anUntrustedLabelLosesEverySecretShape`, `aBlankOrOverlongLabelFallsBackOrTruncates`, `safeLabelIsIdempotentForTheUi` |
| #6 writer thread | `SessionWriterTest` (6) |
| L-02 non-finite input | `nonFiniteGestureFractionsNeverReachTheSystem`, `zeroSizedSurfaceProducesNoPanAndNoBrightnessJump` |

## 3. Test → checklist mapping

| Checklist group | Test evidence |
|---|---|
| P1-016, P1-017, P1-029, P1-030 (seek) | `PlayerMathTest` seek/clamp cases |
| P1-013, P1-019, P1-025 (gestures) | `PlayerMathTest` gesture classification |
| P1-018, P1-067 (feedback, sleep) | `PlaybackPolicyTest.sleepLabelShowsTheLiveCountdown`, `PlayerMathTest.sleep*` |
| P1-038, P1-039, P1-072 (states, PiP) | `PlaybackPolicyTest` status + auto-PiP |
| P2-005, P2-006 (orientation) | `PlayerMathTest` orientation cases |
| P3-003, P3-004, P3-007 (folders) | `DataPolicyTest` |
| P3-033–P3-036, P3-038, P3-044 (links) | `StreamLinksTest` |
| P3-045–P3-048 (privacy) | `DataPolicyTest` |
| P3-029, P3-030 (permissions) | `PermissionPolicyTest` |
| P3-025 (sorting) | `PlaybackPolicyTest.librarySortCyclesThroughEveryOrder` |
| P4-072 (Compose UI) | `NetworkStreamScreenTest` |

## 4. Signing / upgrade matrix (BUG18)

| From | To | Signature | Result |
|---|---|---|---|
| 3.4 debug APK (`9f93d779…d3ed`) | 3.5 debug APK (`044a7cd3…90c2`) | **different** | In-place upgrade is rejected (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`); requires uninstall (loses app data) or the original 3.4 key |
| 3.5 debug (same environment) | 3.5 debug (same environment) | same | adb install -r works |
| earlier 3.5 debug (`536bd0ae…9e71`) | release-candidate debug (`044a7cd3…90c2`) | **different** | uninstall first; debug keys are per machine |
| any | unsigned release APK | none | cannot be installed |

No key was generated, replaced or overwritten by this work.

## 5. Device matrix (BLOCKED)

No emulator (`/dev/kvm` absent) and no `adb` device is attached, so the
following matrix is **not executed**. It is the required matrix for the
physical-device run and is documented here so it can be executed verbatim.

| Device class | Android | API | Required checks |
|---|---|---|---|
| Small phone | 8.0 | 26 | launch, permission, library, playback, lock, PiP (API 26 path) |
| Small phone | 10 | 29 | scoped storage, screenshots to MediaStore |
| Mid phone | 12 | 31 | auto-PiP (`setAutoEnterEnabled`), splash |
| Mid phone | 13 | 33 | `READ_MEDIA_VIDEO` only |
| Mid phone | 14 | 34 | partial photo/video access |
| Tablet / foldable | 13+ | 33+ | expanded layout, multi-window, orientation control |
| Any | any | any | TalkBack, 200 % font scale, gesture + 3-button navigation |

Per device: playback of MP4/MKV/WebM (H.264/H.265, 720p/1080p/4K), portrait
video, multi-audio, embedded + external subtitles, HLS/DASH/RTSP, live stream,
corrupt file, network loss/recovery, rapid switching, background/PiP,
headphone unplug, process death, upgrade from 3.4.

## 6. Manual scenario catalogue (ready to run)

| # | Scenario | Expected |
|---|---|---|
| 1 | Paste `https://…/a.mp4`, play | Connects, controls auto-hide after ~3 s |
| 2 | Swipe horizontally edge-to-edge | Preview moves ≈ 90 s, clamped at ends |
| 3 | Swipe vertically in the middle | Nothing happens (no speed change) |
| 4 | Swipe up on the left / right third | Brightness / volume HUD |
| 5 | Long-press 2 s then release | 2× badge, original speed restored |
| 6 | Lock, tap, press Back | Only the unlock overlay reacts; Back does not exit |
| 7 | Screenshot from the menu | Clean frame, no controls, toast with Share |
| 8 | Open folder "Movies" twice (two different directories) | Two separate entries, hiding one keeps the other |
| 9 | Search while a folder is hidden | No results from the hidden folder |
| 10 | Rotate with the settings sheet open | Sheet stays open, playback continues |
| 11 | Unplug headphones | Playback pauses |
| 12 | Enter PiP, close PiP | Player releases, library returns |
| 13 | Upgrade install over 3.4 | Version 3.5, resume positions and hidden folders preserved |

## 7. Build and artifact verification

| Check | Command | Result |
|---|---|---|
| Clean build | `clean assembleDebug` | BUILD SUCCESSFUL |
| Unit tests | `testDebugUnitTest` | 157/157 passed |
| Lint | `lintDebug` | 0 errors, 0 warnings |
| Debug APK | `assembleDebug` | 19,565,703 bytes |
| Release APK | `assembleRelease` | 13,759,142 bytes, **unsigned** (no keystore in repo) |
| Instrumentation APK | `assembleDebugAndroidTest` | BUILD SUCCESSFUL |
| Package metadata | `aapt2 dump badging` | `com.skplayer.app` 3.5 (25), minSdk 26, target 34 |
| Archive integrity | `unzip -t` | No errors detected |
| Signing | `apksigner verify --print-certs` | debug cert of this environment, SHA-256 `044a7cd3…90c2` (see SECURITY_AUDIT §6) |
| Checksums | `sha256sum` | `artifacts/SHA256SUMS.txt` |

## 8. Not executed

`connectedDebugAndroidTest`, `installDebug`, upgrade install, performance
profiling, back-up/restore and any MediaStore/media-format test — all require a
device or emulator that this environment does not provide.

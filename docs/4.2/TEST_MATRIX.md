# SK Player 4.2 — test matrix

Three kinds of evidence, never mixed:

* **JVM** — unit tests that run in the build container (`./gradlew testDebugUnitTest`).
* **INSTR** — Compose/instrumentation tests on a device or emulator.
* **DEV** — a real phone, the owner's run. Everything here is **NOT VERIFIED** today.

"Baseline" = what exists at `develop/4.1` @ `6b441ac` (**335** `@Test` in **25** files, plus 9 instrumentation assertions; counted on this tree)
0/0). New tests below are additive; no existing test may be deleted or weakened.

## 1. Baseline to preserve

| suite | cases | covers |
|---|---|---|
| suite (file) | cases | covers |
|---|---|---|
| `DataPolicyTest` | 45 | redaction, migration, history keys |
| `PlaybackSessionTest` | 36 | session round-trip (R07) |
| `PlaybackPolicyTest` | 26 | auto-hide, centre play, HUD gating |
| `PlaybackEngineTest` | 26 | engine plumbing |
| `PlayerMathTest` | 23 | seek, brightness, volume, zoom/pan clamps, non-finite guards |
| `FeaturePolicyTest` | 22 | feature gates |
| `AbRepeatTest` | 20 | A-B repeat |
| `P3LifecycleTest` | 18 | lifecycle / background audio |
| `StreamLinksTest` | 17 | URL sanitising |
| `TransportPlanTest` | 13 | deck fits, ≥ 48 dp, one play slot, order |
| `AudioSyncTest` | 13 | delay/offset |
| `P3AuditRoundTwoTest`, `LibraryDerivedTest` | 8 + 8 | audit round, library derivation |
| `SessionWriterTest`, `RailCardWidthTest`, `QueueIndexPolicyTest`, `OwnershipRoundTen/Eight/Seven/Nine/Thirteen`, `LibraryAccessTest`, `ContrastTest` | 6+6+6+6+6+5+4+4+6+5 | ownership, queue, contrast, library |
| `PermissionPolicyTest`, `AspectModeTest` | 3 + 3 | permissions, aspect |
| **total** | **335** | 25 files — **executed green on this tree**: `testDebugUnitTest`, 335 tests, 0 failures, 0 errors, 0 skipped (25 suites) |

## 2. New JVM tests — geometry and timing (P-2)

| id | test | asserts | ties to |
|---|---|---|---|
| G-01 | `PlayerMathTest.seekWindowIsSixtySeconds` | `SEEK_WINDOW_MS == 60_000` | measured MX |
| G-02 | `PlayerMathTest.nineHundredPixelsIsFiftySeconds` | 900/1080 of 60 s → 50 000 ms ± 1 000 | measured |
| G-03 | `PlayerMathTest.seekWindowIsDurationIndependent` | same fraction on 1 200 s and 90 s media → same delta | measured |
| G-04 | `PlayerMathTest.seekClampsAtBothEnds` | target ∈ [0, duration] | 4.1 kept |
| G-05 | `PlayerMathTest.nonFiniteFractionIsNeutral` | NaN/Inf → base position | 4.1 kept |
| G-06 | `GesturePolicyTest.axisLockIsSticky` | a gesture never switches mode mid-drag | spec §2.1 |
| G-07 | `GesturePolicyTest.centreVerticalIsInert` | centre drag → `INERT` | 4.1 + MX |
| G-08 | `GesturePolicyTest.secondPointerCancelsDrag` | pinch during drag commits nothing | spec §2.9 |
| G-09 | `TransportPlanTest.playIsCentred` | play centre == width/2 ± 1 px at 320/360/411/600 dp | measured 205.5 dp |
| G-10 | `TransportPlanTest.slotsAreFiftySix` | every slot 56 × 46 dp, lock pinned left | measured 56.8 |
| G-11 | `PlaybackPolicyTest.autoHideIsTwoSeconds` | hide at 2 000 ms, visible at 1 900 ms | measured 1.35–2.16 s; 2.0 s is the centre of the spread |
| G-12 | `PlaybackPolicyTest.pausedNeverHides` | 45 ticks while paused → still visible | measured 45/45 |
| G-13 | `PlaybackPolicyTest.dragPinsChrome` | dragging suppresses hide | measured `G14` |
| G-14 | `SeekWindowSettingTest.defaultsToSixty` | preference default + migration | new setting |
| G-15 | `AspectModeTest.numericRatios` | 14 entries, `next()` cycles only the 4 modes | measured list |

## 3. New JVM tests — surface (P-3, P-4)

| id | test | asserts |
|---|---|---|
| S-01 | `PlayerDrawerTest.sections` | 5 sections + footer, in order |
| S-02 | `PlayerDrawerTest.rowsPerSection` | Play 6, Display 5, Audio 5, Subtitle 4, Tools 4 |
| S-03 | `PlayerDrawerTest.remembersLastSection` | reopened drawer restores the section |
| S-04 | `PlayerDrawerTest.noOkButton` | every row applies immediately |
| S-05 | `DecoderPolicyTest.supportedKinds` | `HW+` absent unless the selector reports async/secure |
| S-06 | `DecoderPolicyTest.restartKeepsPosition` | switch preserves position ± 250 ms |
| S-07 | `LibrarySortTest.newKeys` | `PLAYED_TIME`, `RESOLUTION`, `PATH` sort correctly and are stable |
| S-08 | `ResumePromptTest.percentRule` | < 5 % → start over, ≥ 95 % → completed, else ask |
| S-09 | `ResumePromptTest.preference` | `always` resumes, `never` starts at 0 |
| S-10 | `LibraryRowTest.chips` | chips are derived only from MediaStore columns already read |
| S-11 | `ReleaseIsolationTest` (existing) | the debug monetisation seam still cannot ship |

## 4. Isolation checks (must keep passing)

| id | check | how |
|---|---|---|
| I-01 | no MX asset, string or colour constant enters the APK | grep the tree for `mxtech`, `#282828`, `#60B8F8` outside docs |
| I-02 | no new dependency | `app/build.gradle.kts` diff empty |
| I-03 | package identity unchanged | `aapt2 dump badging` |
| I-04 | no network permission added | manifest diff |
| I-05 | one banner, library only | `MonetizationInstrumentedTest` (existing) |

## 5. Instrumentation (device, 4.1 harness extended)

| id | scenario | asserts |
|---|---|---|
| N-01 | open player, tap | chrome toggles, 3 cycles |
| N-02 | play 3 s, wait | chrome hidden within 2.3 s |
| N-03 | pause, wait 5 s | chrome still visible |
| N-04 | drag horizontally | position delta ≈ 60 s per width (read from the a11y clock) |
| N-05 | drag left / right third | HUD appears on that side, value changes |
| N-06 | lock → tap | nothing but the unlock chip |
| N-07 | open drawer, pick Play | 6 rows, no OK button, section remembered |
| N-08 | decoder switch | position preserved, badge updates |
| N-09 | rotate with drawer open | drawer state survives |
| N-10 | talkback traversal | 15 nodes, all labelled, order per spec |

## 6. Performance gates — measured on a device, reported as numbers

| gate | budget | instrument | status today |
|---|---|---|---|
| cold start | ≤ 1 200 ms | `am start -W` `TotalTime` | **NOT VERIFIED** |
| first frame | ≤ 700 ms | logcat + burned-in timecode | **NOT VERIFIED** |
| seek→frame | ≤ 250 ms | 20 Hz screencap with timecode | **NOT VERIFIED** |
| chrome animation | ≤ 200 ms | `gfxinfo framestats` | **NOT VERIFIED** |
| gesture→HUD | ≤ 16.7 ms | `gfxinfo` over 100 drags | **NOT VERIFIED** |
| dropped frames | ≤ 1 % / 10 min | `dumpsys gfxinfo` | **NOT VERIFIED** |
| library scroll jank | ≤ 5 % | `dumpsys gfxinfo` | **NOT VERIFIED** |
| RSS playing | ≤ 180 MB | `dumpsys meminfo` | **NOT VERIFIED** |
| CPU 720p | ≤ 12 % core | `top -b -n1` | **NOT VERIFIED** |
| battery | ≤ 6 %/h | `batterystats` delta | **NOT VERIFIED** |
| 3 h soak | RSS Δ ≤ 10 MB | `meminfo` 0/60/180 min | **NOT VERIFIED** |
| drawer open | ≤ 250 ms | `gfxinfo` | **NOT VERIFIED** |

No gate above may be reported as passing until a number is recorded next to it.

## 7. What the study could already measure (and what it could not)

Measured in the redroid container, useful as a *sanity* range, **not** as a device
result:

| measurement | value | caveat |
|---|---|---|
| MX auto-hide | 1.35–2.16 s (5 runs) | container, 15 fps display; the timer resets on each touch |
| MX seek mapping | 60 s / full width | reliable (clock text) |
| MX transport slot | 56.8 × 46.1 dp | reliable |
| MX drawer row | 48.0 dp | reliable |
| MX scrim | 20 / 14 / 38 % | reliable (static frame pair) |
| playback rate on container | 1.3–1.6× realtime | **not representative**; no timing gate may use it |

## 8. Traceability

Every row above maps to a section of `PLAYBACK_UI_SPEC.md`, `GESTURE_SPEC.md`,
`MEDIA_LIBRARY_SPEC.md` or `FEATURE_PARITY_MATRIX.md`; every measured value maps to a
capture in `research/4.2-evidence/INDEX.md`. A test that cannot name its spec row and
its evidence does not belong in this matrix.

## 9. Round-2 prototype harnesses (executable now, no device)

| id | harness | assertions | last result |
|---|---|---|---|
| H2-1 | `prototype/4.2/check.js` — behaviour and geometry over CDP | 45 | **45/45 pass** (local, and again against the public HTTPS URL) |
| H2-2 | `prototype/4.2/review.js` — layout panel at 360/390/412/844/915 dp | bounds, overlaps, target sizes, clipping | **P0 0 · P1 0 · P2 0 · P3 0** |
| H2-3 | `prototype/4.2/audit_fidelity.js` — live geometry vs the MX uiautomator dump | 38 rows | **0 outside tolerance** |
| H2-4 | `prototype/4.2/audit_craft.js` — contrast, names, slider semantics, focus, motion, 130 % text, landscape | 10 checks | **P0 0 · P1 0 · P2 0** |
| H2-5 | `prototype/4.2/shots.js` — captures + `audit-geometry.json` | 16 states × 5 viewports | pass |
| H2-6 | `prototype/4.2/make_compare.js` — regenerates `compare.html` from the JSON | — | pass |

All six run headless against `http://127.0.0.1:8091` and need nothing but Node and
Chromium; `H2-1` also accepts `URL=<public https url>`.

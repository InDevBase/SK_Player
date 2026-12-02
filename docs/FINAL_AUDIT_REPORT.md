# SK PLAYER 3.5 — FINAL AUDIT REPORT (RELEASE CANDIDATE)

Independent thirteen-layer audit of the release-candidate sources, executed after
the round-5 remediation. No completion claim from an earlier phase was trusted
without re-checking the code or re-running the verification.

## 1. Release verdict

**CONDITIONAL — EXTERNAL VERIFICATION REQUIRED.**

Everything this environment can execute has been executed: clean build, 168 unit
tests, lint, debug APK, instrumentation APK, unsigned release APK, APK metadata,
signing identity, archive integrity and checksums. Nothing runtime-dependent has
been claimed: there is no device and no emulator, so 73 checklist items remain
BLOCKED. Production readiness is **not** claimed.

## 2. What changed in this cycle

| Area | Change |
|---|---|
| Diagnostic sanitising (R10 / S-19) | `UriSafety` rewritten into its own file: a diagnostic URL keeps only scheme/host/port/path; query, fragment, encoded introducers, matrix parameters and in-path assignments are removed or redacted. Header, auth-scheme, JWT and `name=value` secrets are redacted by shape, not by a name list. |
| Session restoration (R11) | New `SessionSummary` for the saved instance state (7 fields, < 400 bytes for a 500-item queue) merged with the durable queue record; the chosen external subtitle is restored; the `Bundle` no longer carries the queue. |
| Privacy (S-14, S-18) | The durable session store is excluded from cloud backup and device transfer, and "Clear playback history" clears it. |
| Lifecycle (L-01) | The lifecycle observer reads the current PiP flag; backgrounding while in PiP no longer pauses playback. |
| Gesture maths (L-02) | Pinch zoom, brightness and volume run through the guarded pure maths, so a zero-sized surface cannot inject NaN/Infinity. |
| Storage (S-15) | Screenshot publish failures leave no `IS_PENDING` orphan row; file names carry milliseconds. |
| State hygiene (S-16) | The screenshot banner and a pending double-tap no longer survive a video switch. |
| Race (S-17) | A late cold-start restore cannot replace a video the user has already opened. |
| Library (U-02) | A failed MediaStore query is reported as an error with Retry, not as an empty library. |
| UI text (U-01) | The single non-English sentence on the permission screen was replaced. |

## 3. Environment

| Item | Value |
|---|---|
| Host | arm64 Linux container, no `/dev/kvm` |
| JDK / Gradle | OpenJDK 17 / Gradle 8.7 |
| Android SDK | platform 34, build-tools 34.0.0 |
| Device | none (no emulator, no `adb` target) |
| Build quirk | aapt2 from `/opt/android-aapt2/aapt2` via `-Pandroid.aapt2FromMavenOverride` (AGP's binary is x86-64 only) |
| VCS | Git `main`, commit `4c6b43d`, public remote `github.com/officialfoneerp-tech/sk-player` |

## 4. Verification actually executed

```
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
  clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease
```

| Check | Result |
|---|---|
| Build | **BUILD SUCCESSFUL** (7m 17s, 123 tasks) |
| Unit tests | **168 / 168 passed, 0 failures, 0 errors, 0 skipped** |
| Test classes | AspectMode 3, DataPolicy 45, PermissionPolicy 3, PlaybackPolicy 22, PlaybackSession 36, PlayerMath 23, SessionWriter 6, StreamLinks 17, TransportPlan 13 |
| Lint | **0 errors, 0 warnings** (24 informational notes) |
| Debug APK | 19,582,087 B — `ad3ad074a8edf9f76cee0c86a9390c9a3f0f683d18915f9fac33be8740305b72` |
| Release APK (unsigned) | 13,759,142 B — `267f8762358ab17363a89bc1fc46caf7661fdd564c2553506bcd8b3cefb3a806` |
| Instrumentation APK | 1,061,289 B — `2c5c127b3ff114b227683c4650f954264071d02ccd866158635f4b628a98cdc1` (2 Compose tests compiled, not executed) |
| APK identity | `com.skplayer.app`, versionName `3.5`, versionCode `25`, minSdk 26, target 34 |
| Signing | debug cert `044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2`, v2 scheme only |
| Archive integrity | `unzip -t` clean for all three APKs |
| Checksums | `artifacts/SHA256SUMS.txt`, `verification/VERIFICATION_MANIFEST.md` |

## 5. Thirteen-layer audit

| # | Layer | Verdict | Evidence / limitation |
|---|---|---|---|
| 1 | Architecture and maintainability | PASS | Single activity, state-driven routing; every policy (`PlayerMath`, `GesturePolicy`, `PlaybackPolicy`, `PlaybackHistory`, `HistoryKeys`, `UriSafety`, `PlaybackSession`, `FolderIdentity`, `LibrarySort`, `PermissionPolicy`, `ScreenshotStore`) is pure and JVM-tested. `UriSafety` is now its own file. |
| 2 | Visual design and UI consistency | PASS (static) | One palette/typography/shape/token system; measured contrast ≥ 6.5:1 (selected controls 7.6:1). Round 5 removed the only non-English string. Pixel confirmation BLOCKED. |
| 3 | Gesture and interaction correctness | PASS (static) | Seek window, inert centre, zone classification, 2D double-tap, long-press-vs-tap, 48 dp targets, and now non-finite guards on every gesture-driven value. Feel BLOCKED. |
| 4 | Playback engine stability | PASS (static) | One ExoPlayer per screen, deterministic release, lifecycle pause, audio focus + noisy receiver, seek gate, error/retry. Format playback BLOCKED. |
| 5 | Network streaming reliability | PASS (static) | Central validation, external-intent validation, connecting/buffering/error states, retry/cancel, live detection, HTTP warning, credential-free errors. Streaming BLOCKED. |
| 6 | Navigation and state management | PASS | Small explicit state machine; saved instance state holds route + compact session summary; the durable record holds the queue; a late restore cannot override a user action (S-17). |
| 7 | Responsive layouts | PASS (static) | Deck sized from the width actually available (`BoxWithConstraints` + three tiers), insets/cutouts, capped widths, scrolling panels. Multi-window visuals BLOCKED. |
| 8 | Accessibility | PASS (static) | Content descriptions, seek `ProgressBarRangeInfo` with actions, toggle `stateDescription`, ≥ 48 dp targets, no colour-only state. TalkBack BLOCKED. |
| 9 | Security | PASS (static) | Exported surface reviewed, FileProvider restricted, one URL validator, no secrets, no URI logging, diagnostics keep only scheme/host/path, cleartext limited and justified. CVE scan BLOCKED (P4-087). |
| 10 | Privacy and storage | PASS | Hashed history keys with migration, hidden state on stable keys, backup/transfer exclusions now cover the session store, history clearing covers the session store, pending MediaStore rows ignored. |
| 11 | Performance and memory | PASS (design) / BLOCKED (measurement) | 24 MB thumbnail LRU, IO-only scanning, lazy lists, one 500 ms timer, one 5 s checkpoint, no background services. All runtime metrics BLOCKED. |
| 12 | Automated and device testing | PASS (automated) / BLOCKED (device) | 168 JVM tests green, 2 Compose tests compiled; instrumented execution BLOCKED. |
| 13 | Build, signing and release readiness | CONDITIONAL | Clean build, lint 0/0, APK metadata, integrity and debug signing verified. No release keystore exists, so the release APK is unsigned. Debug keys are generated per machine, so the release candidate cannot upgrade an earlier debug install (BUG18). |

## 6. Defect status

- 83 findings in `docs/UI_UX_AUDIT.md` (22 original, 18 round 2, 9 round 3, 7 round 4, 11 round 5, 6 round 6, 10 round 7 from real-device feedback): **82 fixed, 1 documented and BLOCKED** (BUG18).
- 20 security findings in `docs/SECURITY_AUDIT.md`: 19 FIXED, 1 documented (BUG18).
- No open critical or high defect is known in the delivered sources.
- Two consecutive review passes after the round-5 fixes produced no further
  actionable defect in the code paths this environment can verify.

## 7. Verification limitations

| Limitation | Consequence |
|---|---|
| No emulator/physical device | 73 checklist items BLOCKED: gestures, PiP, audio interruption, TalkBack, media formats, performance, install/upgrade |
| No release keystore | Release APK is unsigned and cannot be installed |
| Debug key is per machine | BUG18: no in-place upgrade over 3.4 or over an earlier 3.5 debug build |
| No vulnerability scanner / advisory DB | P4-087 BLOCKED |
| No rendered screenshots | Design verified by code and measured contrast, not by pixels |

Closed since the stability snapshot: the workspace is now a Git repository with a
public remote, so every change in this cycle has commit provenance.

## 8. Required steps before production release

1. Install the debug APK on Android 8/10/12/13/14 plus one tablet and run
   `DEVICE_ACCEPTANCE_CHECKLIST.md`.
2. Execute `connectedDebugAndroidTest` (2 Compose tests).
3. Record the performance metrics in `docs/PERFORMANCE_REPORT.md` §3.
4. Run `osv-scanner` or OWASP Dependency-Check for P4-087.
5. Supply the 3.4 key (or authorise a release key), build a signed release and
   verify the upgrade path.
6. Capture device screenshots to close layer 2 visually.

## 9. Final decision

**CONDITIONAL — EXTERNAL VERIFICATION REQUIRED.**

The release candidate is materially stronger than the stability snapshot: the two
defects named by the external review (diagnostic sanitising, session restoration)
are fixed with adversarial regression tests, six further defects found by a fresh
review are fixed, and every form of verification available here passes. No
production-readiness claim is made while device verification, a release keystore
and a vulnerability scan remain unavailable.

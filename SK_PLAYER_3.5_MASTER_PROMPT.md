# SK PLAYER 3.5 — UI/UX STABILITY MASTER PROMPT

## 1. Role and mission

Act as a senior Android software architect, Kotlin engineer, Jetpack Compose UI/UX specialist, Media3 ExoPlayer engineer, QA automation engineer, performance engineer, and production release auditor.

Transform the existing SK Player 3.4 application into SK Player 3.5, a stable, polished, responsive, professional Android video player. This is an implementation assignment, not an audit-only or planning assignment. Complete all four phases, fix every identified defect, verify every acceptance criterion, and deliver one consolidated final report only after exhausting implementation and verification across all four phases.

## 2. Non-negotiable execution rules

- Do not stop after analysis, planning, or an individual phase. Automatically continue through phases 1–4.
- Do not repeatedly request permission for routine implementation decisions.
- Do not leave known defects unresolved without a documented technical blocker.
- No dummy implementations, placeholders, fake test results, or incomplete features.
- Mark PASS only with supporting evidence. Investigate, fix, and rerun every actionable failure.
- Do not delete working features, disable tests, suppress genuine errors, or weaken security to make tests pass.
- Preserve package identity, user data, playback history, settings, and supported functionality.
- Maintain Android 8.0+ compatibility unless a justified change is approved.
- Retain native Kotlin, Jetpack Compose, and Media3 ExoPlayer. No WebView playback.
- Avoid unnecessary dependencies and large-scale rewrites.
- Never claim production readiness without sufficient verification.
- Never deploy without authorization or overwrite existing signing keys.
- Prioritize implementation over lengthy conversation. Do not provide intermediate completion reports; maintain durable progress in project documentation.
- If a genuine external blocker prevents verification, document it, continue independent work, and do not claim PASS.

## 3. Initial project discovery

- Read project instructions and relevant Markdown documentation, including `SK_PLAYER_REDESIGN.md` and `LOCAL_TESTING.md` if present.
- Inspect the complete source tree, Gradle configuration, manifest, dependencies, resources, tests, UI previews and screenshots.
- Review PlayerScreen.kt, LibraryScreen.kt, NetworkStreamScreen.kt, MainActivity.kt, playback policies, URL validation, preferences and theme components.
- Establish build/test baseline and record pre-existing failures separately.
- Identify the Git branch, preserve uncommitted user changes, and create a safe implementation branch if appropriate.
- Independently verify previous audit findings against current source; document inaccurate or obsolete findings rather than introducing unnecessary changes.
- Create and maintain `docs/UI_UX_MASTER_PLAN.md`, `docs/UI_UX_AUDIT.md`, `docs/UI_UX_CHECKLIST.md`, `docs/TEST_MATRIX.md`, and `WORK_PROGRESS.md`.
- Every finding must have a unique ID, severity, affected component, root cause, implementation status, verification method and evidence.

## Checklist totals

| Phase | Items |
|---|---:|
| 1 — Player stability | 72 |
| 2 — Responsive UI/UX | 38 |
| 3 — Library and security | 57 |
| 4 — QA and release | 104 |
| **Total** | **271** |

# Phase 1 — Player controls, gestures and core stability

Retain existing SK Player branding and remove unnecessary visual clutter.

### 1.1 Player control redesign

- [ ] P1-001 Remove duplicate Play/Pause controls.

- [ ] P1-002 Implement one consistent central playback control group.

- [ ] P1-003 Organize rewind, forward, previous, and next controls logically.

- [ ] P1-004 Simplify the crowded player header.

- [ ] P1-005 Fix overlapping and compressed bottom controls.

- [ ] P1-006 Use consistent icons, spacing, alignment, and typography.

- [ ] P1-007 Ensure primary controls remain readable over bright and dark videos.

- [ ] P1-008 Remove unnecessary circular borders and heavy overlay backgrounds.

- [ ] P1-009 Ensure long video filenames do not push controls off-screen.

- [ ] P1-010 Provide clear selected, disabled, pressed, and active states.

- [ ] P1-011 Ensure playback controls never obstruct subtitle readability unnecessarily.



### 1.2 Gesture engine

- [ ] P1-012 Fix single-tap responsiveness without breaking double-tap detection.

- [ ] P1-013 Validate that double-tap seeking occurs within the intended screen region.

- [ ] P1-014 Implement left-side brightness gestures.

- [ ] P1-015 Implement right-side volume gestures.

- [ ] P1-016 Replace duration-dependent horizontal seek sensitivity.

- [ ] P1-017 Implement bounded, duration-independent seek gestures.

- [ ] P1-018 Provide clear seek preview and time-delta feedback.

- [ ] P1-019 Remove accidental centre-screen playback speed changes.

- [ ] P1-020 Fix long-press 2× playback behavior.

- [ ] P1-021 Restore original playback speed after long-press release or cancellation.

- [ ] P1-022 Preserve paused playback state during gestures.

- [ ] P1-023 Fix pinch-to-zoom behavior.

- [ ] P1-024 Preserve zoom state during screen lock and control visibility changes.

- [ ] P1-025 Prevent tap, swipe, pinch, and long-press conflicts.

- [ ] P1-026 Handle multi-touch pointer cancellation correctly.

- [ ] P1-027 Prevent gestures from activating through dialogs or control buttons.

- [ ] P1-028 Respect actual device brightness when automatic brightness is active.

- [ ] P1-029 Clamp brightness, volume, seek position, and speed to valid ranges.



### 1.3 Seek bar and playback feedback

- [ ] P1-030 Fix seek-bar dragging accuracy.

- [ ] P1-031 Prevent cancelled seek gestures from committing unintended positions.

- [ ] P1-032 Synchronize displayed position with actual player position.

- [ ] P1-033 Display elapsed time, duration, and buffered progress accurately.

- [ ] P1-034 Prevent progress jumping during dragging.

- [ ] P1-035 Disable unsupported seeking for non-seekable media.

- [ ] P1-036 Handle live streams and unknown durations safely.

- [ ] P1-037 Reset timeline state when switching videos.

- [ ] P1-038 Provide buffering feedback for local and network playback.

- [ ] P1-039 Implement clear playback error and retry states.

- [ ] P1-040 Handle completed playback and short videos correctly.



### 1.4 Screen lock and control visibility

- [ ] P1-041 Disable unintended controls and gestures while locked.

- [ ] P1-042 Keep a clear and accessible unlock action.

- [ ] P1-043 Prevent accidental navigation or playback exit while locked.

- [ ] P1-044 Preserve a deliberate, accessible exit mechanism.

- [ ] P1-045 Correct unlock overlay visibility and timeout.

- [ ] P1-046 Suspend auto-hide during active user interaction.

- [ ] P1-047 Restart auto-hide only after interaction finishes.

- [ ] P1-048 Prevent controls from disappearing while a settings panel is open.

- [ ] P1-049 Prevent stale timers and competing visibility updates.



### 1.5 Playback lifecycle and state

- [ ] P1-050 Implement lifecycle-aware playback management.

- [ ] P1-051 Correct background playback behavior.

- [ ] P1-052 Correct PiP entry, exit, dismissal, and restoration.

- [ ] P1-053 Prevent duplicate ExoPlayer instances.

- [ ] P1-054 Release player resources deterministically.

- [ ] P1-055 Prevent audio continuing unintentionally after closing playback.

- [ ] P1-056 Handle audio focus and headphone disconnection.

- [ ] P1-057 Save playback position periodically.

- [ ] P1-058 Save playback position before releasing the player.

- [ ] P1-059 Restore playback state after Activity recreation.

- [ ] P1-060 Handle rapid video switching without stale state.

- [ ] P1-061 Prevent coroutine, listener, and lifecycle leaks.

- [ ] P1-062 Separate playback business logic from oversized Compose UI functions.



### 1.6 Settings and playback tools

- [ ] P1-063 Fix subtitle OFF state leaking into unintended videos.

- [ ] P1-064 Clearly identify audio and subtitle tracks.

- [ ] P1-065 Handle unsupported or unavailable tracks gracefully.

- [ ] P1-066 Synchronize playback speed across gestures and settings.

- [ ] P1-067 Display sleep timer remaining time and cancellation state.

- [ ] P1-068 Ensure dialogs and settings panels behave correctly during PiP.

- [ ] P1-069 Capture clean video screenshots without unintended UI overlays.

- [ ] P1-070 Reset screenshot success and failure state correctly.

- [ ] P1-071 Handle screenshot memory usage and MediaStore failures safely.

- [ ] P1-072 Display clear feedback when PiP is unavailable or fails.



### Phase 1 exit gate

Verify every item, run targeted unit and interaction tests, run available build and lint checks, fix new failures, record evidence for every PASS, update WORK_PROGRESS.md, and automatically continue to Phase 2.

# Phase 2 — Responsive UI, design system and accessibility

The app must feel like a polished native Android application, not a web dashboard.

### 2.1 Responsive design

- [ ] P2-001 Create consistent design tokens for spacing, colors, typography, shapes, and elevation.

- [ ] P2-002 Preserve recognizable SK Player branding.

- [ ] P2-003 Implement proper portrait player layout.

- [ ] P2-004 Implement proper landscape player layout.

- [ ] P2-005 Stop unnecessarily forcing portrait videos into landscape.

- [ ] P2-006 Implement explicit orientation controls.

- [ ] P2-007 Correct fullscreen and immersive mode behavior.

- [ ] P2-008 Handle system bars and display cutouts.

- [ ] P2-009 Handle gesture navigation and three-button navigation.

- [ ] P2-010 Prevent clipping on small and short screens.

- [ ] P2-011 Prevent overlapping controls on wide screens.

- [ ] P2-012 Support compact, medium, and expanded window sizes.

- [ ] P2-013 Handle split-screen and multi-window layouts.

- [ ] P2-014 Preserve playback state during rotation.

- [ ] P2-015 Preserve dialogs and relevant UI state during configuration changes.



### 2.2 Component quality

- [ ] P2-016 Use consistent primary touch targets of at least 48dp.

- [ ] P2-017 Eliminate excessively small control labels.

- [ ] P2-018 Ensure text does not overlap or clip.

- [ ] P2-019 Correct icon alignment and visual hierarchy.

- [ ] P2-020 Implement consistent button states and interaction feedback.

- [ ] P2-021 Use responsive settings sheets and dialogs.

- [ ] P2-022 Ensure long settings content is scrollable.

- [ ] P2-023 Handle keyboard appearance and dismissal.

- [ ] P2-024 Prevent unexpected layout jumps.

- [ ] P2-025 Avoid excessive animation and recomposition.

- [ ] P2-026 Use smooth, purposeful transitions.

- [ ] P2-027 Ensure loading, empty, success, error, and disabled states are visually consistent.



### 2.3 Accessibility

- [ ] P2-028 Add meaningful content descriptions to actionable icons.

- [ ] P2-029 Add accessibility progress and seek semantics.

- [ ] P2-030 Expose Play/Pause and other toggle states to accessibility services.

- [ ] P2-031 Provide accessible alternatives to gesture-only actions.

- [ ] P2-032 Support TalkBack navigation.

- [ ] P2-033 Ensure logical accessibility focus order.

- [ ] P2-034 Support increased Android font scaling.

- [ ] P2-035 Verify text and control contrast.

- [ ] P2-036 Avoid communicating state through color alone.

- [ ] P2-037 Ensure screen lock does not trap accessibility users.

- [ ] P2-038 Verify dialogs can be dismissed accessibly.



### Phase 2 exit gate

Verify every item. Run Compose UI tests where supported. Validate compact/expanded layouts, font scaling, safe areas and navigation insets. Capture actual runtime screenshots if a device/emulator is available; never substitute design renders. Rerun Phase 1 regression tests, fix regressions, update WORK_PROGRESS.md, and automatically continue to Phase 3.

# Phase 3 — Library, navigation, network UI and privacy

### 3.1 Library experience

- [ ] P3-001 Fix hidden folders appearing in global search.

- [ ] P3-002 Apply hidden-folder filtering consistently across all relevant views.

- [ ] P3-003 Replace folder-name identity with stable unique folder identifiers.

- [ ] P3-004 Prevent same-name folders from merging incorrectly.

- [ ] P3-005 Provide discoverable folder actions.

- [ ] P3-006 Retain supported long-press interactions.

- [ ] P3-007 Implement individual hidden-folder restoration.

- [ ] P3-008 Handle deleted and empty folders gracefully.

- [ ] P3-009 Implement meaningful empty states.

- [ ] P3-010 Display library refresh errors.

- [ ] P3-011 Provide an accessible refresh action.

- [ ] P3-012 Implement automatic media-library invalidation.

- [ ] P3-013 Refresh cached content after storage permission changes.

- [ ] P3-014 Make thumbnail sizing responsive.

- [ ] P3-015 Prevent long filenames from breaking row layouts.

- [ ] P3-016 Maintain accurate file metadata.

- [ ] P3-017 Preserve scroll position during navigation.

- [ ] P3-018 Preserve search state when appropriate.

- [ ] P3-019 Prevent duplicate media entries.

- [ ] P3-020 Handle large libraries efficiently.



### 3.2 Home and navigation improvements

- [ ] P3-021 Provide an intuitive home-screen hierarchy.

- [ ] P3-022 Make search easy to discover.

- [ ] P3-023 Provide an organized folders and all-videos view.

- [ ] P3-024 Provide recent playback and continue-watching access using existing history.

- [ ] P3-025 Implement practical video sorting.

- [ ] P3-026 Provide consistent Back navigation.

- [ ] P3-027 Prevent duplicate navigation destinations.

- [ ] P3-028 Make local-video and network-stream entry points discoverable.

- [ ] P3-029 Handle Android permission denial and permanent denial.

- [ ] P3-030 Handle Android partial media access where supported.

- [ ] P3-031 Make permission screens responsive and scrollable.

- [ ] P3-032 Preserve compatibility with older Android storage models.



### 3.3 Network streaming UX

- [ ] P3-033 Centralize URI validation.

- [ ] P3-034 Validate external ACTION_VIEW intents.

- [ ] P3-035 Reject unsupported URI schemes.

- [ ] P3-036 Reject malformed network URLs and invalid ports.

- [ ] P3-037 Preserve authorized local content URI playback.

- [ ] P3-038 Handle clipboard URLs with explicit user confirmation.

- [ ] P3-039 Display loading and connection progress.

- [ ] P3-040 Display actionable connection errors.

- [ ] P3-041 Provide retry and cancellation.

- [ ] P3-042 Distinguish live streams from seekable videos.

- [ ] P3-043 Preserve HLS, DASH, RTSP, and supported HTTP streaming compatibility.

- [ ] P3-044 Warn users about insecure HTTP connections.

- [ ] P3-045 Avoid exposing credentials in UI errors, logs, and history.



### 3.4 Privacy and security

- [ ] P3-046 Protect playback-history identifiers from credential exposure.

- [ ] P3-047 Replace sensitive raw URI history keys with safe identifiers.

- [ ] P3-048 Implement backward-compatible history migration.

- [ ] P3-049 Configure appropriate Android backup exclusions.

- [ ] P3-050 Provide playback-history clearing.

- [ ] P3-051 Review exported Android components.

- [ ] P3-052 Review FileProvider permissions and paths.

- [ ] P3-053 Review storage permission scope.

- [ ] P3-054 Prevent unauthorized content URI access.

- [ ] P3-055 Ensure hidden-folder functionality is not misleadingly presented as encrypted storage.

- [ ] P3-056 Review cleartext network policy and minimize exposure without silently breaking required streaming support.

- [ ] P3-057 Verify that source code and release artifacts contain no embedded secrets.



### Phase 3 exit gate

Verify every item. Run library, navigation, URL validation, and privacy tests. Test empty, denied-permission, deleted-file, and invalid-URL scenarios. Verify migration compatibility. Rerun Phase 1 and 2 regression tests, fix regressions, update WORK_PROGRESS.md, and automatically continue to Phase 4.

# Phase 4 — Full QA, performance, security and release validation

Use compatible emulators or physical devices for runtime verification. Record unavailable environments as BLOCKED, not PASS.

### 4.1 Android compatibility

- [ ] P4-001 Android 8–10 compatibility.

- [ ] P4-002 Android 11–12 compatibility.

- [ ] P4-003 Android 13–14 compatibility.

- [ ] P4-004 Android 15 and newer supported environments.

- [ ] P4-005 Low-memory device behavior.

- [ ] P4-006 Small-screen phone behavior.

- [ ] P4-007 Large-screen and tablet behavior.

- [ ] P4-008 Portrait, landscape, rotation, and multi-window.

- [ ] P4-009 Gesture and three-button system navigation.

- [ ] P4-010 Default and increased font scaling.



### 4.1 Playback compatibility

- [ ] P4-011 MP4 playback.

- [ ] P4-012 MKV playback.

- [ ] P4-013 WebM playback.

- [ ] P4-014 H.264 playback.

- [ ] P4-015 H.265 playback where supported.

- [ ] P4-016 720p and 1080p playback.

- [ ] P4-017 4K playback where hardware supports it.

- [ ] P4-018 Portrait video playback.

- [ ] P4-019 Videos with multiple audio tracks.

- [ ] P4-020 Embedded and external subtitle playback.

- [ ] P4-021 Very short and long-duration videos.

- [ ] P4-022 Corrupted and unsupported media error handling.

- [ ] P4-023 Local and network playback switching.

- [ ] P4-024 HLS streaming.

- [ ] P4-025 DASH streaming.

- [ ] P4-026 RTSP streaming.

- [ ] P4-027 Live and non-seekable stream handling.

- [ ] P4-028 Network interruption and recovery.



### 4.1 Interaction and lifecycle

- [ ] P4-029 Repeated Play/Pause interactions.

- [ ] P4-030 Rapid previous/next video switching.

- [ ] P4-031 Repeated double-tap seeking.

- [ ] P4-032 Horizontal seek gesture accuracy.

- [ ] P4-033 Brightness and volume gestures.

- [ ] P4-034 Pinch zoom and gesture cancellation.

- [ ] P4-035 Long-press speed restoration.

- [ ] P4-036 Screen lock and unlock.

- [ ] P4-037 Auto-hide control timing.

- [ ] P4-038 Seek-bar interaction.

- [ ] P4-039 Background and foreground transitions.

- [ ] P4-040 PiP entry, exit, and dismissal.

- [ ] P4-041 Phone calls and audio interruptions where testable.

- [ ] P4-042 Headphone disconnect.

- [ ] P4-043 Process recreation and resume recovery.

- [ ] P4-044 Screenshot capture.

- [ ] P4-045 Settings persistence.

- [ ] P4-046 TalkBack and accessible interactions.



### 4.2 Performance audit

- [ ] P4-047 Measure cold application startup.

- [ ] P4-048 Measure local video startup.

- [ ] P4-049 Measure seek latency.

- [ ] P4-050 Measure playback frame drops.

- [ ] P4-051 Measure UI frame timing and jank.

- [ ] P4-052 Measure memory during prolonged playback.

- [ ] P4-053 Verify memory recovery after closing playback.

- [ ] P4-054 Detect player and Activity leaks.

- [ ] P4-055 Verify thumbnail-cache memory limits.

- [ ] P4-056 Verify large-library scrolling.

- [ ] P4-057 Verify repeated video switching.

- [ ] P4-058 Verify prolonged network playback.

- [ ] P4-059 Compare TextureView and SurfaceView where technically appropriate.

- [ ] P4-060 Verify battery and CPU behavior using available instrumentation.

- [ ] P4-061 Prevent unnecessary background work.

- [ ] P4-062 Prevent excessive Compose recomposition.



Measure actual performance; never invent values. Target smooth controls, no persistent memory growth after repeated sessions, no main-thread media scanning, no unexpected overlay-induced frame drops, no application-generated ANR during normal use, and no regression against the baseline. Document hardware, media specifications, test duration, and measurement method.

### 4.3 Automated testing

- [ ] P4-063 Run all existing unit tests.

- [ ] P4-064 Add regression tests for every reproducible functional defect.

- [ ] P4-065 Add gesture policy tests.

- [ ] P4-066 Add seek calculation tests.

- [ ] P4-067 Add playback state transition tests.

- [ ] P4-068 Add URL and URI validation tests.

- [ ] P4-069 Add hidden-folder filtering tests.

- [ ] P4-070 Add folder-identity tests.

- [ ] P4-071 Add resume-history migration tests.

- [ ] P4-072 Add Compose UI tests for critical interactions.

- [ ] P4-073 Add lifecycle and rotation tests.

- [ ] P4-074 Add permission-flow tests.

- [ ] P4-075 Run available instrumented tests.

- [ ] P4-076 Ensure tests are deterministic and meaningful.

- [ ] P4-077 Verify that no existing tests were improperly removed.



### Build commands

Use the project's Gradle wrapper and actual supported task names. Run applicable commands:

```bash
./gradlew clean
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleRelease
./gradlew connectedDebugAndroidTest
```

Run connected tests only with a compatible device or emulator.

### 4.4 Build and security validation

- [ ] P4-078 Verify Gradle synchronization.

- [ ] P4-079 Verify Kotlin compilation.

- [ ] P4-080 Verify resource compilation.

- [ ] P4-081 Verify all unit-test results.

- [ ] P4-082 Verify lint results.

- [ ] P4-083 Resolve all actionable lint errors and warnings.

- [ ] P4-084 Verify debug APK build.

- [ ] P4-085 Verify release build configuration.

- [ ] P4-086 Verify R8 and resource shrinking where enabled.

- [ ] P4-087 Audit dependency vulnerabilities using available reliable tooling.

- [ ] P4-088 Audit dependency licenses.

- [ ] P4-089 Verify APK archive integrity.

- [ ] P4-090 Verify APK signing with appropriate Android tools.

- [ ] P4-091 Preserve existing signing identity.

- [ ] P4-092 Verify supported installation and upgrade paths.

- [ ] P4-093 Verify user preferences survive upgrade.

- [ ] P4-094 Verify no sensitive information appears in logs or build artifacts.

- [ ] P4-095 Generate artifact SHA-256 checksums.

- [ ] P4-096 Verify final application version and release notes.



### Thirteen-layer independent audit

After implementation, perform a fresh audit rather than trusting previous completion marks:

1. Architecture and maintainability.
2. Visual design and UI consistency.
3. Gesture and interaction correctness.
4. Playback engine stability.
5. Network streaming reliability.
6. Navigation and state management.
7. Responsive layouts.
8. Accessibility.
9. Security.
10. Privacy and storage.
11. Performance and memory.
12. Automated and device testing.
13. Build, signing, and release readiness.

### 4.5 Final independent audit

- [ ] P4-097 Re-audit all previously identified findings.

- [ ] P4-098 Inspect final Git diff for unintended changes.

- [ ] P4-099 Verify no existing working features were removed.

- [ ] P4-100 Verify no unresolved critical or high-severity defects.

- [ ] P4-101 Verify every checklist entry has evidence or an explicit limitation.

- [ ] P4-102 Verify all project documentation matches actual implementation.

- [ ] P4-103 Verify a clean and reproducible build.

- [ ] P4-104 Complete final production-readiness assessment.



# 4. Strict PASS/FAIL execution protocol

Statuses: PENDING, IN_PROGRESS, FAIL, PASS, BLOCKED, NOT_APPLICABLE. Use NOT_APPLICABLE only with documented justification. Use BLOCKED only for genuine external limitations.

Implementation is not PASS. Static inspection is not runtime testing. Compilation is not functional verification. A successful APK build is not production readiness.

For every checklist item:

1. Identify the requirement.
2. Inspect existing implementation.
3. Identify root cause if defective.
4. Implement the appropriate fix.
5. Add/update relevant tests.
6. Execute verification.
7. If verification fails, investigate and fix root cause.
8. Rerun verification.
9. Record evidence (commands, actual outputs, test names, relevant files, device details where applicable).
10. Mark PASS only when acceptance criteria are satisfied.

Repeat until no actionable failures remain. Do not skip phases. If hardware, emulator, network access, or signing credentials are unavailable, mark the affected verification BLOCKED and continue independent work. Do not pretend that unavailable verification passed.

# 5. Durable progress and credit efficiency

Maintain WORK_PROGRESS.md after every completed milestone. Record current phase and checklist ID, completed and remaining tasks, failed verification, fixed defects, modified files, commands, actual test results, blockers, and exact next action.

On context/credit limits, process termination, or environment restart, resume from the saved checkpoint. Do not redo completed work unnecessarily. Use targeted searches, reusable components, incremental tests, full regression tests at phase boundaries and before release. Never compromise correctness, security, privacy, or coverage to save credits.

# 6. Final release acceptance criteria

Mark READY only if all four phases are complete, all applicable mandatory checklist items are verified PASS, no critical/high defects remain, automated and required runtime tests pass, build and lint pass, existing functionality is preserved, no unacceptable performance regression or release-blocking security finding remains, signing and upgrades are verified, and documentation is complete.

If mandatory verification is blocked, use CONDITIONAL or NOT READY; do not inflate completion. Do not introduce unrelated features such as advertisements, subscriptions, cloud accounts, analytics trackers, or AI functionality.

# 7. Final deliverables

```text
docs/
  UI_UX_MASTER_PLAN.md
  UI_UX_AUDIT.md
  UI_UX_CHECKLIST.md
  TEST_MATRIX.md
  PERFORMANCE_REPORT.md
  SECURITY_AUDIT.md
  FINAL_AUDIT_REPORT.md
  RELEASE_NOTES_3.5.md
WORK_PROGRESS.md
```

Also deliver updated source, automated tests, debug APK, release APK/AAB if signing and build prerequisites exist, SHA-256 checksums, actual runtime screenshots where supported, and final Git commit references. Never distribute a debug or unsigned APK as an official release.

# 8. Final report format

Provide one consolidated report only after completing the full execution and verification workflow across all four phases.

## SK PLAYER 3.5 — FINAL PRODUCTION AUDIT

### Executive summary

- Previous version:
- New version:
- Overall release verdict:
- Total checklist items: 271
- PASS:
- FAIL:
- BLOCKED:
- NOT_APPLICABLE:
- Verified completion percentage (state denominator):

### Phase results

| Phase | Total | PASS | FAIL | BLOCKED | N/A | Status |
|---|---:|---:|---:|---:|---:|---|
| Phase 1 | 72 | | | | | |
| Phase 2 | 38 | | | | | |
| Phase 3 | 57 | | | | | |
| Phase 4 | 104 | | | | | |

### Defect resolution

For each verified defect: finding ID, severity, root cause, modified files, implemented fix, verification evidence, and final status.

### Automated test results

Actual counts, failures, skipped tests, and execution commands.

### Device test results

Android versions, device specifications, tested interactions, playback formats, and actual outcomes.

### Before-and-after performance

Measured baseline and final values; UNVERIFIED when unavailable.

### Security and privacy results

Verified findings, mitigations, and remaining risks.

### Build verification

Debug build, release build, lint errors/warnings, APK signing verification, upgrade compatibility, artifact locations, SHA-256 checksums.

### Final thirteen-layer audit

Evidence-based PASS, FAIL, BLOCKED, or NOT_APPLICABLE for each layer.

### Remaining issues

Explicitly disclose all remaining issues and verification limitations.

### Final release decision

Choose exactly one:

- PRODUCTION READY.
- CONDITIONAL — EXTERNAL VERIFICATION REQUIRED.
- NOT PRODUCTION READY.

Do not substitute numerical scores for verified acceptance criteria.

# 9. Start execution now

Begin project discovery immediately, then execute Phase 1 → Phase 2 → Phase 3 → Phase 4 continuously. Do not return a plan instead of implementation. Do not stop between phases for routine approval. Do not mark unfinished work complete. Fix, test, verify, and repeat. Only deliver the final consolidated report after exhausting all executable implementation and verification work across all four phases.

**END OF MASTER PROMPT**

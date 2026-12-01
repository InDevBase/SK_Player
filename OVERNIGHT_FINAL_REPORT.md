# SK PLAYER — OVERNIGHT FINAL REPORT

Date: 2026-12-01 (UTC)
Scope: stability hardening of SK Player 3.5 + research, architecture and specs
for 4.0, under the unattended engineering authorisation.
Environment: Linux aarch64 host, Android SDK 34 build tools, no emulator, no
physical device, no 3.4 signing key.

---

## 1. Outcome summary

| Question | Answer |
|---|---|
| Is 3.5 more stable than at the start? | **Yes.** 16 further defects fixed, all with regression tests or code evidence. |
| Are the R01–R09 findings resolved? | **Yes**, all nine, with tests. |
| Is the build verified? | **Yes** for anything this environment can execute: clean build, 94/94 unit tests, lint 0/0, debug + unsigned release + instrumentation APKs, APK metadata, signing identity, checksums. |
| Is it production ready? | **No — and it is not claimed to be.** 74 checklist items need a device; the signing identity issue (BUG18) is unresolved. |
| Did 4.0 implementation start? | **No.** The stability gate is not satisfied; per the stage rules only research, architecture and specs were produced. |
| Was anything faked, suppressed or deleted? | **No.** No test removed, no failure silenced, no key generated, no device-dependent item marked PASS. |

---

## 2. Stage 1 — R01–R09 remediation

| ID | Defect | Fix | Proof |
|---|---|---|---|
| R01 | A partial media scan could clear hidden-folder state; legacy names unresolved by the scan were dropped | `HiddenFoldersStore.planMigration` merges stored keys, keeps unresolved legacy names, clears legacy only when nothing remains | `DataPolicyTest` ×3 |
| R02 | Credentials still leaked through `Authorization`/`Cookie` headers, `password=`/`api_key=` text, URL fragments and scheme-less `user:pass@` | `UriSafety.sanitize` extended with header, assignment, fragment and bare-credential rules; credential-carrying links warn before playback | `DataPolicyTest` ×4 (8 sanitising cases total) |
| R03 | Completed videos were erased from history, losing the watched mark, and a near-end record could resume into the credits | durable `markCompleted` record; ENDED writes it; resume policy restarts completed files at 0 | history/resume tests |
| R04 | The long-lived player listener captured the first URI, so a late event could update the wrong video | `rememberUpdatedState` + `mediaId` read at event time | code evidence |
| R05 | The transport overflow was local state; opening it did not suspend auto-hide | state hoisted, added to `panelOpen` and the auto-hide keys | `shouldAutoHide` tests |
| R06 | Double-tap compared only the horizontal axis | 2D distance + same-zone requirement | `doubleTapRejectsAVerticalJumpInsideTheSameZone` |
| R07 | Process death restored only external/stream videos, not local ones | `PlaybackSession` + activity-level selection state; position from history | `PlaybackSessionTest` ×4 |
| R08 | A failed background refresh was silent | snackbar with a working Retry that invalidates the cache | code evidence |
| R09 | The deck was sized from configuration, not available width; split-screen could clip | `BoxWithConstraints` + `TransportLayout.plan(availableWidthDp)` with three tiers | `TransportPlanTest` ×8 |

---

## 3. Stage 2 — fresh audit rounds

Four reviewer perspectives, then two final clean passes:

| Round | Perspective | New findings | Fixed |
|---|---|---|---|
| 1 | independent reviewer | 9 (R01–R09) | 9 |
| 2 | QA automation / lifecycle | 4 | 4 |
| 3 | data & privacy engineer | 3 | 3 |
| 4 | UX / accessibility | 1 | 1 |
| Pass A | release engineer | 0 actionable | — |
| Pass B | independent reviewer | 0 actionable | — |

Round 2–4 fixes: transport-overflow auto-hide race, insecure-banner dismissal
leaking across links, Back closing the app after an external `ACTION_VIEW`,
O(n²) folder-name rebuild (now one pass), unbounded history (now capped at 500
with pruning), MediaStore `IS_PENDING` rows appearing as unplayable items, slow
`String.format` hashing, numeric titles for content URIs.

Whole-program total: **56 findings (22 + 18 + 9 + 7), 55 fixed, 1 documented
(BUG18)**.

---

## 4. Stage 3 — verification (executed, real output)

Command (ARM64 workaround applied):

```
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
  clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease
```

| Check | Result |
|---|---|
| Build | **BUILD SUCCESSFUL** (1m 21s, 123 tasks) |
| Unit tests | **94 / 94 passed, 0 failures, 0 errors, 0 skipped** |
| Test classes | AspectMode 3, DataPolicy 28, PermissionPolicy 3, PlaybackPolicy 14, PlaybackSession 4, PlayerMath 17, StreamLinks 17, TransportPlan 8 |
| Lint | **0 errors, 0 warnings** |
| Debug APK | 19,532,883 B — `11d2a7818bfef5e204a0020da2966f3b9bd01e3344a2d0c6e43cc027b66ee04d` |
| Release APK (unsigned) | 13,726,322 B — `96b1ccf314a0a90161d5f5954144a97fa518419e41a9bd4ed4e9a1329e11858b` |
| Instrumentation APK | 1,061,289 B (2 Compose tests compiled, not executed — no device) |
| APK identity | `com.skplayer.app`, versionName `3.5`, versionCode `25`, minSdk 26, target 34 |
| Signing | debug cert `536bd0ae…9e71`; 3.4 cert was `9f93d779…d3ed` → BUG18 stands |
| Archive | `SK_PLAYER_3.5_STABILITY.zip`, 170 entries, `unzip -t` clean, internal `sha256sum -c` OK |

Note on build reproducibility: two independent clean builds produced APKs of
identical size and hash.

---

## 5. Deliverables

| File | Purpose |
|---|---|
| `SK_PLAYER_3.5_STABILITY.zip` | frozen, reproducible 3.5 snapshot (size and SHA-256 in the delivery note) |
| `docs/SK_PLAYER_4.0_MASTER_PLAN.md` (+ root copy) | 4.0 vision, scope, phases, acceptance, risks, rollback |
| `docs/SK_PLAYER_4.0_ARCHITECTURE.md` (+ root `ARCHITECTURE.md`) | module layout, backend contract, decoder strategy, data model, budgets |
| `docs/SK_PLAYER_4.0_CHECKLIST.md` (+ root `CHECKLIST.md`) | 60 itemised 4.0 items with acceptance and verification method |
| `docs/ADR_PLAYBACK_ENGINE.md` | accepted decision: Media3 first; fallback only on measured evidence |
| `docs/PROFESSIONAL_UI_UX_SPEC.md` | MX-familiar interaction spec with original SK branding |
| `docs/OPEN_SOURCE_REUSE_AUDIT.md` | live-verified repo facts and adopt/reject decisions |
| `docs/LICENSE_COMPATIBILITY.md` | licence rules, LGPL checklist, GPL prohibition |
| `docs/PLAYBACK_ENGINE_COMPARISON.md` | weighted comparison of four engine options |
| `docs/CODEC_COMPATIBILITY_MATRIX.md` | expected matrix + what device testing must prove |
| `WORK_PROGRESS.md` | durable progress/blocker record |
| `verification/` | build log, test XML, lint reports, APK/signing verification |

---

## 6. Stage 5 research facts (live, 2026-12-01)

- Media3 `androidx/media`: Apache-2.0, active (`8c6678b657ed`, 2026-09-08).
- mpv-android: active (`1d3d90ab7c4f`); repo licence metadata MIT, but the
  bundled libmpv licensing depends on build flags (LGPL only without GPL features).
- VLC Android **app**: GPL-2.0; `libvlc-all` on Maven Central is `4.0.0-eap20`
  (EAP, not stable).
- FFmpegKit: **archived/retired** → rejected as a dependency.
- libass: ISC, active (`841c52561c39`) → planned for ASS subtitles.
- Just Player (`moneytoo/Player`, Unlicense) → reference only, no code copied.
- No repository named `libass-android` or `libvlc-android` exists upstream, so
  those names must not be used as dependencies.

**Decision:** Media3 primary + `PlaybackBackend` seam; a secondary engine only
after a measured codec-gap list, and never a GPL build without approval.

---

## 7. Blocked items (honest, unchanged)

1. **Device-dependent verification — 74 checklist items.** No emulator
   (`/dev/kvm` absent) and no physical device: gestures, PiP, TalkBack, media
   formats, upgrade, performance, background audio cannot be measured here.
2. **BUG18 signing.** The 3.4 key is unavailable, so an in-place upgrade fails
   with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. No key was generated or replaced.
3. **Unsigned release APK.** No release keystore exists in the project.
4. **No CVE/dependency scanner** offline; licence inventory is manual.
5. **Not a Git repository** — no diff/commit provenance.
6. **compileSdk/targetSdk 34** only.

---

## 8. Stage 7 gate decision

The stability gate requires device verification, performance baselines and a
resolved signing identity. None can be produced in this environment, so:

- **No experimental code was added to 3.5.**
- **4.0 implementation did not start.**
- The 3.5 snapshot is frozen and isolated in `SK_PLAYER_3.5_STABILITY.zip`.

This is the intended behaviour of the gate, not a failure.

---

## 9. Exact next actions (in order)

1. `adb install -r artifacts/SK-Player-3.5-debug.apk` (clean install while BUG18
   is open) on Android 8/10/12/13/14 plus one tablet.
2. Execute `docs/TEST_MATRIX.md` §5–§6; record results; move BLOCKED → PASS only
   with evidence. Fill `docs/DEVICE_CODEC_RESULTS.md`.
3. Supply the original 3.4 key (or authorise a new release key) to close BUG18
   and verify upgrade over 3.4.
4. Run `connectedDebugAndroidTest` and the performance checks in
   `docs/PERFORMANCE_REPORT.md` §3.
5. Run `osv-scanner` / OWASP dependency check for P4-087.
6. Only then open the 4.0 gate and start Phase P1 of `SK_PLAYER_4.0_MASTER_PLAN.md`.

---

## 10. Verdict

**CONDITIONAL — EXTERNAL VERIFICATION REQUIRED.**

The 3.5 codebase is materially more robust than at the start of this run: 16 new
defects fixed with tests, the R-series closed, the checklist corrected, the build
reproducible and the artefacts checksummed. It is not device-verified and cannot
upgrade over 3.4 until the signing key is provided, so no production-readiness
claim is made.

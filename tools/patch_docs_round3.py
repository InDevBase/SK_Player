import io

p = 'WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()
anchor = "## Session 14 — full-program audit round 1 (integration remediation)"
block = """## Session 15 — audit rounds 2 and 3: lifecycle/concurrency, decoder selection, CI, CVE scan

Branch `feat/p3-background-playback`. `main` (`2d60862`) and the 3.5 baseline untouched.

### Round 2 findings (fixed)

| ID | Severity | File / function | Root cause | Fix | Test |
|---|---|---|---|---|---|
| R2-08 | Critical | `playback/MediaItems.kt` `PlaybackOwnership` | the engine was released **before** the service stopped, leaving the `MediaSession` bound to a released player | ordering encoded as data (`PlaybackOwnershipPolicy.steps`) and executed in that order: stop → release → start | 3 tests |
| R2-09 | High | `ui/PlayerScreen.kt` ownership block | ownership side effects (service stop, engine release) ran inside `remember {}`, i.e. during composition | moved to `LaunchedEffect`; `remember` only decides the owner and looks up the holder | build + review |

### Round 3 finding (fixed)

| ID | Severity | File / function | Root cause | Fix |
|---|---|---|---|---|
| R3-01 | High | `ui/PlayerScreen.kt` sync sheets | with the process-owned engine the subtitle/audio offsets are volatile caches refreshed only on media transition, so a timing change **did not apply until the next video** | both commit paths call `engineHolder?.refreshOffsets()` after persisting |

**Clean-pass counter:** round 1 found 7 defects, round 2 found 2, round 3 found 1 — the
counter therefore resets to 0. Two consecutive clean passes have **not** been reached.

### Delivered in this session

| Item | State |
|---|---|
| Genuine decoder selection (B-12) | `playback/DecoderSelectorFactory` — a real `MediaCodecSelector` that orders Media3's own candidate list by the tested `DecoderPolicy.selectionOrder` (hardware-first, or software-first), installed at player construction through `SkRenderersFactory.setMediaCodecSelector`. Every candidate is kept so Media3's fallback still has somewhere to go. Deliberately not exposed as a UI switch: applying it to a live engine would need a player rebuild, and a control that only took effect on the next launch would be fake. |
| libass CI build | `.github/workflows/native-libass.yml` + `native/libass/build.sh` + pinned `versions.env` + meson cross file: builds fribidi/freetype/harfbuzz/libass per ABI with 16 KB page alignment and fails closed on checksum mismatch. Nothing is packaged into the APK until a device test passes. |
| Emulator/instrumentation CI | `.github/workflows/android-verify.yml`: unit tests + lint + debug APK, then `connectedDebugAndroidTest` on an API 34 x86_64 emulator with KVM. |
| Dependency + secret scanning in CI | `.github/workflows/dependency-scan.yml`: `osv-scanner` on the Gradle lockfile, a fallback OSV API query that fails the build on any advisory, and gitleaks. |
| **Real vulnerability scan** | OSV API queried for all 13 direct dependencies: HTTP 200, **0 advisories**. Evidence and limits in `docs/DEPENDENCY_SCAN.md`, raw response in `verification/osv-scan-raw.json`. |

### Verification

- **273 tests, 0 failures** (270 preserved + 3 ordering tests).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-audit-round2b.log`).
- Debug APK 20,584,835 B `1454b3c3…`; release unsigned 14,566,512 B `2a377c16…`;
  androidTest unchanged.

### Still blocked (evidence recorded, not hidden)

- **libass runtime** — the build is CI-only; no artifact has been produced in this
  container (no NDK), and no device test has run. ASS/SSA stays "basic text until the
  native renderer is verified".
- **Instrumentation/emulator** — the workflow exists but has never run in this
  environment (no `/dev/kvm`, no emulator image). Every runtime row stays BLOCKED.
- **Signing (BUG18)** — the 3.4 private key is unavailable; the release APK remains
  unsigned on purpose. Nothing was replaced or invented.
- **Performance measurements** — no execution device, so no numbers are claimed.

"""
assert anchor in s
s = s.replace(anchor, block + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('WORK_PROGRESS session 15 written')

p2 = 'docs/SK_PLAYER_4.0_CHECKLIST.md'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("| B-12 | Software-preferred decoder retry | a retry applies a `MediaCodecSelector` order instead of relying on engine fallback | instrumented + device | PENDING — `DecoderPolicy.selectionOrder()` is implemented and tested as the order; wiring it into `DefaultRenderersFactory.setMediaCodecSelector` is not done and is **not** claimed |",
 "| B-12 | Software-preferred decoder retry | a retry applies a `MediaCodecSelector` order instead of relying on engine fallback | instrumented + device | PARTIAL — a real `MediaCodecSelector` (`DecoderSelectorFactory`) built on `DecoderPolicy.selectionOrder` is installed at construction; applying it to a running engine (the actual retry) still needs the player rebuild + device proof |")
io.open(p2, 'w', encoding='utf-8').write(t)
print('checklist updated')

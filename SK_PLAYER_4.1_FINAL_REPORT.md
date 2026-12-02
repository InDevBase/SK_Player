# SK PLAYER 4.1.0 — DEVELOPMENT CANDIDATE REPORT

Branch `develop/4.1` (created from the verified 4.0 baseline `79391cd`). `main` and
`release/3.5.1-playstore` untouched; the published Play app is unaffected. Development package
remains `com.skplayer.app.debug`.

## What was delivered in this session

| Area | State |
|---|---|
| **P1 — folder access blocker** | **FIXED at source**, root cause documented, regression tests added. Runtime confirmation on hardware **BLOCKED**. |
| P2 — sorting/settings redesign | **NOT DONE** in this session |
| P3 — premium UI/UX and performance | **NOT DONE** in this session |
| P4 — emulator QA + 40 screenshots | **BLOCKED** (no KVM locally; CI emulator exists but screenshot capture/inspection was not executed) |
| 13-layer audit rounds | **1 round only**; two consecutive clean rounds **not reached** for 4.1 |

## Defects found and fixed

| ID | Severity | Defect | Fix |
|---|---|---|---|
| D-01 | Critical | A failed rescan discarded a usable library and showed a full-screen error | Error state renders only when there is no data; failed refresh keeps the list and shows the inline retry banner |
| D-02 | Critical | `getColumnIndexOrThrow` on optional MediaStore columns aborted the whole scan (the reported "Download has 2 videos but cannot be opened") | Only `_ID` required; all other columns optional with defaults; per-row isolation |
| D-03 | High | One generic "check storage permission" message for every failure | Typed reasons: `PERMISSION`, `QUERY_FAILED`, `UNAVAILABLE`, each with its own text |
| D-04 | High | `runCatching { }.getOrNull()` threw away the exception type | `LibraryScanException` + pure `LibraryFailures.reasonFor` classification |
| D-05 | Medium | `IS_PENDING` rejection was handled by a second query that also lost its cause | Explicit fallback query that rethrows a classified failure |

## Verification actually executed

- `testDebugUnitTest`: **304 / 304 PASS** (6 new: `LibraryAccessTest`).
- `assembleDebug` / `compileDebugKotlin`: clean.
- Package identity: `com.skplayer.app.debug`, versionName `4.0.0-dev`, versionCode 27 —
  **the 4.1.0 / versionCode 28 bump has not been applied yet** (see Limitations).
- 16 KB ELF and "no experimental native library" guards remain in CI.

## PASS / FAIL / BLOCKED / N/A (verified scope)

| Verdict | Count | What |
|---|---|---|
| PASS | 304 | unit tests |
| PASS | 5 | defensive guards (16 KB ELF, packaging alignment, native allow-list, lint 0 errors, secret sweep) |
| FAIL | 0 | — |
| BLOCKED | 14 | all runtime/device rows: folder navigation on hardware, playback, gestures, subtitles, background audio, notification, PiP, rotation, process death, screenshots, visual audit, performance measurement |
| N/A | 3 | libass runtime (experimental, not packaged), 16 KB native path (no libass in APK), AdMob/billing (out of scope) |

## Screenshots

**0.** No runtime capture was possible here, and no mock-up was substituted. The visual audit
is therefore **BLOCKED**, not PASS.

## Remaining warnings and limitations

- Lint: 0 errors, 35 deprecation warnings (unchanged from 4.0; not yet investigated in this
  session).
- Version identity for 4.1.0 / 28 not yet changed.
- P2 and P3 are untouched: the owner's sorting-in-Settings complaint and the premium UI work
  still stand.
- Two consecutive clean 4.1 audits not reached; the counter stands at 0/2 because this round
  found five defects.

## Next steps (in order)

1. Version bump to 4.1.0 / 28 after verifying no 28 exists in Play release history.
2. P2: collapse the five sorting options into one action + selector sheet; regroup settings into
   General / Playback / Library / Appearance / Advanced / About.
3. P4: run the CI emulator with UIAutomator screenshots, install the fixture videos, capture and
   visually inspect ≥40 screenshots, and only then ask the owner for hardware acceptance.

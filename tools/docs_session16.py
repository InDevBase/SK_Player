import io

p = 'WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()
anchor = "## Session 15 — audit rounds 2 and 3: lifecycle/concurrency, decoder selection, CI, CVE scan"
block = """## Session 16 — audit rounds 4-5, CI executed for real, instrumentation added

Branch `feat/p3-background-playback`. `main` (`2d60862`) and the 3.5 baseline untouched.

### Round 4 findings (fixed)

| ID | Severity | File / function | Root cause | Fix |
|---|---|---|---|---|
| R4-01 | Critical | `service/PlaybackService.kt` `onDestroy` | the service released the process engine even while it was **still playing** and the activity was still bound to it, leaving the player screen on a released player | release only when the engine is idle (`PlaybackEngineHolder.isPlaying()`), otherwise the engine stays with the activity |
| R4-02 | High | `ui/NowPlayingBar.kt`, `ui/LibraryScreen.kt`, `MainActivity` | the now-playing bar had **no tap action** (`onOpenPlayer = null`), so "reopen the mini-player" did nothing | `PlaylistQueues.current()` + `onResumePlayback`; tapping opens the item already loaded and `PlayerScreen` attaches instead of re-preparing, so playback is not restarted |
| R4-03 | Medium | `ui/PlayerScreen.kt` `replaceMedia` | the engine never received the library title, so the notification fell back to a URI-derived label | the display name is passed through `MediaRequest.title` |

### Round 5 findings (fixed) — CI defects found by actually running the workflows

| ID | Severity | Where | Root cause | Fix |
|---|---|---|---|---|
| R5-01 | High | `.github/workflows/native-libass.yml` | `meson`/`ninja` were never installed → `exit 127` | install them before configuring |
| R5-02 | High | `native/libass/build.sh` `fetch()` | `sha256sum -c` wrote "OK" to stdout and the helper returns its path by command substitution, so the extracted directory path was polluted | `sha256sum -c - >&2` |
| R5-03 | High | `native/libass/build.sh` | the meson cross file named compilers without a PATH | the script generates a per-ABI cross file with absolute NDK paths |
| R5-04 | Medium | `.github/workflows/dependency-scan.yml` | referenced a `gradle.lockfile` the project does not generate | the authoritative OSV API query set is used directly |
| R5-05 | Medium | `androidTest/` | the instrumentation job had **no tests to run** | `QueuePersistenceInstrumentedTest` (4 tests) exercises real `SharedPreferences`, the queue store and the notification `MediaItem` on device |

### CI executed for real (not just written)

| Workflow | Result | Evidence |
|---|---|---|
| `dependency-and-secret-scan` | **PASS** — osv + gitleaks | run `46830643706`, jobs `osv: success`, `secrets: success` |
| `android-verify` / `unit-and-lint` | **PASS on a clean GitHub runner** (unit tests, lint, debug APK — without the local aapt2 override) | run `46832208298` |
| `android-verify` / `instrumentation` | **FAIL** — `Could not find org.jetbrains.kotlin:kotlin-reflect:1.9.22` while resolving the plugin classpath on the cold emulator runner | run `46832208298`; the job now has a Gradle cache and SDK setup, re-run pending |
| `native-libass` | **FAIL** — now builds fribidi and freetype and reaches the harfbuzz compile, then the job is terminated (matrix job time budget) | runs `46831092907`, `46831703444`, `46832208298` |

**Clean-audit counter: 0/2.** Rounds 4 and 5 both produced actionable defects, so the
counter resets again. The gate in §15 of the mission is genuinely not met.

### Verification (local, full)

- **273 unit tests, 0 failures**; 4 instrumented tests added (not yet executed here).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-final-build.log`).
- Debug APK 20,584,835 B `347a0ff3…`; release unsigned 14,566,512 B `b7a68307…`;
  androidTest 1,064,255 B `b73466bd…` (now contains the instrumentation tests).

### Blockers with evidence

- **ASS/SSA native rendering** — CI reaches the harfbuzz compile then the matrix job is
  terminated; needs a longer `timeout-minutes` and a cached dependency layer. No artifact
  has been produced, so ASS rendering stays **PARTIAL/BLOCKED**.
- **Instrumentation execution** — needs the classpath fix above to be re-run; until then
  no runtime row is PASS.
- **Signing (BUG18)**, **measured performance**, **all device acceptance** — unchanged.

"""
assert anchor in s
s = s.replace(anchor, block + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('WORK_PROGRESS session 16 written')

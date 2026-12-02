import io

s = io.open('/home/ubuntu/SK/WORK_PROGRESS.md', encoding='utf-8').read()
block = """## Session 21 — 4.0 resumed from Session 17 (branch `feat/p3-background-playback`)

### Phase 1 — recovery and synchronisation
- Read the branch state: 4.0.0 work sat at `76c0786` on `feat/p3-background-playback`,
  with the accepted 3.5 baseline and `release/3.5.1-playstore` untouched.
- **Selectively integrated** the verified 3.5.1 migration: AGP **8.9.2**, Gradle **8.11.1**,
  compileSdk/targetSdk **36**, plus `ui/AboutLegal.kt` and its settings-sheet entry (the
  wording is shared with the website, so the in-app and public legal text cannot drift).
- Development version set to **4.0.0 / versionCode 27** after checking history
  (3.5.1 = 26 is live and under Google review; nothing below 27 collides).
- Explicitly **not** touched: `main`, `release/3.5.1-playstore`, the submitted Play release.

### Phase 2 — engineering
| ID | Fix | Evidence |
|---|---|---|
| R7-01 | **Engine ownership is explicit.** `PlaybackOwnershipPolicy.decide(serviceActive, activitiesAttached, isPlaying)`; `PlaybackEngineHolder` counts attached activities and the service marks itself active; `MainActivity.onStart/onStop` attach/detach. A **paused or buffering** player can no longer be released while an activity owns it, and the last owner pauses audio before releasing instead of leaving orphan sound. | `OwnershipRoundSevenTest` (5 cases), 278/278 unit tests |
| R7-02 | `tools/check_16kb.py` read Elf64 `p_flags` as `p_offset`, so every 64-bit library was reported misaligned. Fixed to parse the real Phdr layout and to check **both** `p_align ≥ 16 KB` and offset/vaddr congruence. | All four ABIs of `libandroidx.graphics.path.so` now **PASS**: the shipped APK is 16 KB compatible |
| R7-03 | `MainActivity` opts in to the Media3 `UnstableApi` it already uses; lint returned from 10 errors to **0 errors / 35 warnings** | lint report |
| R7-04 | libass CI made survivable: 100-minute job budget, `max-parallel: 2`, `fail-fast: false`, cached pinned tarballs + NDK, bounded `JOBS=4` instead of saturating the runner | workflow + `build.sh` |

### Verified in this session
- `testDebugUnitTest` **278 / 278 PASS** (`OwnershipRoundSevenTest` added).
- `lintDebug` **0 errors**, 35 deprecation warnings.
- `assembleDebug` produces the development APK; `tools/check_16kb.py` passes on all ABIs.
- Commits: `d4e703a` (SDK 36 + ownership + legal + 16 KB check), plus the libass CI commit.

### Genuine blockers
- **libass cross-build still fails in CI** — now reaches the freetype install and then exits
  `127` (command not found) on all three ABIs. The workflow installs meson, ninja,
  pkg-config, nasm and autotools before the build, so the missing command is inside
  `native/libass/build.sh`; it needs one more iteration with the failing command printed.
  Until an artifact exists and passes a device test, ASS/SSA stays **PARTIAL/BLOCKED**.
- **Audit gate: 0/2.** Round 7 itself produced four actionable defects (above), so the
  counter reset again. Rounds 8+ are not yet run.
- No device/emulator execution of this build in this session; instrumentation tests are not
  claimed as passed.

"""
if 'Session 21' not in s:
    s = s.replace("## Session 20 —", block + "## Session 20 —", 1)
io.open('/home/ubuntu/SK/WORK_PROGRESS.md', 'w', encoding='utf-8').write(s)
print('session 21 documented')

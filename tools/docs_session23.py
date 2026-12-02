import io

p = '/home/ubuntu/SK/WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()

block = """## Session 23 — round 9: service ownership, libass artifacts verified

Resumed from `f391ba5`. Round 9 audited the service path and the native pipeline.

### Round 9 findings (fixed)

| ID | Severity | Where | Root cause | Fix |
|---|---|---|---|---|
| **R9-01** | Critical | `PlaybackService.onCreate` | The service called `setServiceActive(true)` on whatever `peek()` returned **before** `buildSession()` created the engine. In the normal start order the engine did not exist yet, so the flag was set on nothing; afterwards the policy saw an unowned engine while the service was actively serving it and could pause or release it. | The service records the exact instance it claims (`ownedHolder`) and attaches it in the `OwnerRegistry` with its own key, exactly like the activity. |
| **R9-02** | High | `PlaybackService.onDestroy` | The `PAUSE` branch paused audio and stopped there, leaving the engine, its equalizer and its audio session alive with **no owner** — a leak, not a safe state. | `PAUSE` now means "silence it, then destroy it": pause followed by `release()`. Documented on `Release.PAUSE`. |
| **R9-03** | High | `PlaybackService` | The service was invisible to the owner registry, so `ownerCount()` described activities only and the "service is active" bit was a second, staleable channel. | The service is a first-class owner key; the destroy path detaches that key **first** and then decides from the remaining owners. |
| **R9-04** | Medium | `PlaybackService.onCreate` failure path | A failed session build called `stopSelf()` but left the holder flagged as service-owned. | `dropOwnership()` clears the flag and the registry claim before stopping. |

### Native libass: CI complete, artifacts verified independently

`native-libass` is **green on all three ABIs**. The workflow also runs the real ELF verifier
as a job step, and the downloaded artifacts were re-verified here against their own recorded
checksums:

| ABI | SHA-256 of the built `libass.so` | 16 KB ELF check |
|---|---|---|
| arm64-v8a | `5bb374b0fcd10a0c9edc4f6b03f9f60a05c311d7fdc6ebfcdcaa904936d0ac96` | PASS (all PT_LOAD `p_align >= 0x4000`) |
| armeabi-v7a | `10a8c55f17fc0a0fba4387b8cedbf7004a7f3cc5671819ed3c68ee0ce43ac7e2` | PASS |
| x86_64 | `2c57e8517e13111c11ba3d7d90547b1eba5b087414231384320cdf3acf1c9d88` | PASS |

The four fixes that got it there: `autogen.sh` fallback to `autoreconf`, Android-specific
`--disable-fontconfig --disable-require-system-font-provider`, `configure`/`make` run inside
the source tree, and `bash -x` plus bounded `JOBS` so the next failure names itself.
**The library is still not packaged into the APK**: it needs a device test of ASS/SSA
rendering and a licence review of what gets bundled, so ASS support remains PARTIAL.

### Verified
- `testDebugUnitTest` **288 / 288 PASS** (`OwnershipRoundNineTest`, 4 cases, added).
- `lintDebug` **0 errors**, 35 warnings.
- `assembleDebug` clean (`verification/4.0-r9-build.log`).
- Development APK `SK-Player-4.0.0-dev-r9-debug.apk` — SHA-256
  `949ab3a6454899876372cd4a749f3bbff841c58711f9fd4b156d461b3983dbb4`,
  package `com.skplayer.app.debug`, versionCode 27, versionName `4.0.0-dev`.
- `artifacts/4.0/SHA256SUMS.txt` lists the APKs and the three verified `libass.so` files.

### Audit counter
**0/2.** Rounds 7, 8 and 9 each produced actionable defects, so the counter resets every
time. Round 10 is the next attempt at a clean pass; it has not been run.

"""

anchor = "# SK PLAYER — WORK PROGRESS\n\n"
assert anchor in s, "WORK_PROGRESS header changed"
if 'Session 23' not in s:
    s = s.replace(anchor, anchor + block, 1)
io.open(p, 'w', encoding='utf-8').write(s)
assert 'Session 23' in io.open(p, encoding='utf-8').read()
print("WORK_PROGRESS.md session 23 written and verified")

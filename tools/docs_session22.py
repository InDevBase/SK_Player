import io

p = '/home/ubuntu/SK/WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()

block = """## Session 22 — round 8: exact-instance engine ownership, 16 KB verifier in CI

Resumed from commit `476ea74`. An independent audit of that commit found the ownership defect
fixed here; the audit also showed that the Session 18-21 documentation scripts had silently
no-op'd (their anchors never matched, so `WORK_PROGRESS.md` was never written). Those sessions
are reconstructed below and the doc script now asserts before it writes.

### Round 8 findings (fixed)

| ID | Severity | File | Root cause | Fix |
|---|---|---|---|---|
| **R8-01** | Critical | `MainActivity`, `PlaybackEngineHolder`, `PlayerScreen` | Ownership was a counter attached only in `Activity.onStart`. That runs **before** the player screen creates the engine, so a holder created later was never attached; the service then saw `activitiesAttached == 0` and could pause or release a player the activity was still showing. A second attach for the same activity also inflated the count, so last-owner cleanup never fired. | Identity-keyed `OwnerRegistry` (pure Kotlin, JVM-tested): `attach(key)`/`detach(key)` are idempotent. The activity stores the **exact holder instance** it attached (`attachedHolder`) and detaches that instance; the player screen claims its own key in a `DisposableEffect`, so an engine created after `onStart` is always owned. |
| **R8-02** | High | `tools/check_16kb.py` | The verifier was never wired into native CI, and a bare `.so` path could not be checked at all. | `read_library()` accepts an APK, AAB or a raw `.so`; the native job now runs the real ELF verification on the library it just built, and `android-verify` runs it on the APK plus `zipalign -c -P 16` for packaging alignment. |
| **R8-03** | High | `native-libass.yml` | The build died with exit `127` and the log named no command. | The native job runs the build under `bash -x`, so the next failure names the exact missing binary instead of a bare status code. |
| **R8-04** | Medium | `WORK_PROGRESS.md` | Four sessions of documentation were never written because the update scripts replaced non-matching anchors without asserting. | Sessions 18-22 written directly; the update helper now asserts the anchor exists. |

### Verified in this session
- `testDebugUnitTest` **284 / 284 PASS** — `OwnershipRoundSevenTest` (5) and the new
  `OwnershipRoundEightTest` (6) cover the release decision matrix, idempotent attach, detach of
  the exact instance, the engine-created-after-onStart case and the last-owner rule.
- `lintDebug` **0 errors**, 35 deprecation warnings.
- `assembleDebug` clean (`verification/4.0-r8-build.log`).
- **16 KB**: real ELF verifier passes on all four ABIs of the packaged APK
  (`libandroidx.graphics.path.so`, PT_LOAD `p_align >= 0x4000` and offset/vaddr congruence);
  `zipalign -c -P 16 -v 4` on the debug APK reports **Verification successful**.

### Still open
- **libass**: CI now prints the failing command; the build has not yet produced an artifact, so
  ASS/SSA stays PARTIAL/BLOCKED.
- **Audit gate 0/2**: rounds 7 and 8 each produced actionable defects.
- Instrumentation jobs: executed in CI, results must be read from the run, never assumed.

## Session 21 — 4.0 resumed: SDK 36 migration, round-7 ownership, legal screen

- Integrated the verified 3.5.1 toolchain (AGP 8.9.2, Gradle 8.11.1, compileSdk/targetSdk 36)
  and the offline `AboutLegal.kt` screen; development version set to **4.0.0 / 27** (3.5.1 = 26
  is live on Play and was not touched).
- R7-01: `PlaybackOwnershipPolicy.decide(serviceActive, activitiesAttached, isPlaying)` so a
  paused or buffering player is never released while an activity owns it.
- R7-02: `check_16kb.py` read Elf64 `p_flags` as `p_offset`; fixed to parse the real Phdr layout.
- R7-03: Media3 `UnstableApi` opt-in on `MainActivity`; lint 10 errors → 0.
- R7-04: libass CI given a 100-minute budget, `max-parallel: 2`, cached sources/NDK, `JOBS=4`.

## Session 20 — signing, in-app legal, official website

- Upload key created on the owner's instruction (4096-bit RSA, PKCS12), stored outside the
  repository with a 0600 password file; signing enabled only through `SK_UPLOAD_*` env vars.
- First signed AAB verified (`jarsigner -verify`, base module, `BundleConfig.pb`,
  `META-INF/SK-UPLOA.RSA`); certificate SHA-256 recorded.
- Offline in-app About & Legal; `website/` (home, privacy, terms, support, 404, robots, sitemap,
  comment-only `app-ads.txt`, security headers) prepared for Cloudflare Pages.

## Session 19 — monetization-aware listing and honest claims

- Removed A-B repeat and subtitle styling from the 3.5.1 listing: both are 4.0-only features.
- No permanent "ad-free" promise anywhere: listing, privacy policy, Data Safety worksheet and
  in-app text describe the planned AdMob + one-time Remove Ads update.
- Upload-key plumbing, key-creation helper and release verification script added.
- OSV scan: 14 direct coordinates, HTTP 200, 0 advisories.

## Session 18 — Play Store production preparation (3.5.1)

- Toolchain migration AGP 8.9.2 / Gradle 8.11.1 / API 36, versionName 3.5.1, versionCode 26.
- 170 unit tests, lint 0 errors, debug APK + release APK + release AAB.
- Permission declaration from the merged manifest, Data Safety worksheet, privacy policy,
  listing package, signing/rollback plan, Android 15/16 compatibility report.
- Store graphics and device acceptance left open: nothing was fabricated.

"""

anchor = "# SK PLAYER — WORK PROGRESS\n\n"
assert anchor in s, "WORK_PROGRESS header changed; refusing to write"
if 'Session 22' not in s:
    s = s.replace(anchor, anchor + block, 1)
else:
    raise SystemExit("session 22 already present")
io.open(p, 'w', encoding='utf-8').write(s)

# verify the write really happened
check = io.open(p, encoding='utf-8').read()
for marker in ('Session 22', 'Session 21', 'Session 20', 'Session 19', 'Session 18'):
    assert marker in check, marker
print("WORK_PROGRESS.md written and verified:", [m for m in ('18', '19', '20', '21', '22')
                                                 if f'Session {m}' in check])

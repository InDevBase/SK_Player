import io

p = '/home/ubuntu/SK/WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()

block = """## Session 24 — rounds 10-13: exact service claim, instance-keyed service state

Resumed from `6547055`. Four further audit rounds; each produced at least one real defect, so
the clean-audit counter never reached 1 until round 14 (see below).

### Findings and fixes

| ID | Round | Severity | Root cause | Fix |
|---|---|---|---|---|
| **R10-01** | 10 | Critical | `onDestroy` still had a `peek()` fallback, so a service that never claimed an engine - or whose session build failed - could act on "whatever engine exists now" and destroy the activity's player | the service claims the exact instance inside `buildSession()`; destruction has **no** fallback and only touches `ownedHolder` |
| **R10-02** | 10 | High | nothing enforced "libass stays experimental" | `tools/check_no_experimental_native.py` fails any artifact that packages a native library outside the allow-list; wired into `android-verify` |
| **R11-01** | 11 | High | service destruction duplicated the detach-and-decide sequence that `dropOwnership()` implements, so two copies could drift | `onDestroy` delegates to the single helper |
| **R12-01** | 12 | High | `POST_NOTIFICATIONS` was declared in the manifest but never requested, so on Android 13+ the media notification could be withheld while the service ran | requested only when the user opts in to background audio, never at launch |
| **R13-01** | 13 | Critical | service ownership was one boolean: a **delayed** destroy of an old service instance cleared the flag of the instance that had already replaced it, and the policy then treated a live service as gone | service ownership is a second `OwnerRegistry` keyed by service instance; `serviceActive` is derived, and an old instance can only remove its own key |

### Ownership transitions verified by tests
`OwnershipRoundTenTest` (6 cases) walks the real order: activity claims at `onStart` → player
screen claims when it creates the engine → service claims at session construction; then screen
leaves, activity leaves, service dies late, and failed construction. `OwnershipRoundThirteenTest`
(4 cases) proves an old service instance cannot silence a replacement and that activity/screen
claims survive every service transition.

### Verification (round 14 evidence)
- `testDebugUnitTest` **298 / 298 PASS**.
- `lintDebug` **0 errors**, 35 deprecation warnings.
- `assembleDebug` clean (`verification/4.0-r13-build.log`).
- `tools/check_16kb.py` PASS on all four ABIs; `zipalign -c -P 16` → *Verification successful*.
- `tools/check_no_experimental_native.py` → only `libandroidx.graphics.path.so` packaged; libass
  **not** in the APK.
- Merged debug manifest re-read from the built APK: 9 permissions, `READ_EXTERNAL_STORAGE`
  capped at API 32, no `MANAGE_EXTERNAL_STORAGE`.
- Secret-pattern sweep over `app/`, `tools/`, `native/`, `website/`, `.github/`: clean.

### Audit counter
Rounds 10, 11, 12 and 13 each found an actionable defect, so each **reset** the counter.
Round 14 is the first pass with no new finding in the verifiable scope; it counts as **1 of 2**.
Round 15 has not been run. Two consecutive clean audits are therefore **not yet reached**.

**libass stays experimental**: built and ELF-verified in CI, deliberately not packaged.

"""

anchor = "# SK PLAYER — WORK PROGRESS\n\n"
assert anchor in s, "WORK_PROGRESS header changed"
if 'Session 24' in s:
    raise SystemExit('session 24 already present')
s = s.replace(anchor, anchor + block, 1)
io.open(p, 'w', encoding='utf-8').write(s)
assert 'Session 24' in io.open(p, encoding='utf-8').read()
print('WORK_PROGRESS session 24 written and verified')

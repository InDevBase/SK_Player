# SK Player 4.2 — master plan (research + design, no production code)

Branch `develop/4.2` · worktree `/home/ubuntu/SK-4.2` · base `develop/4.1` @ `6b441ac`.
`main`, `release/3.5.1-playstore`, `develop/4.0`, `develop/4.1` and
`feat/4.1-monetization` are untouched; nothing was published.

## 1. Objective

The owner has used MX Player for five years. SK Player 4.2 must make the *playback
experience* immediately familiar to that user, implemented originally.

Familiarity here means **muscle memory**, not pixels: where the controls are, how big
they are, what a drag does, how long the chrome stays, where the menu lives. It does
**not** mean copying MX's palette, icons, fonts, copy or code.

| in scope | out of scope |
|---|---|
| playback chrome geometry, hierarchy and timing | MX's proprietary assets, fonts, icons |
| gesture model and sensitivity | a second decoder stack / engine replacement |
| the menu surface (right drawer, sections) | online subtitles, account, Play integration |
| library density, sort keys, selection | MX's ad behaviour (not studied) |
| accessibility gaps SK can fix (labels) | libass/ASS packaging (licence + device work) |

## 2. What this phase produced

| deliverable | file | evidence behind it |
|---|---|---|
| observation report | `MX_PLAYER_OBSERVATION_REPORT.md` | 99 captures, 6 measurement harnesses |
| measurements table | `research/4.2-evidence/MEASUREMENTS.md` | parsed view hierarchies |
| evidence index | `research/4.2-evidence/INDEX.md` | file hashes + what each proves |
| playback UI spec | `PLAYBACK_UI_SPEC.md` | measured bounds → dp |
| gesture spec | `GESTURE_SPEC.md` | 4 measured seek runs + code reading |
| library spec | `MEDIA_LIBRARY_SPEC.md` | library captures + 4.1 code |
| parity matrix | `FEATURE_PARITY_MATRIX.md` | 61 rows, 7 classes |
| design system | `DESIGN_SYSTEM.md` | measured tokens + SK brand, contrast computed |
| implementation roadmap | `IMPLEMENTATION_ROADMAP.md` | file-by-file, 5 phases |
| test matrix | `TEST_MATRIX.md` | regression + performance gates |
| interactive prototype | `prototype/4.2/` (`index.html` + `style.css` + `app.js`, `check.js`) | **41/41** behavioural checks; phone link in `FINAL_RESEARCH_AUDIT.md` §6 |
| audit | `DESIGN_AUDIT_REPORT.md` | two independent reviews, 14 findings |
| final audit | `FINAL_RESEARCH_AUDIT.md` | post-audit round: two more cycles, 19 findings, corrected numbers, cleaned evidence, phone link |

## 3. The five findings that drive everything

1. **The transport row is one 46 dp band of six 56.8 dp slots** with the trio centred
   (measured). SK 4.1's 64/72 dp play button breaks that rhythm.
2. **The menu is a 196 dp right drawer of 48 dp rows**, six sections, remembering the
   last section (measured). SK 4.1's flat 14-row sheet is the single biggest
   familiarity gap.
3. **Horizontal seek is ~60 s per full screen width, duration-independent**
   (measured on 20:00 and 1:30 media). SK 4.1 uses 90 s.
4. **Auto-hide happens 1.35–2.16 s after the last touch while playing, and never while
   paused** (measured, 5 runs; a touch restarts the timer).
5. **The lock is a transport slot that gates all chrome**, and two of MX's transport
   buttons are unlabelled for TalkBack (measured). SK keeps the position and fixes
   the label.

## 4. Phases and gates

| phase | work | gate |
|---|---|---|
| **P0** repository protection | done: branch + worktree + baseline recorded | clean tree, no branch touched |
| **P1** device capture | done for 4.2-relevant surfaces on a redroid Android 11 container | every claim has a capture in `research/4.2-evidence/` |
| **P2** docs + prototype | this set | two audits (plus the post-audit round in `FINAL_RESEARCH_AUDIT.md`), prototype 41/41 |
| **P3** owner approval | **owner decides; production code stays frozen until then** | explicit approval of `PLAYBACK_UI_SPEC` + `DESIGN_SYSTEM` |
| **P4** production implementation | `IMPLEMENTATION_ROADMAP.md` P-1…P-5 | every existing test still passes; new tests from `TEST_MATRIX.md` |
| **P5** device verification | the 10-step device checklist, then the 4.1 acceptance run | measured numbers replace every "expected" |

**Production application code is frozen.** Nothing under `app/src` was modified by
this work: the only new files are `docs/4.2/`, `prototype/4.2/` and
`research/4.2-evidence/`.

## 5. Risks

| risk | impact | mitigation |
|---|---|---|
| MX's vertical gestures could not be triggered in the container | brightness/volume feel could differ from MX | device step 1–2 in the observation report; SK's maths is already duration-independent and clamped, so the risk is *feel*, not correctness |
| landscape measured on a 1920×1080 logical display, not a rotation | landscape sizing may be off on a real 731×411 device | cap slot width at 96 dp (spec) and verify on device step 5 |
| drawer width 196 dp on a 320 dp screen leaves 124 dp of video | cramped on small phones | at < 360 dp the drawer becomes full-width minus 56 dp; documented in the spec |
| adding a drawer + 5 sheets grows `PlayerScreen.kt` (already 4,731 lines) | maintainability regression | P-1 extracts the chrome into `ui/player/` composables *before* adding anything |
| a numeric aspect list needs surface-level ratio maths Media3 does not expose directly | wrong cropping | implement as `AspectRatioFrameLayout` resize modes + a `ContentScale` wrapper; gate behind the existing `AspectMode` seam |
| seeking window change (90 s → 60 s) may feel worse to existing SK users | regression for *our* users | it is a preference: `SEEK_WINDOW_MS` becomes a setting with 60 s default, 30/60/90 s options |

## 6. External blockers (as of this phase)

1. **No physical device**: sensor rotation, TalkBack, Bluetooth/headset keys, Doze,
   PiP, notification controls, true 60 Hz jank, real decode — all **blocked**.
2. **No Play Services in the study container**: MX's ads, account screens and any
   Play-billing surface were not observable and are out of scope.
3. **Pinch zoom** could not be injected with `adb` (single pointer only) — MX's pinch
   behaviour is **not verified**; SK keeps its own (zoom 1–4×, clamped pan).
4. **Visual inspection tool returns HTTP 403** here, so no screenshot was judged by
   eye; every claim is a hierarchy dump or a numeric pixel probe.
5. **Owner approval** of the prototype is required before any production change.

## 7. Definition of done for this phase

* 10 documents in `docs/4.2/`, each cross-referencing evidence files.
* Every measured number traceable to a capture in `research/4.2-evidence/INDEX.md`.
* Prototype runs and passes its own behavioural checks (41/41) and is reachable from a
  phone over HTTPS (`FINAL_RESEARCH_AUDIT.md` §6).
* Two independent review passes recorded, every confirmed defect fixed, remaining
  disagreements documented.
* Branch pushed; 4.1 and the Play release untouched.
* No production code changed.

## Round-2 redesign status (prototype only)

* Media library concept: **accepted** by the owner; alignment reworked (56 dp icons in
  72 dp rows, badge anchored to the icon, full-bleed on phones, bottom banner flush).
* Playback interface: **rebuilt** against the measured MX dump — bands 56 / 50 / 46 dp,
  six 56 × 46 dp slots, `lock | prev | play | next | seek− | seek+`, play on the screen
  centre, D-01 withdrawn, D-01′ (seek slot compression) added.
* Real playback: a 90 s CC0 video with a CC0 WebVTT track replaces the gradient
  placeholder; play/pause, seek, auto-hide, HUDs, lock, resume and the drawer are live.
* Verification: 45/45 behaviour checks (also over the public HTTPS URL), 38 reference
  rows at 0 tolerance violations, both review rounds at zero open findings.
* **Production code untouched**: `git diff develop/4.1 -- app/` is still empty and
  nothing is started from `IMPLEMENTATION_ROADMAP.md` until the owner approves.

See `VISUAL_AUDIT_ROUND2.md` for the evidence and `screenshots/r2/` for the captures.

## Deep playback architecture round (current)

The playback interface was rebuilt a third time, this time from the runtime structure
rather than from screenshots:

* `MX_PLAYBACK_ARCHITECTURE.md` — 32 states of MX Player 3.7.1 captured with their full
  view hierarchies (portrait, landscape, every dialog), and what they prove about the
  component tree, the layout rules, the visibility state machine and the gestures.
* `PLAYBACK_ARCHITECTURE_SPEC.md` — the functional and architectural specification the
  prototype implements, with the only deliberate deviation (D-01′, the 5 px control
  overlap the reference has and SK removes).
* `playerdemo/` — a separate Android module (Compose + Media3 1.4.1, the product's own
  stack) that runs the real engine. `app/` is untouched; the approved home screen, the
  monetisation and the 4.1 artefacts are untouched.
* `PLAYBACK_AUDIT_APK.md` — 38/38 geometry checks against the MX dump, the behaviour that
  was verified on the device, the two audit rounds and their fixes, and the honest list of
  what is still broken or unverified.

The APK is committed at `artifacts/4.2/sk-player-4.2-playback-demo-debug.apk`.

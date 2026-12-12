# SK Player 4.2 — independent design audit

Two reviews were run against this phase's deliverables, deliberately with different
lenses and without sharing findings until both were written down:

* **Review A — playback familiarity and UX**: does an MX user's hand find the right
  control, is every measured fact used correctly, is anything decorative or invented?
* **Review B — engineering, accessibility, security, evidence integrity**: can these
  documents be wrong, are the numbers traceable, is the plan executable, does it
  preserve 4.1, is anything claimed that was not measured?

Each finding is classified **CONFIRMED** (real, fixed here), **REJECTED** (with the
reason) or **OPEN** (needs a device or an owner decision). Nothing is left as "will
fix later" without an owner.

Verdict after fixes: **the plan is sound and executable, with 8 open items that are all
external** (device runs, owner approval). No production code was changed, so nothing
here can regress the shipped app.

## 1. Review A findings

| id | sev | finding | class | resolution |
|---|---|---|---|---|
| A-01 | high | The drawer spec anchored the panel **below** the toolbar (56 + 8 dp), but the measurement is unambiguous: MX's first drawer row starts at y = 73 px on a device whose status bar ends at 63 px, i.e. the panel **covers the toolbar's right side**. A spec that contradicts its own evidence is worse than no spec. | CONFIRMED | `PLAYBACK_UI_SPEC.md` §5 rewritten to "top = status-bar inset + 4 dp", with the measurement quoted; the prototype moved from `top:64px` to `top:6px` and now hides the overflow button exactly as MX does. |
| A-02 | medium | **D-09** asserted that MX draws the volume HUD on the left and brightness on the right — but neither HUD was ever made visible. The two views exist in the hierarchy with those names; the *mapping to gestures* was never observed. | CONFIRMED | Claim demoted to "the mapping is unknown"; SK's rule (HUD on the touched side) kept as an explicit design choice; observation report §9 step 1–2 records what settles it. |
| A-03 | medium | The prototype was missing two things its own spec requires: the drawer's footer rows (`Playback settings`, `About`) and the landscape `aspect` / `orientation` chips. | CONFIRMED | Both implemented; `check.js` grew two checks (footer rows, landscape chips). Superseded by `FINAL_RESEARCH_AUDIT.md`, where the harness reaches **41/41**. |
| A-04 | medium | The transport row was specified as "six equal slots edge-to-edge", which at 411 dp yields 68.5 dp per slot, not the measured 56.8 dp. The measured frame has the lock **pinned to the left edge** and the five transport slots in a centred 280 dp group (play centre at 205.5 dp). | CONFIRMED | Spec and design system rewritten; prototype geometry changed; two new tests (`G-09`, `G-10`) pin it. The prototype check now measures a real 56 dp slot. |
| A-05 | low | SK's play button is no longer larger than its neighbours (4.1 used 64/72 dp), which could look like a regression to an SK user. | ACCEPTED AS DESIGNED | The measured MX band keeps every slot equal; the accent-filled circle supplies the emphasis. Recorded in `DESIGN_SYSTEM.md` §4 and pinned by `G-10`. |
| A-06 | low | MX's double-tap window (ms) and its long-press release semantics could not be measured; SK keeps its own (280 ms, release does not toggle). | OPEN | Device checklist step 4. Until then the parity matrix marks both as `HD`, not "matches MX". |
| A-07 | medium | Proposal: move SK's HUDs to MX's measured view slots (volume left, brightness right) for maximum sameness. | REJECTED | The evidence does not say which gesture each slot belongs to (see A-02), and a HUD on the far side of the screen is strictly worse ergonomics. D-09 stands. |

## 2. Review B findings

| id | sev | finding | class | resolution |
|---|---|---|---|---|
| B-01 | high | `TEST_MATRIX.md` listed per-suite case counts (24, 8, 16, …) that were **estimates**, not counted — the kind of plausible number that poisons a baseline. | CONFIRMED | Recounted on this tree with `grep -c @Test`: **335 cases in 25 files** (+9 instrumentation). Table replaced with the real per-file numbers; the roadmap's "426" (a count from the *monetization* branch) corrected to 335. |
| B-02 | high | The roadmap described the `PlayerScreen.kt` extraction with line-number ranges (`~1990–2060`, …) in a 4,731-line file. Any such range is stale before the next commit and invites blind edits. | CONFIRMED | Replaced with content anchors ("the composable that renders `TransportSlot` values", "the `pointerInput` block that calls `GesturePolicy.classify`") plus an instruction to relocate by `grep -n` and record the function names in the commit. |
| B-03 | high | The prototype's "no uncaught page errors" check read `window.__errs`, but nothing in the page ever created or filled it — a green check that **could never fail**. | CONFIRMED | `check.js` now installs a collector with `Page.addScriptToEvaluateOnNewDocument` *before* navigating. Proved it can fail: a page with one deliberate top-level throw reports `["Uncaught Error: deliberate-top-level"]`. |
| B-04 | medium | `DESIGN_SYSTEM.md` said "every control ≥ 48 dp **and** ≥ 46 dp" — contradictory, and the 46 dp came from MX's own sub-guidance measurement. | CONFIRMED | Rewritten: 48 × 48 dp touch box, 46 dp visual height, boxes extend 1 dp above/below the band. |
| B-05 | medium | Three parity-matrix claims were unverified: "SK has no shuffle toggle", "MX has 11 numeric ratios", "SK has no rename". | CONFIRMED | Verified by `grep` and by recounting the capture: shuffle **exists** in `playback/PlaybackQueueManager.kt` with **no UI entry point** (row changed to PI with that wording); the aspect list is `Default` + **10** numeric rows; `rename` genuinely appears nowhere in `app/src/main/java`. |
| B-06 | low | The observation report described the container's playback rate as "measured by comparing the clock to wall time" — no clock text was ever compared to wall time; the rate was inferred from seek-bar thumb deltas. | CONFIRMED | Reworded as an estimate, with the warning that no timing gate may use it. |
| B-07 | low | `harness/measure.py` hard-codes density 2.625 px/dp instead of reading `wm density` at capture time. Correct for this device, wrong if the evidence set is ever extended. | OPEN | Recorded here; the script's header already states the density and device. Fix when a second device is added. |
| B-08 | low | Proposal: copy the MX screenshots into `docs/4.2/` so each spec section sits next to its reference image. | REJECTED | The mission requires evidence and documents to be stored separately, and shipping a competitor's UI inside the product docs invites both licensing questions and accidental asset reuse. `INDEX.md` links every claim to a file instead. |
| B-09 | medium | The prototype's `Aspect ratio` rows are rendered with a CSS `transform: scale`, which is *not* an aspect-ratio implementation. Presenting that as "aspect ratio works" would be a false claim. | CONFIRMED | The prototype's own panel now says **"Aspect ratio is mocked with a CSS scale, not a real surface resize"**, and `IMPLEMENTATION_ROADMAP.md` P-2 names the real mechanism (`AspectRatioFrameLayout` resize modes + a `ContentScale` wrapper behind the existing `AspectMode` seam). |

## 3. Where the two reviews disagreed

| topic | Review A | Review B | decision |
|---|---|---|---|
| keep SK's 90 s seek window as a *setting* | "just match MX at 60 s, one number" | "a change of feel for existing SK users needs an escape hatch" | both accepted: **default 60 s** (parity) with a 30/60/90 s setting (B's concern), test `G-14` |
| the drawer width on small screens | "196 dp is measured, keep it everywhere" | "on a 320 dp phone the drawer leaves 124 dp of video, which is unusable" | A's number stays the default; the spec adds a rule: **below 360 dp the drawer becomes `width − 56 dp`**, and the prototype is unaffected (411 dp) |
| evidence in the docs | "images next to the claims" | "never ship MX pixels in the product tree" | B, see B-08 |

## 4. Regression risk of this phase

**Zero by construction.** The only files added are `docs/4.2/`, `prototype/4.2/` and
`research/4.2-evidence/`. `git diff --stat develop/4.1...develop/4.2 -- app/` is empty.
The plan in `IMPLEMENTATION_ROADMAP.md` is the first thing that touches production, and
it starts with a behaviour-preserving extraction.

## 5. Open items (all external)

1. Owner approval of `PLAYBACK_UI_SPEC.md` + `DESIGN_SYSTEM.md` before P-1 starts.
2. Device run, steps 1–2: MX's brightness/volume gestures and their HUD sides (A-02).
3. Device run, step 3: pinch zoom and pan on MX (unmeasured here).
4. Device run, step 4: MX double-tap window and long-press release semantics (A-06).
5. Device run, step 5: true sensor landscape (this study used a 1920×1080 logical
   display) and the deck at 731 dp.
6. Device run, step 10: what MX's two `zb_*` buttons actually do (taps did nothing
   measurable here; `zb_right` reported *disabled*).
7. Performance gates in `TEST_MATRIX.md` §6 — all `NOT VERIFIED` until a device runs
   them; no number may be reported as passing before then.
8. B-07: read density from the device instead of hard-coding it, when a second device
   joins the evidence set.

## 6. Checks actually executed for this report

| check | command | result |
|---|---|---|
| prototype behaviour | `node prototype/4.2/check.js` | **30/30 PASS** at this round; **41/41** after the post-audit round (`FINAL_RESEARCH_AUDIT.md`) |
| the error-collector check can fail | deliberate top-level throw in a copy of the page | **collected** `Uncaught Error: deliberate-top-level` |
| no production code changed | `git diff --stat develop/4.1 -- app/` | empty |
| test baseline recounted | `grep -rc @Test app/src/test` | 335 in 25 files |
| baseline actually runs green | `./gradlew testDebugUnitTest` | **BUILD SUCCESSFUL**, 335 tests, 0 failures, 0 skipped (25 suites) |
| parity claims | `grep -rn shuffle|rename app/src/main/java`; `notes/P09-aspect.rows` | 3 corrections applied |
| evidence index integrity | `python3 harness/make_index.py` | 99 captures, 0 missing |
| measurements regenerated from dumps | `python3 harness/measure.py` | table rebuilt from stored hierarchies |

The prototype checks were run **before** the review (20/28) and after the fixes
(30/30); the four failures in the first run were real prototype defects — hidden-screen
geometry measured as 0, a `hideChrome()` that refused to hide while locked, a drawer
section count that disagreed with the spec, and a slot width of 69 dp instead of 56 dp.
They are recorded here rather than quietly fixed.

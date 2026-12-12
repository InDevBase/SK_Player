# SK Player 4.2 — final independent research audit

Branch `develop/4.2` · audit baseline `145297e` · this round adds two independent review
cycles, corrected numbers, a cleaned evidence set, an original-icon prototype and a
working phone link. **No production code changed** (`git diff develop/4.1 -- app/`
is empty) and **4.1 is untouched**.

## 0. What was audited

| area | scope |
|---|---|
| planning documents | all 10 in `docs/4.2/` (1,776 lines), re-read against the evidence |
| committed files | 954 tracked files in the tree at `145297e` |
| evidence | 99 captures + 74 parsed hierarchies + 94 note files |
| prototype | `prototype/4.2/` — now `index.html` + `style.css` + `app.js` + 2 harnesses |
| reference accuracy | 5 re-measurements on a re-started MX Player 3.7.1 device |
| repository | size, duplicates, generated files, dependencies, originality |

Re-verification device: the same Android 11 arm64 `redroid` container was restarted from
its data volume (MX 3.7.1 still installed, fixtures intact) and the three load-bearing
measurements were run again — this time with the raw device output committed under
`research/4.2-evidence/notes/verify-*.txt`.

## 1. Cycle 1 — evidence and claim integrity

Lens: *can any number in these documents be wrong, unsupported or stale?*

| id | finding | class | correction |
|---|---|---|---|
| **C-01** | The auto-hide window was published as **1.9–2.15 s**, but the re-run produced hides at **1.35–1.65 s** and **2.09–2.16 s**. The true spread is **1.35–2.16 s over 5 runs**; a touch restarts the timer (one run never hid because the tap loop kept resetting it). | CONFIRMED | Numbers corrected in `MX_PLAYER_OBSERVATION_REPORT.md`, `DESIGN_SYSTEM.md`, `FEATURE_PARITY_MATRIX.md`, `TEST_MATRIX.md`, `MASTER_PLAN.md`, `IMPLEMENTATION_ROADMAP.md`; raw runs committed as `notes/verify-autohide.txt`. |
| **C-02** | The seek mapping was stated from a transcript only. Re-run: 900 px → **00:06→00:54** on a 20:00 clip and **00:05→00:55** on a 01:30 clip (reverse drags −49 s / −50 s). The 60 s-per-width claim holds, and now has a file. | CONFIRMED (claim verified) | `notes/verify-seek.txt` committed; comparison doc cites it. |
| **C-03** | Two captures (`50-speed`, `51-aspect`) were taken **while the launcher was in front** — the note metadata says so — yet `INDEX.md` claimed they showed the speed sheet and the aspect list. That is exactly the "invented observation" the mission forbids. | CONFIRMED | Both deleted, both listed in `INDEX.md` §"Removed by the audit round". |
| **C-04** | Four capture pairs were **byte-identical under different names** (`Lib04`≡`Lib02`, `Lib05`≡`Lib03-grid`, `Lib03-grid-2`≡`Lib06`, `90-state`≡`91-after-reset`), so two of them proved nothing about their label. | CONFIRMED | The redundant copy deleted in each pair; duplicate count now **0** (`harness/audit_evidence.py`). |
| **C-05** | Three "failed attempt" captures (`Lib09`, `Lib10`, `Lib14`) showed the plain folder list and were never used; they inflated the set and muddied "99 captures". | CONFIRMED | Deleted; `INDEX.md` records what each was meant to show and which capture supersedes it. |
| **C-06** | The evidence set had **no stored artefact** for the auto-hide and gesture numbers (they lived only in the session transcript). | CONFIRMED | `harness/verify_reference.sh` now writes `notes/verify-{device,autohide,seek,vertical-gestures}.txt`; four fresh reference frames `R01…R04` were captured. |
| **C-07** | `research/4.2-evidence` shipped 23 MB with no size statement and no way to tell a duplicate from a distinct state. | CONFIRMED | 94 captures now, 22 MB, `AUDIT.json` records duplicates/size/class, `INDEX.md` lists removals with a `git show` recovery command. |
| **C-08** | The parity matrix cited three unverified SK facts (shuffle missing, 11 numeric ratios, rename missing). | CONFIRMED (earlier round) | Re-verified by `grep` this round: shuffle exists in the engine with **no UI**, ratios are `Default + 10`, `rename` does not exist anywhere. |
| **C-09** | `harness/measure.py` hard-codes density 2.625 px/dp. | OPEN | Correct for this device and stated in the file; fix when a second device joins the evidence set. |

Cycle-1 mechanical gate (`harness/audit_claims.py`, committed):

```
docs capture references: 46, missing files: none
external URLs in prototype: none
MX identifiers in app/src or prototype: none
stray PNGs under docs/ outside screenshots/: none
CYCLE A: PASS
```

and `harness/audit_evidence.py`:

```
duplicates: []        tree_mismatch: []        measurements reproducible: True
screens: 94 · dumpsys: 75 · tree files: 329
```

## 2. Cycle 2 — interaction, familiarity and product accuracy

Lens: *would an MX user's hand find the same thing, and does the prototype tell the truth?*

| id | finding | class | correction |
|---|---|---|---|
| **D-01** | The prototype's controls were **emoji glyphs** (🔒 ⏮ ⏸ …), which render differently on every Android version and are not the "own 24 dp icon set" the design system promises. | CONFIRMED | Replaced with **15 original inline SVG paths** in a page-local sprite; 16 `<use>` references; a check forbids emoji in control labels. |
| **D-02** | The prototype's drawer rows for zoom, orientation, sleep timer, equalizer, AV sync, subtitle style/timing, share/rename/delete ended in a **toast** — a dead end that hides what the row is for. | CONFIRMED | Every such row now opens a sheet headed **"Specified content — the prototype shows the structure, not a working control"**, listing the specified options. No row pretends to work. |
| **D-03** | The spec (D-05) requires an MX-familiar resume prompt; the prototype silently jumped to 0:07. | CONFIRMED | Implemented: *Resume from m:ss?* with `Resume` / `Start over` / `Don't ask again`; asserted by a new check. |
| **D-04** | Spec §2.9 requires a second pointer to cancel a drag and commit nothing; the prototype let the second pointer overwrite the first. | CONFIRMED | Implemented + check: "second pointer cancels the drag without committing". |
| **D-05** | The drawer's landscape chips never appeared when the jump button was used (a resize-order bug: `applyFrameWidth` ran before the frame width applied). | CONFIRMED | Width is read from the frame's own style, the jump handler re-runs the layout, and the check is stable over 3 consecutive runs. |
| **D-06** | The prototype's `openAspect()` fakes aspect ratios with a CSS `scale()`. Fine as a demonstration, dishonest as a claim. | CONFIRMED | Disclosed inside the prototype panel and in `MX_VS_SK_COMPARISON.md`; the roadmap names the real mechanism. |
| **D-07** | The published copy could not run at all on the first host attempt: FreePi Sites **strips inline `<script>`** and serves sibling assets only with `?_fpf=1`. | CONFIRMED | Prototype split into `index.html` + `style.css` + `app.js`; `publish_sync.sh` rewrites the references for that host. |
| **D-08** | On a 390 px phone viewport the 411 dp frame did not fit, so the link was unusable on the device it targets. | CONFIRMED | `fitToViewport()` scales the frame only at ≤ 900 px, keeping the measured CSS geometry 1:1 on desktop; a check asserts a 73 % drag still seeks 43.8 s when scaled. |
| **D-09** | The prototype has **no** queue reordering, video-zoom control, error card, up-next row or PiP — the spec describes all five. | OPEN (prototype scope) | Listed in §4 as known gaps; the facade sheets state the specified content. |
| **D-10** | MX's portrait transport row orders `prev / play / next / ←seek / seek→` and **overlaps two slots by 5 px**; SK centres the trio instead. | ACCEPTED AS DESIGNED | Recorded as D-01; the audit confirms it is a deliberate, documented difference, not an accident. |

Prototype gate: **41/41 checks pass** (`node prototype/4.2/check.js`), stable over three
consecutive runs, including phone-viewport scaling.

## 3. Repository size and hygiene

| item | finding | action |
|---|---|---|
| tracked tree | **53 MB**, of which **27 MB is two `.aab` release bundles** in `artifacts/4.1/` | **left in place and flagged**: they are 4.1 release artefacts, and deleting another release's deliverables is the owner's call, not this audit's. Recommended fix (owner): `git rm --cached` both, add `artifacts/**/*.aab` to `.gitignore`, keep the bundles on the release page. |
| research evidence | 23 MB → **22 MB**; 99 → **94** captures after removing 5 duplicates and 4 invalid/duplicate captures | done |
| generated files | no `build/`, `.gradle/` or APK is tracked; `verification/*.log` are 4.0 build logs kept as audit trail | kept |
| dependencies | **zero** new dependencies this round; `app/build.gradle.kts` untouched since 4.1 | verified |
| duplicate evidence | 5 identical pairs at baseline → **0** | done |
| commits | one commit per logical change, evidence and docs separated | done |

## 4. Remaining gaps (honest list)

**Research gaps (need a real phone — device checklist in the observation report §9):**
1. MX's brightness/volume gestures and their HUD sides.
2. Pinch zoom and pan.
3. Double-tap window and long-press release semantics.
4. True sensor landscape (this study used a 1920×1080 logical display).
5. What MX's two `zb_*` buttons actually do (no measurable effect here; `zb_right`
   reports *disabled*).
6. TalkBack reading of MX's transport row (two unlabelled buttons were observed in the
   accessibility tree but never heard through a screen reader).

**Prototype gaps (deliberate, disclosed in-product):**
1. No queue reordering (drag handles are specified).
2. Video zoom / orientation sheets are spec facades, not controls.
3. No error card, no up-next row, no PiP entry.
4. Aspect ratio is a CSS scale, not a surface resize.
5. Equalizer / AV sync / subtitle style show specified content only.

**Tooling gaps:**
1. `look_at_image` still returns HTTP 403 here, so no screenshot was judged by eye;
   everything visual is verified structurally (dimensions, band means, accent pixels).
2. The FreePi Sites host rejected the build twice ("hosting provider failed") and, when
   it did accept it, executes no page JavaScript — see §6.

## 5. Corrections applied in this round (summary)

| # | file(s) | change |
|---|---|---|
| 1 | 6 documents | auto-hide range 1.9–2.15 s → **1.35–2.16 s over 5 runs**, with the "timer resets on touch" caveat |
| 2 | `research/4.2-evidence/` | 9 files deleted (5 duplicates, 2 launcher captures, 3 non-informative attempts) + companions |
| 3 | `research/4.2-evidence/INDEX.md` | regenerated; new §"Removed by the audit round" with recovery command |
| 4 | `research/4.2-evidence/MEASUREMENTS.md` | regenerated from the tree (reproducible, verified) |
| 5 | `notes/verify-*.txt`, `screens/R01…R04` | new raw evidence for auto-hide, seek mapping, vertical gestures, reference frames |
| 6 | `harness/audit_evidence.py`, `harness/audit_claims.py`, `harness/verify_reference.sh` | new audit tooling (all committed) |
| 7 | `prototype/4.2/` | JS/CSS split, 15 original SVG icons, resume prompt, pointer-cancel, spec-facade sheets, mobile fit |
| 8 | `prototype/4.2/check.js` | 30 → **41** behavioural checks |
| 9 | `docs/4.2/MX_VS_SK_COMPARISON.md` | new: measured MX vs SK tables + screenshot index |
| 10 | `docs/4.2/screenshots/` | 4 new prototype PNGs at 2× (portrait, drawer, library, landscape) |
| 11 | `prototype/4.2/README.md`, `publish_sync.sh` | how to run, how the hosted copy differs |
| 12 | this document | the audit record |

## 6. Prototype launch instructions

**Primary — works on the owner's Android phone, HTTPS, no install:**

### https://homes-weighted-initiatives-two.trycloudflare.com

* Served from this machine through a Cloudflare quick tunnel (`cloudflared`) in front of
  a local static server; TLS is Cloudflare's, verified (`ssl_verify_result = 0`).
* Open it on the phone, rotate, and drive it with a thumb: tap toggles the chrome, a
  horizontal drag seeks 60 s per screen width, the left third brightens, the right third
  changes volume, a hold gives 2×, the lock freezes the chrome.
* The comparison page is `/compare.html` on the same host.
* **Lifetime:** the tunnel lives as long as this machine and that process. If the link
  is down, the same pages are in the repository (below) — nothing is lost.

**Secondary — FreePi Sites (static only):** `https://sk-player-42-prototype.sandboxes.club`
serves the page shell but that host executes none of the page's JavaScript (inline
scripts are stripped, sibling assets are only served with `?_fpf=1`), so the prototype
does not run there. It is listed for completeness, not as a working demo. Two publish
attempts also failed with a provider error.

**Local — always works:**
```bash
cd /home/ubuntu/SK-4.2/prototype/4.2
python3 -m http.server 8080           # then open http://<phone>:8080  (same wifi)
# or copy index.html + style.css + app.js to the phone and open index.html
node check.js                          # 41 behavioural checks
node shots.js                          # regenerate docs/4.2/screenshots/*.png
```

## 7. Verification actually executed for this audit

| check | command | result |
|---|---|---|
| evidence integrity | `python3 harness/audit_evidence.py` | duplicates 0, tree mismatch 0, measurements reproducible |
| claim integrity | `python3 harness/audit_claims.py` | **CYCLE A: PASS** |
| prototype behaviour | `node prototype/4.2/check.js` | **41/41**, three consecutive runs |
| prototype on a phone viewport | `check.js` block at 390×844 | frame scaled to 348 px, drag still 43.8 s |
| live link | CDP against the tunnel URL at 390×844 | 4 folders, 16 icons, 6 transport slots, player opens |
| comparison page | CDP against `/compare.html` | 3 tables, 4 images at 480×1041 / 760×427 |
| reference re-measurement | `harness/verify_reference.sh` | auto-hide, seek, vertical gestures recorded |
| baseline tests | `./gradlew testDebugUnitTest` | 335 tests, 0 failures, 0 skipped |
| no production change | `git diff --stat develop/4.1 -- app/` | empty |

## 8. Decision and next step

The research is now evidence-backed end to end, the prototype is original, honest about
what it does not do, and reachable from a phone. The plan in
`IMPLEMENTATION_ROADMAP.md` is unchanged by this audit except for the corrected
auto-hide number.

**Waiting on the owner:** approve `PLAYBACK_UI_SPEC.md` + `DESIGN_SYSTEM.md` +
`MX_VS_SK_COMPARISON.md` after using the prototype, and decide the two open product
questions (D-01 transport order, D-09 HUD side). Production implementation (phase P-1)
does not start before that.

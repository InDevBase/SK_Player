# Skill usage report — SK Player 4.2 landscape round

Mandatory discovery first: this session has **18 installed skills** under
`~/.npm/_npx/6a22fa5b6b8c03fb/node_modules/free-pi-cli/skills/` and one gated skill
(`skills-gated/create-video`), plus two MCP servers (`mcp__rea`, `mcp__stitch`).
Every entry below was opened and read before use; nothing is listed that was not read.

## 1. Installed inventory (verified, not assumed)

`3d-cad`, `browser`, `cad-dxf`, `cad-gltf`, `cad-print-mesh`, `cad-step`, `data-models`,
`documents-pdf`, `freepi-security-audit`, `freepi-sites`, `knowledge-work`, `long-jobs`,
`presentations`, `spreadsheets-finance`, `ux-flow`, `ux-paths`, `ux-visual`, `ux-walker`,
plus gated `create-video`. MCP: `mcp__rea` (reverse-engineering toolset), `mcp__stitch`
(Google Stitch design projects, OAuth).

## 2. Skills actually used this round

| skill | instruction source | phase | task performed | findings | resulting improvement |
|---|---|---|---|---|---|
| **ux-visual** | `skills/ux-visual/SKILL.md` (251 lines, read in full) | design review | Applied its structure to a native surface: inventory → per-surface capture + measurement → findings with evidence → three proposals per cluster → score → implement → verify with fresh captures. Browser/DOM steps were replaced by `uiautomator` bounds + pixel probes; `look_at_image` returns HTTP 403 in this environment, so no item is graded on look alone | Drawer repeated “Select subtitle” in landscape where the toolbar already offers it (redundancy); subtitle box ended 21 px above the reference line; drawer anchored 42 px high with a 21 px right margin | Landscape drawer is now six rows, 63–819 px, 10 px from the right edge; subtitle box ends at 723 px with a 36 dp side inset |
| **ux-flow** | `skills/ux-flow/SKILL.md` (200 lines) | redundancy critique | Critiqued the landscape journeys for duplicated paths and repeated information, and counted friction steps (chrome → drawer → submenu → dialog) | Confirmed the duplicated “Select subtitle” entry: two paths to the same dialog, and the drawer grew past the six rows the reference uses | Redundant row removed in landscape (kept in portrait, where no toolbar shortcut exists) |
| **ux-paths** | `skills/ux-paths/SKILL.md` (196 lines) | test design | Derived the journey/state catalog that the capture and touch suites walk (13 landscape states + 12 touch tests + portrait sanity), each asserted through the debug state channel rather than pixels | Two journeys were previously untested: Back → library → reopen, and the opt-in seek pair | Added `reentry-play-toggle` and `seek-pair-visible` tests; both now pass |
| **long-jobs** | `skills/long-jobs/SKILL.md` (14 lines) | build/test | Ran Gradle builds, the 335-test suite and `adb` capture sessions in the background with logs and PID files, waiting once with a timeout marker | The skill’s warning about `pkill -f` matched a real failure: a pattern that appeared in my own shell killed the command (exit 143) | Switched to explicit PIDs/`pgrep -f "[c]loudflared"` style patterns; no build or capture was lost afterwards |
| **knowledge-work** | `skills/knowledge-work/SKILL.md` (28 lines) | handoff | Bound each deliverable to an exact path/format and verified the saved artefact rather than the intent: PDFs parsed for page count, image count, filters and EOF; release assets downloaded and hashed | — | `EVIDENCE_MANIFEST.md` records file, commit, URL, size, SHA-256, capture environment and verification status for every deliverable |

## 3. Relevant capabilities that are **not available** as skills (reported, not fabricated)

| requested capability | status | what was done instead |
|---|---|---|
| Mobile App Builder | not installed | Built and drove the native prototype directly with Gradle, adb and the debug bridge |
| Mobile UI Design | not installed | Used `ux-visual` procedure plus the measured MX hierarchy as the design authority |
| Wireframe Design | not installed | ASCII wireframes inside `FINAL_DESIGN_REVIEW.md` for the two changed clusters |
| Frontend Design | not applicable | No web deliverable is the product surface; HTML pages are reports only |
| Android Development | not installed | Same Kotlin/Compose/Media3 stack as `app/`, built with the project’s own toolchain |
| Media Player Development | not installed | Media3 1.4.1 (identical to production), verified through `dumpsys`, logcat and state probes |
| Interaction Design | not installed | Covered by `ux-flow`/`ux-visual` interaction passes and the touch suite |
| Accessibility | not installed | Manual checks only: 48 dp targets, content descriptions on all six transport controls, a11y bounds asserted in the audit. No TalkBack run — no physical device |
| Visual Testing | partial | Structural and pixel-statistical checks only; the vision tool answers HTTP 403, so nothing was graded by eye |
| Performance Optimization | not installed | No profiling performed; the round is layout/behaviour only |
| Code Review | not installed | Independent review passes recorded in `FINAL_VERIFICATION_REPORT.md` (self-review, not a separate reviewer) |

## 4. MCP servers

| server | used? | reason |
|---|---|---|
| `mcp__rea` (reverse engineering) | **no** | The MX evidence came from runtime inspection only (`dumpsys activity top`, `uiautomator dump`, `screencap`). The project policy forbids decompiling or extracting MX Player code, resources or assets, and the runtime hierarchy was sufficient |
| `mcp__stitch` | **no** | Requires an interactive Google sign-in that this session cannot complete; reported as unavailable rather than assumed |

## 5. What the skills changed, in one line each

- `ux-flow` + `ux-visual` → removed a duplicated landscape drawer row and re-anchored the panel and subtitle to the measured reference.
- `ux-paths` → two previously untested journeys now have passing regression tests.
- `long-jobs` → no lost builds after the `pkill` incident; every long job has a log.
- `knowledge-work` → every deliverable is bound to a path, hash and verification status instead of a promise.

---

# Round 2 usage — audit corrections (release `v4.2.0-preview.2`)

All five configured skills were used again, this time to implement and verify the audit's
corrections rather than to find them.

| skill | task in this round | finding it produced | improvement shipped |
|---|---|---|---|
| `sk-android-player-audit` | measured the toolbar hierarchy after the width change; captured `land/sk4` (19 landscape states) and the portrait set | the first width fix (48 dp overflow overlapping the audio slot) left the audio action at 40 dp of usable width | reverted to a no-overlap layout: all five targets 48 × 48 dp, cluster moved 8 dp left (recorded as D-2′) |
| `sk-touch-and-gesture-review` | re-ran the 12-case suite on the new build; added overflow/seek-pair coverage that existed already | nothing new broken by the layout change | 12/12 PASS retained |
| `sk-media3-playback-review` | confirmed the decoder identity through the running player, not the label | the dialog said “HW decoder (Media3) — active” while the runtime used `OMX.google.h264.decoder` | decoder dialog/settings now show the live component name and its hardware/software kind, read from ExoPlayer's codec selector |
| `sk-visual-performance-check` | repeated the 12 s interaction burst and the idle measurement on both builds | position was published twice (snapshotFlow + ticker) and the ticker ran with the chrome hidden | duplicate collector removed, ticker gated on visible chrome: janky frames 57.1 % → 29.1 %, p50 77 → 48 ms |
| `frontend-design` | judged the dialog typography and the scrim set against its “type scale follows role” and “motion answers an action” rules | dialog labels at 12 sp were the smallest step in the densest list; panel alphas were literals in five places | dialog labels 12 → 14 sp, titles 16 → 18 sp; all scrims/alphas moved into `Tokens` and covered by a unit test |

The four project skills also gained two new pure-function modules they can lean on in future
rounds: `ToolbarMath.kt` and `PlayerMath.kt`, both covered by `AuditRegressionTest.kt`
(13 JVM tests, 0 failures).

## Round 3 — feature round (PiP, Sound Boost, menus)

Skills actually applied this round (and the change each one produced):

| skill | where it changed the work |
|---|---|
| `sk-android-player-audit` | its evidence-first rule turned "boost works" into `readBack=4.0`; the audit checklist also forced the `session=0` defect into the open instead of shipping a slider with no effect |
| `sk-media3-playback-review` | the Media3 checklist is what showed `onAudioSessionIdChanged` alone is enough only *after* the listener exists; led to attaching on `STATE_READY` and after `prepare()`, and to using `setAudioAttributes(..., handleAudioFocus = true)` |
| `sk-touch-and-gesture-review` | kept the 48 dp floors intact while the toolbar gained a PiP entry path; hit tests re-run (12/12) |
| `sk-visual-performance-check` | no new frame-pacing regression: chrome stand-down in PiP uses the existing alpha animation instead of a new timer; the audit was re-run after the build |
| `ux-flow` | the flow questions "what does the owner press to find Sound Boost?" produced the **Drawer → Audio → Sound Boost** placement and the drawer screenshot as evidence |
| `ux-paths` | produced the journey list that the video walkthrough follows (chrome → drawer → boost → equalizer → subtitle style → video info → PiP) |
| `frontend-design` | restraint on the new dialogs: one column, one primary control each, no decorative chrome inside a player menu |
| `ux-visual` | not re-run in full this round (no layout change to the audited surfaces); the numeric audit scripts (`apk_audit.py` portrait 29/29, landscape 14/14) covered the checks it would have made |

Skills mentioned but **not** used this round, with the reason:

| skill | reason |
|---|---|
| `ux-walker` | needs a story catalog run in a real browser; this round changed Android UI, not the web prototype |
| `documents-pdf`, `presentations`, `spreadsheets-finance` | no document/deck/workbook deliverable in this round |
| `data-models` | no analysis deliverable |

Evidence that the skills were applied, not just named: the defect list in
`AUTONOMOUS_WORK_PROGRESS.md` maps one-to-one onto the checklist items above, and every row cites a
file or a captured value.

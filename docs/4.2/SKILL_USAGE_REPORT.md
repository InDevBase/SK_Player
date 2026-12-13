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

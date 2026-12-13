# Design skills setup — discovery, licensing, installation, verification

Round: `develop/4.2`, after `c6fe914`. No application code was changed in this round
(`git status -- playerdemo` = 0 files, `git diff develop/4.1 -- app/` = 0 files).

## 1. Where skills live in this agent

Read from the installed Pi documentation (`docs/skills.md`) and confirmed in the loader source
(`dist/core/skills.js`, `loadSkills`):

| scope | path | notes |
|---|---|---|
| user | `~/.free-pi/agent/skills/<name>/SKILL.md` | `agentDir/skills`, loaded with `includeDefaults` |
| project | `<repo>/.pi/skills/<name>/SKILL.md` | `cwd/.pi/skills`, loaded from the project root |
| spec locations | `~/.agents/skills`, `.agents/skills` | also supported (Agent Skills specification) |

A skill is a directory with `SKILL.md` (YAML frontmatter + instructions). Scripts and assets may
sit beside it and are only run if the instructions say so.

## 2. Discovery

| requested capability | third-party skill found? | source checked |
|---|---|---|
| Mobile App Builder | **no** | Anthropic skills catalogue (`github.com/anthropics/skills`) has no mobile-building skill |
| Mobile UI/UX Design | partial — general design guidance only | `frontend-design` (principles transfer, platform-specific patterns absent) |
| Wireframe Design | **no** | not in the catalogue; wireframes were produced as ASCII in the design review |
| Frontend Design | **yes** | `frontend-design` |
| Native Android Development | **no** | no Android/Compose skill exists in the catalogue |
| Media3 Playback Development | **no** | no ExoPlayer/Media3 skill exists |
| Interaction and Gesture Design | **no** | covered by project skill authored below |
| Accessibility | **no** | no accessibility skill; covered by project skill + WCAG checks |
| Visual Design Audit | partial | `frontend-design` (aesthetic direction) + project visual/perf skill |
| Performance Optimization | **no** | covered by project skill (frame stats procedure) |

Searched sources: the installed free-pi skill set (18 skills + 1 gated), the Agent Skills
specification, and the official Anthropic catalogue. Nothing was installed from an
unidentified package.

## 3. Security and licence review of what was installed

### `frontend-design` (third party)

- Origin: `https://github.com/anthropics/skills` → `skills/frontend-design/` (cloned to `/tmp`,
  inspected before copying).
- Contents: **two files only** — `SKILL.md` (9.4 kB) and `LICENSE.txt`. No scripts, no
  binaries, no network calls, no install hooks.
- Licence: **Apache License 2.0**, bundled in the skill folder.
- Repository-level check for install scripts: the only `.sh` files in the repo belong to
  `web-artifacts-builder` (not installed).
- Installed to: `~/.free-pi/agent/skills/frontend-design/`.

### Project skills (authored here, original work)

Four skills encode this project's own verified procedures, using only commands already used in
`research/4.2-evidence/harness`:

| skill | purpose |
|---|---|
| `sk-android-player-audit` | device setup, debug-bridge states, capture/parse procedure, evidence rules |
| `sk-media3-playback-review` | 13-state matrix, decode/track/subtitle/seek/zoom checks with thresholds |
| `sk-touch-and-gesture-review` | press-release tapping, 12-case suite, target sizes, fade timing |
| `sk-visual-performance-check` | contrast methodology, scrim/type/spacing rules, gfxinfo procedure |

Licence field: “Project-internal, original SK Player 4.2 work.” No third-party code, no scripts,
no network access. Installed to `.pi/skills/` (committed with the project, so the procedure
travels with the repo).

Deliberately **not** installed: `canvas-design` (bundles ~20 font binaries, irrelevant to native
audit), `skill-creator` (ships Python scripts; reviewing and running third-party code was not
needed to author four content-only skills), `webapp-testing` and `web-artifacts-builder`
(web-only, include install/bundling scripts).

## 4. Verification that the skills are actually available

Verified with Pi's own loader rather than by assumption:

```js
loadSkills({ cwd: "/home/ubuntu/SK-4.2", agentDir: "/home/ubuntu/.free-pi/agent",
             includeDefaults: true, skillPaths: [] })
```

Result:

| skill | path | state |
|---|---|---|
| `frontend-design` | `~/.free-pi/agent/skills/frontend-design/SKILL.md` | loaded |
| `sk-android-player-audit` | `.pi/skills/sk-android-player-audit/SKILL.md` | loaded |
| `sk-media3-playback-review` | `.pi/skills/sk-media3-playback-review/SKILL.md` | loaded |
| `sk-touch-and-gesture-review` | `.pi/skills/sk-touch-and-gesture-review/SKILL.md` | loaded |
| `sk-visual-performance-check` | `.pi/skills/sk-visual-performance-check/SKILL.md` | loaded |

`loaded 5 skills` with **zero diagnostics**. (The first pass produced three YAML warnings —
colons inside unquoted `description:` values; the descriptions were quoted and the re-run is
clean. Recording that, because “installed” is not the same as “parses”.)

## 5. How each skill was used in this round

| skill | phase | what it produced |
|---|---|---|
| `frontend-design` | audit | typography discipline, motion-meaning test, “structural devices must encode information” — used to judge the toolbar action set and the 220 ms fade rather than proposing restyling |
| `sk-android-player-audit` | capture | the audit3 evidence folder, the state reads (`pad=0.33`, `subtitleLeft=357`), the alignment/type measurement JSON |
| `sk-media3-playback-review` | functional | decode evidence (`OMX.google.h264.decoder`), track lists (English/Tamil + Disable), subtitle anchoring, seek-while-paused |
| `sk-touch-and-gesture-review` | interaction | target-size table from the hierarchy, the 12-case suite result, fade mid-flight numbers |
| `sk-visual-performance-check` | visual + perf | contrast ratios, band/scrim samples, idle vs interaction frame statistics |

Findings, priorities and proposed fixes are in `docs/4.2/PRIORITIZED_IMPROVEMENT_REPORT.md`.

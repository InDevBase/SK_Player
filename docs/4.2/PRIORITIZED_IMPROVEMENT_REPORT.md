# Prioritized improvement report — SK Player 4.2 landscape playback

Audited build: `artifacts/4.2/sk-player-4.2-playback-demo-debug.apk` (commit `c6fe914`, release
`v4.2.0-preview.1`). Branch `develop/4.2`. **No application code was changed in this round.**

Skills used and how they shaped this report: `frontend-design` (third-party, Apache-2.0),
`sk-android-player-audit`, `sk-media3-playback-review`, `sk-touch-and-gesture-review`,
`sk-visual-performance-check` (project skills). Setup, licences and installation checks:
`docs/4.2/DESIGN_SKILLS_SETUP.md`.

Evidence root: `research/4.2-evidence/audit3/` (fresh captures + `visual_audit.json`),
`research/4.2-evidence/land/sk3/` (19 landscape states), `research/4.2-evidence/apk/`
(44 portrait states). Measurements are device values at 420 dpi, 1 dp = 2.625 px.

## Summary

| severity | count | theme |
|---|---|---|
| P0 | 0 | nothing blocks playback or misleads on a task |
| P1 | 2 | one touch target below the 44 dp accessibility floor; interaction-time jank unverified on hardware |
| P2 | 3 | second target below 48 dp; decoder label claims a path the runtime is not using; dialog labels small for a TV-distance read |
| P3 | 3 | toolbar slot arithmetic residual; scrim token duplication; type-scale notes |

Positive results are listed at the end; they are as much part of an audit as the defects.

## P1 — findings

### P1-1 · The overflow button is 43.8 dp wide (below the 44 dp floor)

Evidence: hierarchy measurement of `content-desc="More options"` = **115 × 126 px = 43.8 × 48 dp**
(`research/4.2-evidence/audit3/visual_audit.json`, target list). The reference slot is 105 px
(40 dp) at the far right; SK's row ends at **1805 px instead of 1815**, so the overflow carries
115 px and the audio action 116 px.

Why it matters: WCAG 2.5.5 / Material minimum is 44 dp, Android recommends 48 dp. A 43.8 dp
target is the one control in the player that fails the hard floor.

Proposed fix (not implemented): compute action widths from the row's available width
(`available = overflowLeft - backWidth`, then `action = available / 4`) instead of nominal
`48.dp`, and give the overflow a 48 dp *hit* box while keeping its 40 dp *visual* box. This
also removes the 3.8 dp residual.

### P1-2 · Interaction-time jank is 57 % on the container and must be confirmed on hardware

Evidence (`sk-visual-performance-check` procedure):

| scenario | frames | janky | p50 | p90 |
|---|---|---|---|---|
| scripted burst (chrome ×3, drawer, seek ×3, lock/unlock, ~12 s) | 112 | **64 (57 %)** | 77 ms | 150 ms |
| 10 s idle, chrome hidden, playing | 7 | 1 (14 %) | — | — |
| 10 s idle, paused | 0 | 0 | — | — |

Decoder in use: `OMX.google.h264.decoder` — a **software** component in this container. Idle cost
is healthy (7 frames in 10 s while playing, 0 when paused), so the ticker is not the problem;
the burst is dominated by state-change recompositions under software decode and emulation.

Proposed action: do not tune code on these numbers. Add a device pass with the same script on a
physical phone (hardware decoder) before deciding anything; if jank persists there, profile the
player composition (the 13-state burst is reproducible via `harness/apk_hit_test.sh`).

## P2 — findings

### P2-1 · Audio-track action is 44.2 dp wide

Evidence: 116 × 126 px = 44.2 × 48 dp (same root cause as P1-1). Below the 48 dp guideline but
above the 44 dp floor. Fixed by the same width computation.

### P2-2 · The decoder label claims hardware while the runtime uses software

The dialog row reads “HW decoder (Media3) — active”, while logcat shows
`makeComponentInstance(OMX.google.h264.decoder)` and `[OMX.google.h264.decoder] setting surface
generation`. On a phone this would be a hardware component, so the string is aspirational, not
observed.

Proposed fix: derive the label from `MediaCodecInfo`/`Player.getDecoderName()` at runtime and
show the real component name; keep the “SW decoder” row as unavailable rather than a claim.

### P2-3 · Aspect-ratio and track labels are 24 dp tall in 48 dp rows — small at TV distance

Evidence: 12 aspect rows with 24 dp text nodes in 48 dp rows; the file is 640 × 360 and the label
list is the densest text block in landscape. On a 6-inch phone at 30 cm the 12 sp labels are
legible; at TV distance (2–3 m, casting use) they are not.

Proposed fix: raise dialog row labels from 12 sp to 14 sp and keep 48 dp rows; no layout change.
This follows `frontend-design`'s “type scale follows content role, not the default smallest step”.

## P3 — findings

1. **Toolbar slot arithmetic residual (3.8 dp).** Last two actions measure 4.4 dp narrower than
   nominal; visible only as a 5 px icon shift. Same fix as P1-1.
2. **Two scrim tokens for the same job.** Drawer scrim 0.35 and dialog scrim differ from the band
   scrims (0.20/0.14/0.38 measured from the reference). One `Scrim` token set would prevent drift;
   current values are defensible, so this is tidiness, not a defect.
3. **Type-scale note, method caveat.** Node heights are line boxes (63 px), not cap heights, so
   this audit does **not** infer font size from bounds; sizes are read from source (16 sp title,
   12 sp timestamps, 11–12 sp labels). No violation found, but the measurement method is recorded
   so a future audit does not mistake line boxes for type size.

## What is already good (measured, not assumed)

- **Contrast**: primary `#F7FBFF` on `#0D1A2B` = **16.8:1**, secondary `#9FB3C8` = **8.1:1**,
  accent `#43B5FF` = **7.8:1**, white on video = **20.2:1** — all pass WCAG AAA for body text.
- **Toolbar alignment**: every action sits exactly on y 63–189 px, one band, no drift.
- **Subtitle anchoring**: `pad=0.33`, box bottom **723 px**, the reference line; 36 dp side inset.
- **Drawer**: six rows, 63–819 px, 48 dp pitch, 196 dp wide, 10 px from the right edge.
- **Transport**: lock 24–173 · prev 556–825 · play 825–1094 · next 1094–1363, play centre 959.5 —
  four slots in landscape, no ±10 s pair, matching the reference.
- **Gestures**: 12 / 12 touch tests pass (play toggle, lock, unlock, seek pair hidden and opt-in,
  seek forward, overflow, chrome toggle, back to library, re-entry, portrait sanity).
- **Idle efficiency**: 7 frames in 10 s while playing with chrome hidden, 0 frames when paused.
- **Motion**: one 220 ms chrome fade and one drawer slide, both answering a user action; no
  decorative or looping animation (`frontend-design` “non-user-triggered motion” test).

## Suggested order of work (after approval)

1. P1-1 (+P2-1, P3-1): one arithmetic change in the toolbar row; removes the only sub-44 dp target
   and the 3.8 dp residual together.
2. P2-2: runtime decoder name in the dialog.
3. P2-3: dialog label type step.
4. P1-2: physical-device performance pass before any optimisation.
5. P3-2: consolidate scrim tokens when the design system is next touched.

## Evidence index

| artefact | path |
|---|---|
| measurement JSON (targets, contrast, alignment, bands) | `research/4.2-evidence/audit3/visual_audit.json` |
| fresh audit captures | `research/4.2-evidence/audit3/screens/` (aspect dialog, chrome up) |
| 19 landscape states | `research/4.2-evidence/land/sk3/screens/` + `trees/` |
| touch suite | `research/4.2-evidence/apk/hit-tests.tsv` |
| geometry audit | `research/4.2-evidence/apk/audit-landscape.json`, `audit-portrait.json` |
| MX reference values | `docs/4.2/PLAYBACK_UI_SPEC.md`, `docs/4.2/MX_PLAYBACK_ARCHITECTURE.md` |
| skill setup and verification | `docs/4.2/DESIGN_SKILLS_SETUP.md` |

# SK Player 4.2 — Design concepts (owner approval checkpoint)

Date: 2026-12-22 · Branch `develop/4.2` · Workspace `/home/ubuntu/SK-4.2`
**Hosted preview (HTTPS, mobile-accessible):** https://sk-preview.140-245-240-222.sslip.io/
Landing concept: **B2 · Counterpoint refined** (original B remains selectable for comparison).
Status: **READY FOR OWNER REVIEW — no visual redesign implemented; no application code changed.**
Playback interface preserved (approved chrome untouched). Stable releases and Google Play testing configuration untouched.

## 1. What is here

| Path | Contents |
|---|---|
| `research/RESEARCH_NATIVE_MEDIA_UI.md` | Native Android media player UI/UX research, accessibility/performance constraints, rejected anti-patterns. |
| `PHASE2_FIX_AND_REGRESSION_REVIEW.md` | Review of fixes in `1c497ae`, disposition of audit findings F1–F12, open regression-harness items. |
| `concepts/CONCEPT_A_MERIDIAN.md` | Concept A — cinematic midnight / daybreak light. |
| `concepts/CONCEPT_B_COUNTERPOINT.md` | Concept B (original, kept for comparison) — warm paper / graphite editorial. |
| `concepts/CONCEPT_B2_REFINED.md` | **Concept B2 (recommended)** — media-first refinement: white/blue light, charcoal/cyan dark, real thumbnails, system sans, mini-player. |
| `THUMBNAIL_CREDITS.md` | Sources/licences of the local B2 mock video stills. |
| `concepts/CONCEPT_C_SIGNAL.md` | Concept C — instrument panel / graphite + lime. |
| `components/tokens.json` | Machine-readable palette + scale tokens for all 3 concepts × light/dark. |
| `components/COMPONENTS.md` | Shared component inventory, sizes, states, contrast table, adaptive + Compose mapping notes. |
| `prototypes/index.html` + `css/` + `js/` | Interactive prototype: all 3 concepts × light/dark × phone/tablet × 9 screens, live interactions. |
| `previews/` | 48 rendered PNG previews incl. B2 (phone @2×, tablet @1.5×). |
| `HOSTED_PREVIEW.md` | Hosted HTTPS preview: Caddy site, isolation/security checks, update/revert steps. |
| `tools/generate_previews.sh` | Reproducible local Chromium screenshot generation. |
| `tools/verify_preview.mjs` | CDP interaction + mobile-responsiveness suite (runs against local or live URL). |
| `tools/audit_layout.mjs` / `.sh` | Single-browser 232-state layout overflow audit. |
| `evidence/` | Live verification logs/JSON, hosting evidence, responsive audit log. |

## 2. Open the interactive prototype

Open the hosted preview **https://sk-preview.140-245-240-222.sslip.io/** on phone or desktop, or open `docs/4.2/design/prototypes/index.html` locally (file:// works; no network, no fonts/assets fetched).

Controls in the top lab bar:
- **Concept:** A · Meridian / B · Counterpoint (original) / **B2 · Refined** (default) / C · Signal
- Direct B2 link: https://sk-preview.140-245-240-222.sslip.io/?concept=b2
- **Theme:** Light / Dark
- **Device:** Phone (390×844) / Tablet (1180×820)
- **Screens:** Home, Library, Folder, Search, Selection, Menus, Settings, Components, Playback · approved

Interactions that work:
- Concept/theme/device switching (theme also switchable inside Settings → Appearance).
- Home hero, continue cards, folder tiles, bottom tabs, tablet rail, video rows → navigate screens.
- Folder rows open the folder; Sort/Search stay available inside folders.
- Search field filters live (try `monsoon`, `drone`, `4K`, `signal`); chips set a query; empty + no-results states.
- Selection mode: toggle checkboxes on folders/videos; count updates; All/Clear; selection bar disables at 0.
- Menus: switch **Video options / Sort** tabs; pick a sort key (updates the Library/Folder sort label).
- Settings: Light/Dark, toggles (Resume, Auto-play, Background audio, Gesture HUD, Compact metadata, Show hidden folders → reveals Private row).
- Playback (preserved): tap video to toggle chrome, play/pause, ⋮ opens the 196 px drawer, seek bar is clickable, next/prev cycle titles. Chrome geometry/tokens match `PLAYBACK_UI_SPEC.md`.

URL parameters also drive state for screenshots/deep links:
`?concept=a|b|b2|c&theme=light|dark&device=phone|tablet&screen=home|library|folder|search|selection|menus|settings|components|playback&q=…&menu=video|sort&hidden=1&drawer=1&embed=1`
(`embed=1` hides the lab chrome; `audit=1` prints an in-browser overflow audit element.)

## 3. Verification performed

- **Prototype layout audit:** **356/356 states pass, 0 issues** (`evidence/responsive-audit.log`, `tools/audit_layout.mjs`): 144 baseline states (4 concepts incl. B2 × 2 themes × 2 devices × 9 screens), 72 small-screen states at 320×568, and 140 host-page checks across 320–1440 px viewports (A + B2).
- **Interaction suite:** **70/70 pass against the live HTTPS URL** (`evidence/preview-verification.json` + `.log`, `tools/verify_preview.mjs`): default B2 landing + B2 thumbnail loading/media metadata/mini-player dismiss-restore, concept/theme/device switching incl. original B retained, all screen navigation, folder actions, menu tabs + sort, live search/no-results/chips, selection checkboxes/select-all/clear/disabled toolbar, Settings sections/toggles, Components board, preserved playback controls, mobile 360×640 and 320×568, tablet scale-to-fit, 0 JS errors, 0 external requests.
- **Hosted HTTPS verification:** Let's Encrypt certificate issued for `sk-preview.140-245-240-222.sslip.io`; static-only web root; CSP/HSTS/security headers active; non-public paths return 404; no secret-pattern matches (`evidence/hosting-verification.txt`).
- **Syntax:** all prototype JS/tool files pass `node --check`; CSS has no build step.
- **Rendered previews:** 36 PNGs generated locally with Chromium headless; list below. Visual spot-checks done via local image inspection; minor notes addressed (pluralized counts, AA contrast tuning, mobile host layout).
- **Contrast:** all primary token pairs computed ≥ 4.5:1 across all 6 palettes (`COMPONENTS.md` table).
- **No app code touched:** only `docs/4.2/design/**` added in this pass; release/Play config unchanged.
- **Reuse:** every icon is an original inline SVG path in `js/icons.js`; all art is deterministic CSS gradient tokens; fonts are system/bundled-OS in browser and map to existing Android system fonts (no bundled font, no third-party assets).

## 4. Tooling status for this design pass (no repeated auth investigations)

- **Figma (read-only, Free account):** verified in the previous checkpoint via FreePi → OpenCode → Figma MCP (`whoami`: starter tier, View seat; 60 tools; `20` read calls/month Starter limit; write-to-canvas not supported on Free). No paid credits used. File-level read still needs an owner-supplied Figma design URL; not required for this local design fallback. No further Figma investigation performed in this pass.
- **Stitch:** blocked at authentication. `opencode mcp list` shows the server connected at the tool layer, but the configured header credential is rejected by Stitch with HTTP 401 `API key not valid. Please pass a valid API key.` (verified last checkpoint; config unchanged this pass, so no repeated retry). Official fixes require owner action: create a Stitch API key at `stitch.withgoogle.com` → Settings → API Keys and put it in OpenCode's `X-Goog-Api-Key` header, **or** official Google OAuth via gcloud (`gcloud auth application-default login`, project with `stitch.googleapis.com` enabled + `X-Goog-User-Project`) — gcloud is not installed on this host. Per owner directive, the **local free design workflow** was used immediately instead of waiting.

## 5. The concepts at a glance

| | A · Meridian | B · Counterpoint | **B2 · Counterpoint refined** | C · Signal |
|---|---|---|---|---|
| Mood | Cinematic midnight → daybreak | Warm paper / graphite editorial | **Native Android video player; white/blue light + charcoal/cyan dark** | Instrument panel, data-literate |
| Primary theme | Dark | Light | System default + light/dark toggle | Dark |
| Accent | Cyan `#43B5FF` + amber | Teal `#0E6B63` + copper | Brand blue `#1768F5` / brand cyan `#43B5FF` (single accent) | Lime `#C7F000` (dark) / olive `#44670A` (light) |
| Type voice | System sans, tight display | Built-in serif display + sans body + mono counts | System sans only; compact titles, no editorial serif | Mono labels/numbers + sans copy |
| Home | Billboard hero + continue rail + folder grid | Masthead + bento + shelves + numbered ledger | Continue rail + compact folder grid + media rows + mini-player | Stat strip + now card + quick tiles + two-column |
| Library | Rounded mosaic cards / two-pane tablet | Numbered ruled ledger / two-pane tablet | Compact photo-cover folder list + media rows / two-pane tablet | Dense mono rows / two-pane tablet |
| Identity fit | Closest to current SK dark identity — lowest risk | Most distinctive; strong catalogue feel | **Owner-selected structure refined to read instantly as a video player; lowest UI risk** | Best for large libraries / power users |
| Main risk | Least differentiated in light mode | Feels like a file manager/catalogue (owner feedback) | Needs real MediaStore thumbnails + mini-player binding during implementation (scoped) | Lime polarising; density needs dynamic-type care |
| Screens covered | Home, Library, Folder, Search, Selection, Menus, Settings, Components, Playback | same | same (realistic thumbnails, media metadata, play actions, mini-player) | same |
| Playback | Preserved approved interface — unchanged in all | same | Preserved approved chrome/tokens; real still behind it | same |

## 6. Preview manifest (48 PNGs in `previews/`)

Per concept (`a`, `b`, `b2`, `c`):
- `{c}-home-phone-light.png`, `{c}-home-phone-dark.png`
- `{c}-library-phone-light.png`, `{c}-folder-phone-dark.png`
- `{c}-search-phone-light.png` (query `signal`), `{c}-selection-phone-dark.png`
- `{c}-menus-phone-light.png` (Sort tab), `{c}-settings-phone-dark.png` (hidden folder visible)
- `{c}-home-tablet-light.png`, `{c}-library-tablet-dark.png`, `{c}-components-phone-light.png`

Shared (approved playback, not redesigned):
- `playback-approved-phone.png`, `playback-approved-phone-drawer.png`, `playback-approved-tablet.png`, `b2-playback-phone-dark.png`

## 7. Findings addressed in the concepts (for implementation after approval)

- Unified resume/progress labels in Home rail, folder rows, video rows and playback entry (F1 design follow-through).
- Header counts and sort state separated into readable controls (F2).
- Version shown from build metadata `4.2.0-preview` (F3).
- Sort and Search remain available inside folders (F4); 48 px targets everywhere incl. clipboard dismiss area (F5).
- Now-playing slot reserved in the Home structure for a 4.2-aware mini-player (F6 — not implemented).
- Settings has a clear title, visible close button and fully reachable About card (F7).
- Calmer badge placement, explicit “Unknown” metadata pattern, ≥ 11 px overlays and stronger scrims (F8–F10).
- Hide stays explicit in the selection bar and folder menu; long-press selection signalled (F11).

## 8. Owner approval checkpoint — please decide

1. **Concept direction:** approve **B2 · Counterpoint refined** (recommended response to the Concept B feedback), or choose another concept/hybrid. Original B remains available at `?concept=b` for comparison.
2. **Implementation scope after approval:** implement in `develop/4.2` only (no stable branches), combining the chosen design with the open F1–F11 fixes and regression harness re-run.
3. **Stitch/Figma (optional):** provide a Stitch API key or Figma file URL only if you want the concepts imported into those tools later; not required for local implementation.
4. **Guardrails confirmed:** no redesign implemented yet, playback preserved, no paid credits/plans, no changes to `v4.2.0-rc1`, `release/3.5.2-maintenance`, `main`, or Google Play testing configuration.
5. **Review URL:** https://sk-preview.140-245-240-222.sslip.io/ (hosted static prototype; owner mobile review).

Checkpoint commits: `d77ed3d` (review + research), `baeac89` (concepts/prototype/previews), plus the hosting-evidence commit recorded in git log.

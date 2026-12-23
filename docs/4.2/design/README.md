# SK Player 4.2 — B2 final design lab (owner review checkpoint)

Date: 2026-12-23 · Branch `develop/4.2` · Base checkpoint `c967c83`
Status: **Design source of truth + native B2 checkpoint.** Prototype re-verified 128/128 + 384/384; native implementation is recorded in `../NATIVE_B2_CHECKPOINT.md` (advanced StreamBoost / Playback Rescue engines still deferred).

**Hosted preview (HTTPS, mobile-accessible):** **https://sk-preview.140-245-240-222.sslip.io/**
Defaults: **B2 Blue palette**, **dark theme**, phone layout, **3 tabs (Home / Network / Settings)**, free entitlement preview.
Deep links: `?screen=network&entitlement=premium&theme=light`, `?screen=home&palette=emerald&theme=light&view=list`, `?screen=settings`, `?screen=pro`, etc.

## 1. Owner-requested final corrections (implemented in prototype)

Full mapping: `B2_FINAL_CORRECTIONS.md`.

- **Home:** video folders only (real folder dataset: name, count, size, 16:9 cover). Continue Watching, Recent Videos and mini-player removed. Keeps SK logo/title, Search, Sort and View (grid/list) controls. No separate Library page.
- **Navigation:** exactly three bottom tabs — Home, Network, Settings (tablet rail mirrors these three). Duplicate nav actions removed (no Settings icon in top bars, no Network in Settings, no Library/Search tabs).
- **Menus:** folder long-press and three-dot button open the same Folder options sheet; Hide folder is explicit and never triggered automatically by long press; Undo snackbar; global Sort is a separate sheet from folder/video item actions. Approved B2 video context-menu styling preserved (handle, title, media header, 50 px icon rows) with restored **Rename**, **Hide folder** and **Delete** (confirmation required).
- **Settings:** compact 5-category list with separate subpages — Appearance (B2 Blue default + Emerald / Violet / Amber colour themes, light/dark), Playback (existing Background audio switch only + note that player controls stay in the player), Library (Refresh library, Clear playback history), Hidden folders (recovery: Show / Unhide all), About. Removed Open Video File, metadata toggles, global Show Hidden Folders toggle and Network row.
- **Network:** dedicated flagship Network Stream tab — URL input, Paste, Play with validation, Recent streams, Favourites, StreamBoost optional toggle, StreamBoost Pro gated by entitlement preview. Playback opens the preserved approved player interface.
- **SK StreamBoost:** standard efficient streaming by default; optional StreamBoost (smart adaptive buffering + automatic reconnect); StreamBoost Pro (extended buffering + disk cache) mapped to the existing premium entitlement architecture (`MonetizationBridge` / `Entitlement.ACTIVE`) on untouched `feat/4.1-monetization`; resource protections; stops buffering when playback stops; never degrades free streaming; no pricing/buffer limits finalised; no zero-buffering promise. Architecture: `STREAMBOOST_ARCHITECTURE.md`.

## 2. Files

| Path | Contents |
|---|---|
| `B2_FINAL_CORRECTIONS.md` | Requirement-by-requirement mapping + verification summary |
| `STREAMBOOST_ARCHITECTURE.md` | Streaming modes, adaptive buffering/reconnect, Pro cache gating via existing entitlement, resource/lifecycle rules, benchmark plan, open decisions |
| `CONCEPT_B2_REFINED.md` | Original locked B2 concept (checkpoint `c967c83`) retained for history |
| `CONCEPT_A_MERIDIAN.md`, `CONCEPT_B_COUNTERPOINT.md`, `CONCEPT_C_SIGNAL.md` | Earlier concept explorations (archived context) |
| `components/COMPONENTS.md`, `components/tokens.json` | Final B2 tokens, palettes, contrast table, component inventory, adaptive + future Compose mapping |
| `prototypes/index.html`, `css/{tokens,app,b2}.css`, `js/*` | Interactive B2 final prototype (all screens + lab controls) |
| `prototypes/assets/thumbs/*` | 8 local 640×360 mock video stills (credits in `THUMBNAIL_CREDITS.md`) |
| `previews/*.png` | 25 final rendered previews (phone @2×, tablet @1.5×) |
| `previews/archive-pre-final/` | 48 previews from earlier A/B/B2/C passes |
| `tools/verify_preview.mjs` | CDP interaction + mobile suite (runs against local or live URL) |
| `tools/audit_layout.mjs` / `.sh` | 384-state overflow audit |
| `tools/generate_previews.sh` | Regenerates final preview PNGs |
| `evidence/` | Live verification JSON/log, responsive audit log, hosting evidence |

## 3. Prototype controls

Lab bar: **Colour** (B2 Blue default, Emerald, Violet, Amber) · **Theme** (Light/Dark) · **Device** (Phone/Tablet) · **Entitlement** (Free/Premium preview for StreamBoost Pro) · **Screens**: Home, Folder, Search, Folder menu, Video menu, Sort, Settings, Appearance, Playback settings, Library settings, Hidden folders, About, Network, StreamBoost Pro, Components (lab-only), Playback · approved.

Working interactions: folder open, grid/list view toggle, global sort (5 keys), Search live filter/chips/back, folder three-dot + long-press → same sheet, explicit Hide + Undo, Settings subpages, Appearance live light/dark + palette switch, background-audio switch, refresh/clear history confirmation, hidden-folder Show/Unhide all, Network paste/validate/play, recent/favourite/remove/clear, StreamBoost toggle, entitlement Free/Premium Pro unlock, Pro sheet, preserved playback (play/pause, chrome tap, drawer, seek, next/prev, back), lab screen deep links.

## 4. Verification

- **Interaction suite (live HTTPS URL):** `evidence/preview-verification.json` + `.log` — **117/117 passed**: 3-tab shell, folders-only Home, removed Continue/Recent/mini-player, View toggle, Search, Sort separation, folder/video menus, long-press parity, explicit Hide/Undo, hidden recovery, Settings subpages, Appearance palettes, background audio, clear history, preserved local + network playback, Network URL/paste/recents/favourites, StreamBoost free/premium states, Pro copy rules (no pricing, no zero-buffering promise, no internal class names), components board, mobile 360×640 & 320×568, tablet scale-to-fit, 0 JS errors, 0 external requests.
- **Layout audit:** `evidence/responsive-audit.log` — **384/384 states, 0 issues**: 256 baseline (4 palettes × 2 themes × 2 devices × 16 screens), 8 premium states, 36 small-screen 320×568 states, 84 host-page states across 320–1440 px.
- **Hosting:** `evidence/hosting-verification.txt` — Let's Encrypt HTTPS for `sk-preview.140-245-240-222.sslip.io`; static-only `/var/www/sk-design-preview`; CSP/HSTS/no-referrer; non-public paths 404; secret scan 0 matches; Caddy/nginx active; other Caddy sites untouched.
- **Scripts:** all prototype JS files pass `node --check`; contrast AA verified for all 4 palettes × light/dark (`tokens.json`).

## 5. Final previews (`previews/`, 25 PNGs)

`b2-home-phone-light`, `b2-home-phone-dark`, `b2-home-list-phone-light`, `b2-home-tablet-light`, `b2-home-tablet-dark`, `b2-folder-phone-dark`, `b2-search-phone-light`, `b2-folder-menu-phone-dark`, `b2-video-menu-phone-light`, `b2-sort-phone-dark`, `b2-settings-phone-dark`, `b2-appearance-phone-light`, `b2-playback-settings-phone-light`, `b2-hidden-phone-dark`, `b2-about-phone-light`, `b2-network-phone-dark`, `b2-network-phone-light-premium`, `b2-network-tablet-dark`, `b2-pro-sheet-phone-dark`, `b2-theme-emerald-light-phone`, `b2-theme-violet-dark-phone`, `b2-theme-amber-light-phone`, `b2-components-phone-light`, `b2-playback-phone-dark`, `b2-playback-tablet-dark`.

## 6. Guardrails & owner review decisions

- **No Android app code changed** in this pass; Android implementation was not started. No stable release (`v4.2.0-rc1`, `release/3.5.2`, `main`) or Google Play configuration was touched. `feat/4.1-monetization` remains untouched. No paid APIs/credits used.
- **Awaiting owner review** of: final B2 UI corrections; Network/StreamBoost interaction model; StreamBoost architecture and Pro gating via the existing premium entitlement; whether Pro stays a capability of the existing entitlement or gets a separate SKU (not decided here); benchmark plan before any buffer/cache limits or pricing are fixed.
- Native implementation begins only after this approval. Existing playback interface remains preserved and unchanged.

> **Note (2026-12-22):** this document records the original locked B2 concept (checkpoint `c967c83`). The owner subsequently requested final UI/UX corrections (folders-only Home, three tabs Home/Network/Settings, unified folder context menu, category Settings with subpages, flagship Network Stream + SK StreamBoost). Those are implemented in the prototype and documented in `B2_FINAL_CORRECTIONS.md` and `STREAMBOOST_ARCHITECTURE.md`; this file is kept for design history. Earlier previews for this checkpoint are archived under `previews/archive-pre-final/`.

# Concept B2 · Counterpoint refined (media-first SK Player)

*Owner-directed refinement of Concept B: keep its navigation and interaction structure, rebuild the visual language as a premium native Android video player.*

Original Concept B remains in the lab (`B · Counterpoint`) for side-by-side comparison. B2 is the default lab landing and the recommended review candidate.

## What changed from B

| Removed / replaced | Refined in B2 |
|---|---|
| Warm paper / graphite-editorial palette | **Professional white/blue light** (`#FFFFFF`, ink `#101828`, brand blue `#1768F5`) and **charcoal/cyan dark** (`#101418`, text `#F2F6FA`, brand cyan `#43B5FF`) |
| Serif display, oversized masthead, “Vol. 4” editorial framing | System sans throughout (Android `sans-serif`); compact 18 px toolbar titles, 15 px section headers |
| Numbered folder ledger (`01 Movies`), ruled catalogue lists | Compact folder rows with 16:9 cover thumbnail, name, count and chevron |
| Bento dashboard: stat cards, feature billboard, shelf headers | Continue-watching rail, compact folders, recent video rows and mini-player — no dashboard stats |
| Abstract gradient placeholders | **Realistic 16:9 video stills** (local JPEG assets, credited in `THUMBNAIL_CREDITS.md`) |
| Decorative copper/teal badges and catalogue rhythm | Subtle metadata: resolution, `CC · EN` subtitles, file size, duration overlay, resume progress + “time left” |

## Kept from Concept B (navigation & interaction structure)

- Phone bottom tabs (Home / Library / Search / Settings) and tablet navigation rail.
- Home → Continue watching → Folders → Recent videos; Library folder-first list + Videos section.
- Folder screen keeps Sort, Search and Settings reachable; Select enters multi-select.
- Selection mode with checkboxes, explicit **Hide**, Delete separated, contextual action bar.
- One menu sheet with **Video options** and **Sort** tabs (resume, play from beginning, details, share, rename, hide, delete).
- Settings sheet with Appearance (Light/Dark), Playback, Library (refresh/open/clear history/hidden folders), Network, About (`Version 4.2.0-preview · Offline local player`).
- Approved playback interface preserved unchanged (geometry, scrims, 6-slot transport, 196 dp drawer, BrandNavy/AccentCyan tokens). B2 only puts a real video still behind the same chrome.

## Media-first priorities on every screen

- **Home:** “Continue watching” rail cards show 16:9 still, duration badge bottom-right, title, `1080p · CC EN · 23:36 left`, circular accent play affordance and progress bar. Folder grid is compact (count only). “Recent videos” rows have tappable thumbnail with play glyph + duration, title, resolution / CC / size meta, resume progress + left label, and overflow menu.
- **Library:** counts in top bar; `Sort: <key>` + Select control; folder rows with thumbnail, name, `N videos · size`, options; Videos list with media rows. Tablet: two-pane folders/videos.
- **Folders:** clean folder title/count, top-bar Sort/Search/Settings, compact Select action, media rows with progress and play-by-thumbnail.
- **Search:** live filter row, recent chips, results as media rows with folder context.
- **Selection:** circular checkboxes, header count, keyboard/AT friendly, explicit Hide + Delete; floating action bar.
- **Menus:** media header (still + title/meta), resume/play-from-start first, Sort tab with active check.
- **Settings:** native grouped list cards (subtle borders, blue icon tiles), theme segmented buttons, hidden-folder reveal.
- **Mini-player:** 4.2-aware now-playing strip above the tab bar on Home, Library and folders — thumbnail, title, elapsed/duration · resolution, progress, pause/play, open and dismiss (×). Dismissed state restores when playback is opened.
- **Tablet:** 84 px rail, 4-across continue cards (4 items fill the row), 4-column folder grid, two-column recent list, two-pane library, centered search/settings content.

## Accessibility & performance

- Contrast (WCAG computed): light text 17.75:1, text-2 10.46:1, muted 5.70:1, accent #1768F5 on white 4.84:1, white on accent 4.84:1; dark text 17.03:1, muted 7.17:1, accent #43B5FF 8.18:1, on-accent 8.31:1. All primary pairs ≥ 4.5:1.
- Touch: primary controls 44–48 px; row/tab targets ≥ 48 px; thumbnails are tappable to play (≥ 100×56 px).
- 11 px metadata floor; labels wrap/ellipsize cleanly; `aria-label`s on icon/thumbnail actions; `role=switch`, `aria-checked`, `role=tab`/`aria-selected`; focus-visible ring; reduced-motion supported.
- Local images only (no network, no runtime image service); all CSS flat surfaces, no blur/glass; 8 JPEGs total ≈ 320 KB.
- Layout audit: all 356 states (144 baseline incl. B2, 72 small-screen 320×568, 140 host pages across 320–1440 px) pass with 0 overflow issues.

## Preview files

`previews/b2-home-phone-light.png`, `b2-home-phone-dark.png`, `b2-library-phone-light.png`, `b2-folder-phone-dark.png`, `b2-search-phone-light.png`, `b2-selection-phone-dark.png`, `b2-menus-phone-light.png`, `b2-settings-phone-dark.png`, `b2-components-phone-light.png`, `b2-home-tablet-light.png`, `b2-library-tablet-dark.png`, `b2-playback-phone-dark.png`.

Deep link to B2 directly: `https://sk-preview.140-245-240-222.sslip.io/?concept=b2` (root URL now lands on B2).

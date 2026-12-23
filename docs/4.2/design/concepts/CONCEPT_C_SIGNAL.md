> **Archived concept (2026-12-22):** B2 was locked by the owner and then refined with final corrections (`B2_FINAL_CORRECTIONS.md`). This document is kept for design history; earlier previews are under `previews/archive-pre-final/`.

# Concept C · Signal

*“Instrument panel for your library.”* A compact, high-contrast, data-literate concept for large local collections.

## Intent

Signal treats the library as a well-kept instrument: timecodes, counts, sizes and states are always readable at a glance, rows are tight, and every control has a visible label or clear icon. It is designed for power users with hundreds of files and for quick one-handed checks of what's in progress.

## Visual language

- **Dark (primary):** bg `#08090A`, surface `#111416`, raised `#181C1F`, text `#F1F5F2`, signal lime `#C7F000` (paired with near-black on-accent), secondary azure `#6EA8FF`.
- **Light (porcelain):** bg `#F1F2ED`, surface `#FFFFFF`, ink `#0C100E`, deep olive accent `#44670A` (AA-safe), azure `#1D5BD0`.
- **Type:** mono (`DejaVu Sans Mono` → Android `FontFamily.Monospace`) for labels, counters, timecodes and section bars; sans for titles and row copy; tight 56 px rows.
- **Shape:** 5–10 px radii, 1 px structural rules, square-ish buttons, dotted/outlined badges. No soft drop shadows.

## Screen plan

| Surface | Design decisions |
|---|---|
| **Home** | 3-stat status strip (`FOLDERS 04 · VIDEOS 08 · IN PROGRESS 03`); “now” card with art, mono timecode `00:18:42 / 00:42:18 · −23:36`, progress and a bordered play button; 4 quick-action tiles (Search, Folders, Stream, Setup); two-column body on tablet (folders ledger left, continue list right). |
| **Library** | Compact header with mono sub `4 folders · 8 videos`; dense folder rows with 44 px mosaic, mono meta; videos section; Select button; sort/search icons 48 px. Tablet: two independent panes. |
| **Folders** | Back + uppercase mono title, count/size; Sort, Search, Settings; 56 px video rows with 74×44 thumbs, mono metadata, progress and ⋮. |
| **Search** | Square field with mono placeholder; chips as mono tags; results as ruled compact rows; count hint in mono uppercase; empty/no-results states keep the same tags. |
| **Selection mode** | Header `N selected` with mono count; square checkbox on folders/videos; bottom toolbar with count chip and labelled icons; **Hide** explicit; Delete separated; tablet bar centred 520 px. |
| **Menus** | Bottom sheet with 14 px corners; tabs as mono uppercase chips (`VIDEO OPTIONS`, `SORT · NEWEST FIRST`); rows in mono; active sort shown with lime check; danger row last. |
| **Settings** | Grouped instrument cards with mono uppercase section labels in accent, 54 px rows, switches aligned right, theme as mono Light/Dark buttons; About card with `Version 4.2.0-preview`; hidden-folder row appears when Show hidden is on. |
| **Playback** | Preserved approved chrome — unchanged. |

## Themes and layouts

- Dark is the primary demonstration; light uses an AA-safe deep olive accent instead of lime text (lime stays a fill only in dark).
- Tablet adds a 132 px rail, a fixed 3-stat strip, wider now card and a two-column home; library splits into folder/video panes.
- **Preview files:** `previews/c-home-phone-light.png`, `c-home-phone-dark.png`, `c-library-phone-light.png`, `c-folder-phone-dark.png`, `c-search-phone-light.png`, `c-selection-phone-dark.png`, `c-menus-phone-light.png`, `c-settings-phone-dark.png`, `c-home-tablet-light.png`, `c-library-tablet-dark.png`, `c-components-phone-light.png`.

## Accessibility & performance

- Contrast pairs: text 17–18:1, muted ≥ 5.0:1, accent ≥ 5.8:1, on-accent ≥ 6.5:1, azure ≥ 5.3:1, danger ≥ 5.8:1.
- Lime is never used as text on white; black-on-lime pills/buttons only. Colour is backed by labels.
- Mono labels have generous letter spacing and minimum 9.5 px only for non-essential uppercase eyebrows; row metadata stays ≥ 9.5–11 px with high contrast. In implementation, raise metadata floor to 11 sp.
- Very light DOM: flat surfaces, no shadows, no blur; dense rows are cheap to compose.

## Trade-offs / risks

- Strongest power-user identity, but the mono aesthetic may feel technical for casual viewers; keep Settings copy plain and friendly.
- Lime is polarising; it is confined to active states and small accents, never large surfaces.
- Density needs careful dynamic-type handling: rows must grow with font scale and wrap metadata instead of fixed heights.

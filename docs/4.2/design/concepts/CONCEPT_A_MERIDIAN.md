> **Archived concept (2026-12-22):** B2 was locked by the owner and then refined with final corrections (`B2_FINAL_CORRECTIONS.md`). This document is kept for design history; earlier previews are under `previews/archive-pre-final/`.

# Concept A · Meridian

*“Cinematic midnight, daybreak light.”* Light/dark-first companion to SK Player's approved playback palette.

## Intent

Meridian keeps the app's existing brand heart — deep navy, cyan signal, quiet chrome — and extends it from the player into the library. The Home screen behaves like a calm billboard: one current watch, one continue rail, then folders and recent files. Nothing shouts; colour comes from the art, and cyan only marks what is active.

## Visual language

- **Dark:** bg `#050B14`, surface `#0A1524`, elevated `#102136`, text `#F2F7FF`, accent `#43B5FF`, warm amber `#FFB86B` for “new” / secondary highlights.
- **Light (“Daybreak”):** bg `#EEF4FB`, surface `#FFFFFF`, ink `#0A1829`, accent `#0F6BD6`, copper `#9A4B0A`.
- **Type:** system sans (matches current app), tight display tracking; uppercase 10 px eyebrows for section context; body 12–14 px; metadata floor 11 px.
- **Shape:** 14–22 px radii, soft cards, one gradient billboard; dividers only where rows repeat.

## Screen plan

| Surface | Design decisions |
|---|---|
| **Home** | Full-width 16:9 billboard hero for the first continue item with scrim gradient, progress and Resume/Details; horizontal continue rail (cards 172 px phone / 236 px tablet); 2-up folder tiles (4-up tablet); “Recently added” rows. Search + Settings in the top bar; bottom tabs on phone, rail on tablet. |
| **Library** | Top bar: “Library”, sub “4 folders · 8 videos”; separate Select button + sort/search actions (fixes F2/F4); folder cards with 2×2 mosaic and count badge; video rows underneath. Tablet splits folders (left) and videos (right). |
| **Folders** | Inside a folder the bar keeps Back, folder name, `N videos · size`; actions stay visible: Sort, Search, Settings; rows show duration badge, metadata, progress/`left`, explicit ⋮ options. |
| **Search** | Collapsed field in the top bar with live filtering; recent-search chips; empty and no-results states with clear action. |
| **Selection mode** | Header replaces title with `N selected` + close; folder/video rows show 24 px accent checkboxes; floating bottom bar with Play, Share, Rename, **Hide** (explicit), Delete, More; all ≥ 44–48 px. |
| **Menus** | One rounded bottom sheet with tabs **Video options** / **Sort**: resume + play-from-start first, details/share/rename, Hide folder, Delete last in red. Sort tab shows active check mark. |
| **Settings** | Full-height sheet: Appearance (Light/Dark segmented), Playback toggles, Library (refresh, open file, clear history, Show hidden folders + Private row), Network, About (`4.2.0-preview`). Visible close button and section labels. |
| **Playback** | Untouched approved layout — billboard entry and top-bar resume open the preserved player screen (see `PLAYBACK_UI_SPEC.md`). |

## Themes and layouts

- Light and dark are both complete palettes; switching is live from the lab bar and from Settings.
- Tablet adds a 108 px navigation rail, 4-up folder grid, larger hero and two-pane library; phone uses bottom tabs.
- **Preview files:** `previews/a-home-phone-light.png`, `a-home-phone-dark.png`, `a-library-phone-light.png`, `a-folder-phone-dark.png`, `a-search-phone-light.png`, `a-selection-phone-dark.png`, `a-menus-phone-light.png`, `a-settings-phone-dark.png`, `a-home-tablet-light.png`, `a-library-tablet-dark.png`, `a-components-phone-light.png`.

## Accessibility & performance

- Contrast pairs: text 16–18:1, muted ≥ 5.2:1, accent ≥ 4.6:1, accent-2 ≥ 5.6:1 on both themes.
- 48 px targets; 11 px metadata floor; semantic buttons, switches, tabs; reduced-motion disables fades.
- Flat surfaces + one gradient hero; no blur; list rows are simple flex layout suitable for LazyColumn.

## Trade-offs / risks

- Closest to the current dark identity — lowest visual risk, smallest implementation delta, but less differentiated in light mode where it resembles a clean blue/white media app.
- The hero consumes ~210 px above the fold; on very short screens it can compress to 160 px or move the continue rail first.
- Amber `NEW` must stay rare (only genuinely new files) or it competes with cyan.

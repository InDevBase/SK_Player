> **Archived concept (2026-12-22):** B2 was locked by the owner and then refined with final corrections (`B2_FINAL_CORRECTIONS.md`). This document is kept for design history; earlier previews are under `previews/archive-pre-final/`.

# Concept B · Counterpoint

*“Warm paper and graphite.”* An editorial counterpoint to dark media apps: the library reads like a catalogue, not a streaming grid.

## Intent

Counterpoint leans into SK Player's local, offline, personal-library nature. Warm paper surfaces, a built-in serif display, ruled dividers and numbered folders make a folder of files feel curated. The visual system is lower-contrast in ornament and higher-contrast in typography — fewer rounded boxes, clearer structure.

## Visual language

- **Light (primary):** bg `#F2ECDF`, surface `#FBF8F1`, ink `#171A1E`, teal accent `#0E6B63`, copper `#A54C1D`, ok `#256B4C`.
- **Dark (“graphite”):** bg `#14171A`, surface `#1C2025`, ivory text `#F3EEE3`, teal `#67CFC3`, copper `#E89B6B`.
- **Type:** built-in serif (`C059`/Noto Serif in prototype → Android `FontFamily.Serif`) for screen titles and folder names; sans for rows/metadata; monospace numbers for counts and timecodes. No bundled font.
- **Shape:** small radii (4–8 px), 1–2 px rules, almost no shadows; cards defined by line and space rather than elevation.

## Screen plan

| Surface | Design decisions |
|---|---|
| **Home** | Masthead “What's on tonight” with volume marker; bento grid: large feature continue card + two stat cards (`8 videos · 4 folders`, `4 in progress`); “Continue” shelf as small paper cards; numbered folder ledger (`01 Movies …`); “Recently added” rows. |
| **Library** | Header ruled by a 2 px ink line: “Library” + `4 folders · 8 videos`, Select button. Folder list is a ledger: index, 46 px mosaic, serif name, `N videos · size`, ⋮. Videos section below. Tablet: two ruled columns (folders left, videos right). |
| **Folders** | Back arrow, serif folder title, count/size; Sort, Search, Settings stay in the bar; rows with 4 px-radius thumbs, duration badge, progress + “left”, ⋮. |
| **Search** | Ruled search field (6 px radius) + chips; live results as ledger rows with 1 px separators; empty state invites a title/folder query. |
| **Selection mode** | Header `N selected` with close; 24 px square-ish checkboxes (7 px radius) on folders and videos; floating selection bar in surface + strong line; **Hide** explicitly labelled; Delete danger outlined. |
| **Menus** | Bottom sheet with 14 px top corners; tabs as square pills; menu rows separated by 1 px rules; resume block shows title/duration/resolution; Sort tab as a numbered/key list with active check. |
| **Settings** | Magazine-style index: serif section titles, ruled rows, teal icon glyphs, Light/Dark theme buttons as square swatches; About block with serif logo tile and `Version 4.2.0-preview · Offline local player`; visible close. |
| **Playback** | Preserved approved chrome — unchanged. |

## Themes and layouts

- Light is the hero theme; the dark theme is a warm graphite twin (not pure black), preserving the editorial feel with 10+:1 text contrast.
- Tablet adds a 124 px rail, full bento spans and two-pane library with wide rules.
- **Preview files:** `previews/b-home-phone-light.png`, `b-home-phone-dark.png`, `b-library-phone-light.png`, `b-folder-phone-dark.png`, `b-search-phone-light.png`, `b-selection-phone-dark.png`, `b-menus-phone-light.png`, `b-settings-phone-dark.png`, `b-home-tablet-light.png`, `b-library-tablet-dark.png`, `b-components-phone-light.png`.

## Accessibility & performance

- Contrast pairs: text 14.8–15.6:1, muted ≥ 5.3:1, accent ≥ 5.4:1, accent-2 ≥ 4.9:1, ok ≥ 5.4:1.
- Serif restricted to headings ≥ 15 px; body and metadata stay sans for legibility at small sizes.
- No shadows on lists, no blur; rules are 1 px borders; excellent for Compose without elevation overhead.
- Numeric columns/tabular timecodes; labels wrap rather than clip; touch targets ≥ 48 px.

## Trade-offs / risks

- The most distinct direction; it deliberately departs from the current navy/cyan dark identity in the library surfaces. Brand continuity relies on keeping playback untouched and using teal/copper as accents.
- Serif display on Android depends on OEM serif rendering (Noto Serif/Roboto Serif on modern devices); verify on device before full rollout, fallback to sans if legibility or width suffers.
- Paper light theme can look dim outdoors if the bg gets too warm; keep `#F2ECDF` or lighten toward `#F7F2E8` if field testing shows glare.

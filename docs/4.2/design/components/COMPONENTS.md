# SK Player 4.2 design lab — reusable components and tokens

Companion to `tokens.json` and the live CSS in `../prototypes/css/` (`tokens.css` = palettes/scale, `app.css` = shared primitives, `concepts.css` = per-concept layout). All concepts (A, B original, B2 refined, C) and both themes are driven by the same semantic component classes; changing `data-concept` / `data-theme` only swaps tokens and layout rules.

## 1. Token architecture

- **Semantic roles only** in components: `bg`, `bg-2`, `surface`, `surface-2`, `surface-3`, `line`, `line-strong`, `text`, `text-2`, `muted`, `accent`, `on-accent`, `accent-soft`, `accent-2`, `on-accent-2`, `accent-2-soft`, `danger`, `ok`, `scrim`, `shadow`.
- **Scale** (shared): 4 px grid; radii `6 / 10 / 14 / 20 / 28`; touch floor `48 px`; body `12 px` floor; metadata `10.5–11.5 px`; overlay/label floor `11 px`; chrome fade `220 ms`, quick `180 ms`.
- **No gradients on controls**; colour is carried by art, typography and a single accent per concept. Art slots use six deterministic gradient tokens (`art-1..6`) so mock thumbnails need no external images.
- **Playback tokens are not redefined.** The playback mock uses the approved constants (`BrandNavy #060D18`, `BrandPanel #0D1A2B`, `AccentCyan #43B5FF`, `TextPrimary #F7FBFF`, `TextSecondary #9FB3C8`, `TrackRest #3A4A5C`, scrims 20/14/38 %) from `DESIGN_SYSTEM.md` / `PLAYBACK_UI_SPEC.md`.
- Machine-readable values: `tokens.json` (palettes per concept × theme + shared scale).

### Contrast (WCAG 2.x, computed from token hex values)

| Concept · theme | text/bg | text-2/bg | muted/bg | accent/bg | on-accent/accent | accent-2/bg | danger/bg | ok/bg |
|---|---|---|---|---|---|---|---|---|
| A Meridian dark | 18.34 | 10.28 | 6.57 | 8.73 | 8.42 | 11.57 | 7.11 | 11.14 |
| A Meridian light | 16.14 | 6.67 | 5.21 | 4.63 | 5.13 | 5.60 | 5.90 | 4.79 |
| B Counterpoint light | 14.83 | 7.52 | 5.37 | 5.40 | 6.09 | 4.89 | 5.63 | 5.43 |
| B Counterpoint dark | 15.55 | 10.07 | 5.84 | 9.67 | 9.07 | 8.00 | 6.59 | 10.08 |
| C Signal dark | 18.11 | 10.32 | 6.51 | 15.08 | 14.68 | 8.26 | 6.78 | 12.29 |
| C Signal light | 17.03 | 8.96 | 5.01 | 5.85 | 6.58 | 5.39 | 5.88 | 5.12 |
| B2 Counterpoint refined light | 17.75 | 10.46 | 5.70 | 4.84 | 4.84 | 6.65 | 5.62 | 5.41 |
| B2 Counterpoint refined dark | 17.03 | 11.58 | 7.17 | 8.18 | 8.31 | 8.99 | 6.67 | 10.45 |

Every listed pair is ≥ 4.5:1. Rules: `accent` is never used as text on `bg` without checking the pair; `on-accent` always accompanies an accent fill; art-overlaid text sits on a dark scrim (≥ 60 % black at the text edge) or uses a solid pill.

## 2. Component inventory (all concepts)

| Component | Shared class / structure | Size & states | Accessibility |
|---|---|---|---|
| Top bar | `.topbar` — back / brandmark / title + `.sub` / action `iconbtn`s | 56 px min; title 18–24 px by concept; subtitle 10–11.5 px muted | `<h1>`, actions have `aria-label`; back labelled |
| Icon button | `.iconbtn` (48×48) | Hover/pressed surface-2; focus ring 2 px accent | `aria-label` required |
| Button | `.btn` + `.primary` / `.ghost` / `.danger` / `.small` | 44–48 px tall; 13 px 650 weight; radius from concept | Real `<button>`; danger separated last |
| Chip / pill | `.pill` + `.accent` / `.amber` / `.new` / `.mono` | 4×9 px padding; 10.5 px 650; radius: round (A), 4 px (B), 5 px (C) | Never sole status signal: paired with label/icon |
| Video row | `.vrow` — checkbox (selection only) · `.art.thumb` + `.art-tag` · `.vmeta` (`.vtitle`, `.vsub`, `.vprogress`) · more | Phone 56–72 px by concept, tablet ≥ 80 px; thumb 108×64 (C compact 74×44); title 12–14 px; sub 10–11.5 px | Whole row reachable; more button 44×44 labelled; progress has text `left` label |
| Folder row | `.folder-row` — optional index/num, `.folder-art` 2×2 mosaic, name/sub, options | 56–74 px min; mosaic 44–54 px; options 44×44 | `role=button tabindex=0`, aria-label “Open X, N videos”; keyboard Enter/Space |
| Video card (continue rail) | `.rail-card` / `.b-continue .card` | 152–236 px wide; 16:9 art; 2-line body; progress bar | Button element, aria-label “Resume title” |
| Progress bar | `.progress > i` | 4 px tall; track `--line`, fill `--accent` | Accompanied by numeric time/left text |
| Art badge | `.art-tag` | 10 px mono/650, dark 78 % scrim, 5 px radius | Duration text, not icon-only |
| Search field | `.field` + 16 px search icon + input | 48 px min height; radius 10–14 (A/B) / 8 (C) | `<label>` via aria-label; clear button labelled |
| Switch | `.switch` `role=switch aria-checked` | 46×28 visual inside 48 px row; on = accent | `aria-checked`, accessible name from visible row label |
| Checkbox | `.checkbox` | 24×24 inside 44+ row, 2 px border, accent fill when checked | `aria-checked`; label includes item name |
| Selection bar | `.selbar` floating bottom bar | 44 px buttons; count label; ≥ 12 px bottom inset; tablet centered 520 px | `role=toolbar`, actions `aria-label`, disabled when 0 selected; Hide is explicit |
| Sheet / menu | `.scrim` + `.sheet` (`.menu-sheet`) | Phone bottom sheet radius 28/14/14 (A/B/C), max-height 84 %; tablet floating 430–470 px | `role=dialog`, tabs `role=tab aria-selected`, close button labelled; body scrolls |
| Menu item | `.menu-item` (+ `.danger`) | 52 px row; 24 px icon column; optional sub-label; radius per concept | Button semantics; danger last; check mark on active sort |
| Settings row | `.set-row` — icon, copy (name/desc), trailing switch/value/chevron | 54–58 px; grouped in cards (A/B/C); section titles 9–15 px | Rows with switches use `role=switch`; static rows are not buttons |
| Bottom tabs (phone) | `.tabbar` — Home, Library, Search, Settings | 52 + 8 px; 4 equal slots; active = accent | `<nav>` label, visible text labels |
| Navigation rail (tablet) | `.rail` — brand, 5 nav buttons, Play shortcut | 96 px (A), 124 px (B), 132 px (C) | `<nav>`, active tint + text label |
| Empty state | `.empty` — icon tile, title, description, action | Centred, 44 px padding | Clear heading + one action |

## 3. Concept-specific treatment

| Token / component | A · Meridian | B · Counterpoint | B2 · Counterpoint refined | C · Signal |
|---|---|---|---|---|
| Display face | System sans, tight tracking | Built-in serif (`--font-serif`) | System sans only (native Android media player); sans 18 px toolbar / 15 px sections | Mono uppercase headings/labels |
| Radii | 14–28 px (cards 16, hero 22) | 4–14 px (crisp, editorial) | 6–12 px (thumbs 8, settings cards 12, sheet 18) | 5–10 px (instrument) |
| Folders | 2-col rounded tiles (Home) / mosaic cards | Numbered ruled ledger | Compact rows/tiles with 16:9 photo cover, name, count, chevron (no numbering) | Dense mono rows |
| Home layout | Billboard hero + horizontal rail + folder grid | Masthead + bento + continue shelf + ledger | Continue-winning 16:9 rail + compact folders + recent media rows with progress/CC/play + mini-player | Status strip + now card + quick tiles + two-column |
| Tablet | 108 px rail, 4-col folder grid, two-pane library | 124 px rail, bento spans, ruled two-pane | 84 px rail, 4-across continue rail, 4-col folders, 2-col recent list, two-pane library | 132 px rail, side-by-side panels, 3-stat strip |
| Accent usage | Cyan signal + amber for “new/resume” | Teal + copper highlights | Single brand accent: blue `#1768F5` (light), cyan `#43B5FF` (dark); no decorative badges | Lime signal only on dark-friendly combinations; olive on light |
| Density | Medium (72 px rows) | Airy/editorial (~64 px rows) | Medium-compact (≈86 px media rows, 64 px folder rows) | Dense (56 px rows) |

## 4. Adaptive rules (phone / tablet)

- Breakpoint used by the prototype: tablet frame 1180×820 CSS px (≈ 600 dp+ class); phone 390×844.
- Phone: single column, bottom tab bar, bottom sheets. Tablet: navigation rail replaces tab bar; library/home use two panes or multi-column; sheets float right; selection bar centres.
- Content max widths: settings 760 px, search 860 px, main page ~1020 px inside tablet.
- Large text: layout uses flex rows with wrapping metadata (`vsub` wraps); avoid fixed heights on text rows; subtitle may wrap to 2 lines in implementation (finding F2).
- Touch targets never shrink with density; C's 56 px rows still wrap 44–48 px buttons.

## 5. Implementation mapping (after owner approval only)

- Palette → Compose `ColorScheme` / `Player4` tokens per approved concept; keep `AccentCyan #43B5FF` brand anchor in dark playback; map semantic roles 1:1.
- Typography → existing `Typography` with concept scale; concept B serif uses Android built-in `FontFamily.Serif` (no bundled font, no APK size growth).
- Components → Compose equivalents: `VideoRow`, `FolderRow`, `ContinueCard`, `SelectionBar`, `SettingsSheet`, `LibraryTopBar`, `NowPlayingBar` (4.2-aware), `EmptyState`; hoist state, stable keys for Lazy lists, precomputed resume points (already in `LibraryDerived`).
- Avoid blur/glass (`Modifier.blur`/RenderEffect) on scrolling lists; use flat fills/shadows sparingly. Keep thumbnail decode bounds from `1c497ae`.
- Playback screens (`PlayerScreen`/`Player4*`) are unchanged; only entry/exit surfaces adopt the chosen concept.

## 5a. Concept B2 additions

- **Thumbnail button** (`.b2-thumb-btn`) — 100×56 phone / 112×63 tablet 16:9 photo still, play glyph centre, duration overlay bottom-right; clicking opens the preserved player.
- **Continue rail card** (`.b2-card`) — 218 px phone / 244 px tablet; 16:9 still + duration, title, `res · CC · left`, 30 px play affordance, 3 px progress bar.
- **Mini-player** (`.b2-miniplayer`) — 56 px strip above the tab bar on Home/Library/Folder: 64×36 still, title, elapsed/duration · resolution, progress, pause/play (48 px) and dismiss (×). It is a 4.2-aware design contract (bind to the integrated Player4 engine/notification state, not the legacy 4.1 service — closes Phase 2 audit F6 in implementation).
- **Folder cover** — single 16:9 photo cover (no gradient mosaic) on Home/Library/Selection folder rows; count/size text stays compact.
- **Realistic thumbnail assets** — 8 local JPEGs in `prototypes/assets/thumbs/` (credits in `THUMBNAIL_CREDITS.md`); implementation will generate per-video thumbnails from MediaStore with the bounded decode/cache rules from `1c497ae`.

## 6. Prototype component board

Open `prototypes/index.html` → **Components** screen. It renders tokens, type scale, buttons, chips, field, switches, video row/progress, sheet menu and touch/motion rules live in the selected concept and theme.

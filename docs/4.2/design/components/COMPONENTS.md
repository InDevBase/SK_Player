# SK Player 4.2 — locked B2 final components & tokens

Companion to `tokens.json`, `B2_FINAL_CORRECTIONS.md`, and the living CSS in `../prototypes/css/` (`tokens.css` = B2 palettes + optional colour themes, `app.css` = shell/primitives/approved playback, `b2.css` = app screens).

Status: **design review only** — no Android application code changed in this pass. Native implementation starts only after owner approval.

## 1. Token architecture

- Semantic roles: `bg`, `surface`, `surface-2`, `surface-3`, `line`, `line-strong`, `text`, `text-2`, `muted`, `accent`, `on-accent`, `accent-soft`, `accent-2`, `danger`, `ok`, `scrim`, `track`.
- **Default:** B2 Blue palette, dark theme (`#101418` charcoal / brand cyan `#43B5FF`), light theme `#FFFFFF` / brand blue `#1768F5`.
- **Optional colour themes** (Appearance subpage): Emerald, Violet, Amber. They replace only accent tokens per theme; neutral surfaces/text and playback chrome do not change. B2 Blue is always the default.
- **Playback tokens are unchanged** from `DESIGN_SYSTEM.md` / `PLAYBACK_UI_SPEC.md`: BrandNavy `#060D18`, BrandPanel `#0D1A2B`, AccentCyan `#43B5FF`, TextPrimary `#F7FBFF`, TextSecondary `#9FB3C8`, TrackRest `#3A4A5C`, scrims 20/14/38 %. The prototype's playback screen reuses the same geometry/tokens; Network playback opens the same preserved interface.
- Machine-readable values: `tokens.json` (palettes × themes + computed contrast ratios).

### Contrast (WCAG 2.x, computed from token values)

| Palette · theme | text/bg | muted/bg | muted/surface-2 | accent/bg | on-accent/accent | danger/bg |
|---|---|---|---|---|---|---|
| B2 Blue light | 17.75 | 5.70 | 5.21 | 4.84 | 4.84 | 5.62 |
| B2 Blue dark | 17.03 | 7.17 | 5.93 | 8.18 | 8.31 | 6.67 |
| Emerald light | 17.75 | 5.70 | 5.21 | 5.47 | 5.47 | 5.62 |
| Emerald dark | 17.03 | 7.17 | 5.93 | 12.50 | 11.44 | 6.67 |
| Violet light | 17.75 | 5.70 | 5.21 | 6.29 | 6.29 | 5.62 |
| Violet dark | 17.03 | 7.17 | 5.93 | 7.77 | 7.90 | 6.67 |
| Amber light | 17.75 | 5.70 | 5.21 | 5.43 | 5.43 | 5.62 |
| Amber dark | 17.03 | 7.17 | 5.93 | 11.08 | 10.09 | 6.67 |

All listed pairs are ≥ 4.5:1. Metadata floor is 11 px in the prototype (10.5 px for secondary micro-labels); no ≤ 10 px operational metadata. Text over thumbnails uses solid dark scrim badges.

## 2. Final navigation & screen structure

- **Exactly three bottom tabs:** `Home`, `Network`, `Settings` (phone bottom bar / tablet 84 px rail). No Library tab/page, no Search tab, no Components entry in the app.
- **Home:** video folders only (grid/list view; top bar SK logo + "SK Player", Search, Sort, View). Folder tap opens Folder; long-press or ⋮ opens the same Folder options context menu.
- **Folder:** back + folder title/count/size + Sort + Search; media rows; video ⋮ opens the approved Video options sheet.
- **Search:** opened from Home/Folder top bar; back returns to origin; live filter over titles/folders/resolution/subtitles; real folder-name chips; no-results state.
- **Settings:** compact category list → separate subpages: Appearance, Playback, Library, Hidden folders, About.
- **Network:** dedicated flagship tab; URL input + Play + Paste; StreamBoost and StreamBoost Pro; Recent streams and Favourites.
- **Playback:** preserved approved interface (not redesigned).

## 3. Final component inventory

| Component | Class / structure | Size & behaviour | Accessibility |
|---|---|---|---|
| Top bar | `.topbar` — optional back or SK brandmark, title/sub, 48 px actions | 52 px min; title 18 px bold, sub 11 px muted; Home has Search/Sort/View; Folder has Back/Sort/Search | `aria-label` on icon buttons, visible title |
| Bottom tab bar | `.tabbar .tab` — 3 tabs | 52 px + inset; active accent icon/label; inactive muted | `<nav>` label, real `<button>`s |
| Tablet rail | `.rail .rail-btn` — same 3 tabs | 84 px wide, 62 px buttons; shown only tablet | `<nav>`, data-tab |
| Folder grid tile | `.folder-card-wrap` > `.folder-card` + `.folder-menu-btn` | 16:9 cover image, count pill, name 13.5 px/650, meta `N videos · size`; ⋮ 40 px; long-press 550 ms opens same menu as ⋮ | `aria-label="Open X, N videos"`; menu button labelled; `contextmenu` support |
| Folder list row | `.folder-row-wrap` > `.folder-row` + `.folder-menu-btn` | 64 px min; 64×40 cover, name/sub, 48 px menu | same as grid tile |
| Media row | `.vrow` > `.vrow-open` (thumb + meta) + `.vrow-more` | 100×56 phone / 112×63 tablet 16:9 still; centred play glyph; duration badge; 2-line title; meta `resolution · CC ... · size`; progress bar + `left` or `✓ Watched`; NEW pill from real state | Whole row button `Play/Resume/Replay`, ⋮ `Video options`; reads title → meta → progress |
| Sheet | `.scrim` + `.sheet` + `.sheet-head` + `handle` | 18 px top radius, max 86 % height, scrim dismiss; phone bottom sheet, tablet floating 430 px | `role=dialog`, labelled; close button 48 px |
| Context menu item | `.menu-item` (+ `.mi-sub`, `.mi-check`, `.danger`) | 50 px min; 24 px icon column; optional sub-label; check at right for sort selection | real buttons; destructive/danger isolated |
| Folder context menu | Folder header (cover/name/count) + Open folder + **Hide folder** | Hide is explicit only; never triggered by long-press; Undo snackbar restores | Explicit label + explanation sub-line |
| Video context menu | Video header + Resume/Play/Replay, Play from beginning (when resumable), Video details, Share | Approved B2 styling; no sorting inside; details sheet shows real folder/resolution/subtitles/duration/size/added | Same item semantics |
| Sort sheet | Global sort: Newest first, Oldest first, Name A–Z, Largest first, Longest first | Separate from item actions; applies to folders (stats-derived) and folder/search video lists; check on active | Buttons + check `Selected` |
| Snackbar | `.snackbar` + Undo | Explicit hide confirmation, Undo; auto-dismiss for non-action messages | `role=status` |
| Settings category row | `.cat-row` — icon tile, name/sub, chevron | 62 px min; compact list of 5 categories | Full width button, label includes subtitle text |
| Settings rows | `.set-card` > `.set-row` / `.cat-row` | 58–62 px min; icon tile 32–34 px; name 13.5–14 px, desc 11 px; theme segmented buttons; switches 46×28 in 58 px row | `role=switch`, `aria-checked`, theme buttons `aria-pressed`; no global metadata toggles |
| Theme card | `.theme-card` + `.theme-swatch` (light/dark accent) + check | 2-col phone / 4-col tablet; selected border 2 px accent + check | `aria-pressed`, label "<Name> colour theme" |
| Hidden folders row | `.hidden-row` + cover/name/meta + Show + Unhide all | Recovery only; empty state when none | Text buttons |
| Network URL panel | `.url-panel` > `.field` (#streamInput) + Play primary + Paste + hint/error | 46 px field, 44 px buttons; validation messages inline (`role=status`) | Labelled input, clear button, error text |
| StreamBoost panel | `.boost-panel` > rows + switches | StreamBoost switch (default off) with status line; Pro row gated by entitlement; premium shows Extended buffering + Disk cache switches | `role=switch`, `aria-checked`, status text with icon+words |
| Stream row | `.stream-row-wrap` > `.stream-open` + star + remove | 62 px min; play circle, title, `host · kind · time`; star 44 px toggle; remove 44 px | Labels for play/star/remove |
| Empty/error states | `.empty` / `.search-empty` | Icon tile 52 px, title 17 px, helper 12.5 px, action button | Clear heading + action |
| Playback mock (preserved) | `.player` — top band, seek row, 6-slot transport, drawer | Unchanged geometry/tokens; 16:9 video frame letterboxed in portrait, real still behind chrome; dark chrome only | Labelled icon buttons, slider role on seek |

Removed from the previous B2 prototype: Library tab/page, Continue watching rail, Recent videos on Home, mini-player, folder multi-select bar, combined Sort/Item sheet, global Show Hidden Folders toggle, Open Video File row, metadata toggles, stream rows inside Settings, serif/ledger styling.

## 4. Network + StreamBoost states (prototype)

- **Free entitlement:** StreamBoost optional toggle available; Pro row shows PRO badge, "Requires the existing Premium entitlement", Details → Pro sheet. No Pro toggles.
- **Premium entitlement (lab control):** Pro unlocks "Extended buffering" and "Disk cache" switches; status "Premium entitlement active". No pricing or buffer/cache numbers anywhere.
- **Pro sheet:** Extended buffering, Disk cache, existing premium entitlement, resource protection (stops buffering when playback stops; battery/data/RAM/storage), never-degrade-free rule, limits/pricing pending benchmarks, no zero-buffering guarantee. Internal class names are not shown in user-facing copy.
- Full architecture and entitlement mapping: `STREAMBOOST_ARCHITECTURE.md`.

## 5. Adaptive layout

- Breakpoint: tablet ≥ 600 dp content width (lab frame 1180×820) vs phone 390×844.
- Tablet: 84 px rail replaces bottom tabs; Home 4-column folder grid / 2-column list; Search/Settings/Appearance/Network max-width centred; Network Recent/Favourites two columns; sheets float right; selection bar not applicable.
- Phone: single column, bottom tabs; sheet bottom-anchored; network sections stack; 320–360 px small-screen rules reduce paddings/thumbnails/icon buttons while keeping ≥ 44–48 px touch targets.
- Lab host page is mobile-accessible: compact scrollable lab controls on ≤760 px, device fills remaining viewport; tablet preview scales to fit on narrow screens with a notice.

## 6. Future native Compose mapping (after owner approval only)

- Folder-only Home: group real MediaStore video buckets (`FolderIdentity`), use each folder's newest video thumbnail via existing `VideoThumbnail`/bounded `ThumbnailLoader`; show real count/size; no mock data.
- Context menus: one state path shared by `combinedClickable` long-press and ⋮ `IconButton`; explicit Hide uses `HiddenFoldersStore` + snackbar Undo; no hide in `onLongClick`.
- Three-tab scaffold + `NavigationRail` on ≥ 600 dp (`WindowSizeClass`/`BoxWithConstraints`); no Library destination.
- Settings: category list → sub-routes/sheets; Appearance persists `B2Prefs` theme + palette (Compose custom color tokens; keep approved player theme immutable); Hidden folders subpage uses `HiddenFoldersStore`.
- Network: persist real recent streams and favourites (sanitised via `UriSafety`), validate with existing `StreamLinks`/`UriSafety`, open `Player4Activity` with the existing intent/queue path; no new player chrome.
- StreamBoost: pure `StreamBoostPolicy` + `MonetizationBridge.state` gating per `STREAMBOOST_ARCHITECTURE.md`; no billing/SDK changes until owner approves and benchmarks define limits.
- Keep performance rules from `1c497ae`: precomputed resume points off main thread, bounded thumbnail decodes, stable Lazy keys/content types, no blur/glass, no per-frame allocations.

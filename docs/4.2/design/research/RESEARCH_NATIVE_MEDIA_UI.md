# Native Android media player UI/UX research

Input for the three SK Player 4.2 design concepts. Compiled from SK Player's own measurement/audit records (primary evidence) and general patterns observed across professional Android media apps. No third-party assets, fonts, icons or layouts are copied; every token used by the concepts is SK's own.

Evidence base in this repository (read-only for this pass):
- `docs/4.2/DESIGN_SYSTEM.md` — SK palette/geometry rules, measured reference values, contrast table.
- `docs/4.2/PLAYBACK_UI_SPEC.md` + `FINAL_DESIGN_REVIEW.md` — approved playback chrome (must be preserved).
- `docs/4.2/MEDIA_LIBRARY_SPEC.md` — toolbar, folder/file row measurements, view/sort/search model.
- `docs/4.2/PHASE2_UX_AUDIT.md` — 12 verified findings (F1–F12) on the current Home/Library build.
- `docs/4.2/ANDROID16_REGRESSION.md` — tested platform behaviour (permissions, PiP, notifications, file ops).
- `docs/4.2/MX_VS_SK_COMPARISON.md`, `LANDSCAPE_COMPARISON.md` — measured playback comparison (geometry only).

## 1. What mature native players do well

| App family | Pattern worth keeping | Pattern to avoid copying |
|---|---|---|
| Plex / Jellyfin | Media-first dark surfaces, “Continue watching” as first-class content, poster art carries colour; clear separation of library vs player. | Dense account/server chrome on a local-only app; hero carousels that push the library below the fold. |
| MX Player (measured reference) | 48 dp targets, 100×60 dp file thumbnails, six-slot transport row, 196 dp right drawer, fixed delays and scrims; geometry lives in `DESIGN_SYSTEM.md`. | Duplicate sheet toolbar, modal resume dialogs, tiny 9 sp overlay text. |
| VLC / Just Player / Next Player | Fast startup, file-first lists, minimal chrome, gesture-first playback, no account. | Pure utilitarian density leaves discoverability (sort, hidden folders, resume) weak. |
| Google TV / Netflix / Apple TV | Editorial hierarchy: one strong hero, calm rows, consistent card ratios, calm motion, scrims instead of boxes over video. | Autoplay trailers / branded motion noise; Serif+image hero without a strong typographic system. |
| YouTube mobile | Chips for filtering, bottom-sheet menus, persistent mini-player, predictable back stack. | Deep feed rabbit holes; visual density without a library model. |
| Kodi / Stremio | Folder- and metadata-led browsing for power users, compact tabular data, explicit sort controls. | Preference-tree settings exposed to everyone; outdated iconography and inconsistent spacing. |
| Android system surfaces | Material 3 adaptive panes (list/detail on ≥ 600 dp), 48 dp minimum, edge-to-edge insets, dynamic-type support, back-gesture expectations. | Default Material purple/dynamic colour blotting out a recognizable brand. |

## 2. Recurring UX principles

1. **Content first, chrome as a scrim.** Video frames, thumbnails and typography carry the interface; controls sit on quiet surfaces (already the approved playback rule: scrims 20 / 14 / 38 %).
2. **Continuity is the hero.** Resume data must live in one store (F1) and surface in three places: Home rail, folder row progress, player entry. A 4.2-aware mini-player closes the loop when background audio is on (F6).
3. **Two browsing modes, one library.** Browsing by folder is the default mental model for local files; browsing by “what’s next” is the Home model. They should agree on counts, sort and progress.
4. **Density is a choice, not an accident.** Phone rows 64–78 px depending on concept; tablet layouts use two panes or wider grids; metadata is tabular (timecodes, sizes, resolution).
5. **Destructive and hidden actions are explicit.** Long-press selects, never silently hides; Hide and Delete appear as labelled actions with confirmation/undo (F11).
6. **One obvious surface per job.** Search is a mode; sort lives with the list it affects (and inside folders, F4); Settings owns appearance, playback, library maintenance, network and About.
7. **Accessible by construction.** 48×48 dp minimum touch targets, 11 sp floor for overlay metadata, WCAG AA on all text tokens, focus-visible states, content descriptions, colour never the only signal, reduced-motion honoured.
8. **Performance is a visual property.** Flat fills and typography age better than blur/glass; fewer shadows and no always-on animation on list scrolling; keep Compose state stable and shelves Lazy.

## 3. SK Player identity constraints

- **Palette core:** BrandNavy `#060D18`, BrandPanel `#0D1A2B`, BrandBlue `#1768F5`, BrandCyan `#43B5FF`, BrandText `#F7FBFF`. Approved playback tokens (`#43B5FF`, `#9FB3C8`, `#3A4A5C`, `#FF6B6B`, `#57D9A3`) stay untouched.
- **Stage:** local, offline, no account. Settings copy reinforces “Offline local player”.
- **Voice:** quiet, precise, toolbox-like — not glossy streaming-service marketing.
- **Playback preservation:** the approved playback chrome geometry and tokens are not part of the redesign; concepts only define what surrounds playback (Library, Home, folders, search, selection, menus, Settings).
- **Android feasibility:** system fonts only (concept B's serif maps to built-in `serif`/Noto Serif; no bundled font); no runtime blur dependencies; tokens expressible as Compose `ColorScheme`/custom palette in `ui/theme`.

## 4. Anti-patterns explicitly rejected

- Purple/violet gradient bodies, glassmorphic cards, floating 3D blobs, generic “AI dashboard” placeholder stat cards.
- Everything-rounded pill overload; inconsistent 12/14/16/20/28 radii with no system.
- Mystery icon-only toolbars where labels matter (sort/search in folders), unlabelled overflow, hidden long-press-only features.
- 9–10 sp overlays, low-contrast grey on photo thumbnails, white text directly on bright gradients without scrim.
- Replacing the approved playback layout or adding decorative motion; dynamic wallpaper colour overriding brand tokens.

## 5. Translation into the three concepts

| Screen | All concepts must cover | Distinct expression |
|---|---|---|
| Home | Resume hero/continue row, folders entry, recently added, now-playing slot, search & settings actions | A = billboard over navy; B = serif masthead + bento; C = status strip + instrument rows |
| Library | Summary counts, folders + videos, sort/search, select mode entry | A = rounded folder cards; B = numbered ruled ledger; C = dense table-like list |
| Folder | Back, folder count/size, sort + search inside folder, rows with progress/options | Same component skeleton, each concept's radius/type/colour |
| Search | Live filter, recent chips, empty + no-results states | Rounded field (A/B) vs square mono field (C) |
| Selection | Count in header, 48 dp checkboxes, contextual bottom bar with labelled actions, Hide explicit | Accent-filled bar, ruled ledger, instrument toolbar |
| Menus | One sheet with Video options + Sort tabs; resume/play-from-start first; danger last | Handle radius, typography, separators per concept |
| Settings | Theme (light/dark), playback toggles, library maintenance, hidden folders, network, About version `4.2.0-preview` | Rounded cards vs ruled index vs instrument groups |
| Playback | **Preserved approved chrome** (not redesigned) | Same screen in every concept |
| Components | Tokens → buttons, chips, field, switch, row, progress, sheet, menu | One component CSS layer driven by 3 token sets |

## 5a. B2 refinement applied to Concept B after owner feedback

Owner feedback: Concept B's navigation/interaction structure is preferred, but its editorial catalogue look did not read as a professional Android video player. B2 keeps B's structure (bottom tabs / tablet rail, Home → continue → folders → recent, folder-first Library, one menu sheet with Video + Sort tabs, Settings sections) and replaces only the presentation layer:

- **Palette:** warm paper/teal/copper replaced by white/blue light (`#FFFFFF` / brand blue `#1768F5`) and charcoal/cyan dark (`#101418` / brand cyan `#43B5FF`) — SK's existing brand accent values extended to the library skin.
- **Type & hierarchy:** serif display, masthead, numbered ledger and dashboard stat cards removed; compact system-sans titles and section headers with a single accent.
- **Media-first signals:** realistic 16:9 video stills, duration overlays, resolution + `CC` subtitle metadata, resume progress + time-left, thumbnail play actions, and a 4.2-aware mini-player strip.
- **MX/VLC usability lessons applied (identity not copied):** tap-thumbnail-to-play media rows, fixed 16:9 thumbnail ratio, compact folder list with direct navigation, visible sort/search/select actions, minimal sheets, no catalogue-style chrome. SK's own identity: brand blue/cyan accents, compact SK wordmark, preserved approved playback interface and original SK icon set.


## 5b. Final owner corrections (2026-12-22)

After locking B2, the owner simplified the product structure: Home shows device video folders only (no Continue Watching, Recent Videos, mini-player or separate Library page); navigation is exactly Home / Network / Settings; folder long-press and three-dot open one explicit-action context menu (Hide never automatic) with sorting kept separate; Settings becomes compact categories with subpages (Appearance with B2 default + extra colour themes, Playback, Library, Hidden folders recovery, About); Network becomes a flagship URL Stream page with recents/favourites; SK StreamBoost adds optional smart buffering/reconnect and entitlement-gated Pro extended buffering + disk cache. See `B2_FINAL_CORRECTIONS.md` and `STREAMBOOST_ARCHITECTURE.md`.

## 6. Accessibility and performance checklist for the prototypes

- All interactive elements ≥ 44–48 px; phone top icons 48 px; selection bar icons 44+ px within a 48 px bar; primary rows ≥ 56 px.
- Body text ≥ 12 px in prototype scale; secondary/meta ≥ 10.5–11.5 px; no 9 sp overlays. AA contrast verified for token pairs listed in `components/COMPONENTS.md`.
- `:focus-visible` outline 2 px on all controls; `role`, `aria-label`, `aria-pressed`, `aria-checked` on icon buttons, switches and selection checkboxes.
- `prefers-reduced-motion` disables transitions; no auto-playing motion in the prototype.
- No external images/fonts/requests; all art is deterministic CSS gradients, all icons are original inline SVG.
- Prototype `?audit=1` mode performs an in-browser overflow check; all nine screens × 3 concepts × 2 themes × 2 devices were checked (0 layout-overflow findings at the measured viewports).

## 7. Sources

Local (primary):
- `docs/4.2/DESIGN_SYSTEM.md`, `PLAYBACK_UI_SPEC.md`, `MEDIA_LIBRARY_SPEC.md`, `PHASE2_UX_AUDIT.md`, `ANDROID16_REGRESSION.md`, `MX_VS_SK_COMPARISON.md`, `FINAL_DESIGN_REVIEW.md`.
- `app/src/main/java/com/skplayer/app/ui/theme/Theme.kt`, `ui/LibraryScreen.kt`, `ui/player4/DesignTokens.kt` (read-only review).
Standards/general references (design knowledge, no text copied):
- Material Design 3 adaptive layouts, accessibility and motion guidance; Android Media3/MediaSession notification patterns; WCAG 2.2 contrast and target-size guidance.

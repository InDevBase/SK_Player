# B2 final owner corrections — implemented in the interactive prototype

Date: 2026-12-22 · Status: **design review checkpoint — no Android application code changes**.
Approved identity: **B2 · Counterpoint refined** (locked at `c967c83`), refined further with the owner's final UI/UX corrections. Owner review is required before native implementation.

Hosted preview: **https://sk-preview.140-245-240-222.sslip.io/** (B2 Blue · dark default; 3 tabs).

## 1. Requirement → prototype implementation

### HOME
| Owner requirement | Implementation |
|---|---|
| Display video folders only | `Home` renders only real folders (mock library: Movies, Series, Downloads, Camera; hidden folders excluded unless restored). No other content blocks. |
| Remove Continue Watching, Recent Videos and mini-player | Removed from markup, JS and CSS; interaction suite asserts the Home screen text contains none of them. |
| Remove separate Library page | No Library tab, no library screen, no Library navigation action. Tab bar/rail has exactly Home, Network, Settings. Context-menu "Sort" remains global via the top-bar Sort control. |
| Keep SK Player logo, title, Search, Sort and View controls | Top bar: blue SK brandmark + "SK Player" title/subtitle, Search icon, Sort icon (opens global sort sheet), View icon (toggles grid/list folder layouts). No duplicate Settings/search actions elsewhere. |
| Use actual device video folders | Prototype uses the folder objects (name, count, size, 16:9 cover image) as the single Home dataset; native implementation will map MediaStore video buckets (documented in `CONCEPT_B2_REFINED.md` and `COMPONENTS.md`). |

### NAVIGATION
| Owner requirement | Implementation |
|---|---|
| Exactly three bottom tabs: Home, Network, Settings | Phone bottom bar and tablet rail each render exactly these 3 tabs; verified by automated assertions. |
| Remove duplicate navigation actions | Removed Settings icon from Home/Folder top bars (Settings has a tab), removed Network from Settings, removed separate Search tab (Search opens from Home/folder top bar with Back), removed Library tab/page. Folder top bar: Back, folder title, Sort, Search. |

### MENUS
| Owner requirement | Implementation |
|---|---|
| Folder long press and three-dot open the same context menu | Both call the same `openFolderMenu(id)` state path. Automated test opens via three-dot, closes, then simulates a 550 ms pointer long-press and asserts the same "Folder options" sheet with the same folder header. |
| Hide folder explicit; never hide automatically on long press | Long-press only opens the menu; folders remain visible until the explicit **Hide folder** row is tapped. Verified by tests (cabinet count unchanged after long press; snackbar + Undo after explicit hide). |
| Separate item actions from global sorting | Global Sort sheet ("Sort folders & videos", 5 sort keys) is opened only by top-bar Sort controls. Folder/video context menus contain only item actions; verified no sort options in item sheets and no item actions in Sort sheet. |
| Preserve approved video context menu styling | Video sheet keeps the approved B2 sheet: drag handle, "Video options" title + close, media header (thumbnail/title/meta), 50 px menu rows with icon column, Resume/Play/Replay + Play from beginning + Video details + Share + Rename + Hide folder + Delete (danger row, confirmation required). Folder sheet uses the identical styling with Open folder + Hide folder. |

### SETTINGS
| Owner requirement | Implementation |
|---|---|
| Compact category-based settings with separate subpages | Settings main is a compact 5-category list; each category opens a separate subpage with Back: Appearance, Playback, Library, Hidden folders, About. |
| Remove Open Video File and unnecessary metadata toggles | Removed "Open video file" row, Compact-metadata/Gesture-HUD style toggles and the global Show Hidden Folders toggle from Settings. Playback subpage keeps the restored Resume Playback and Auto Play Next controls plus the existing Background audio switch, with a note that player controls stay in the player. |
| Remove global Show Hidden Folders toggle | Removed from Settings and Library; no global toggle remains. |
| Retain hidden-folder recovery inside settings | Dedicated **Hidden folders** subpage lists hidden folders (sample: Private), with per-folder **Show** and **Unhide all folders**; confirmed by tests including hide → recover → undo. |
| Keep B2 as default theme | Default palette is B2 Blue in both light (brand blue `#1768F5`) and dark (brand cyan `#43B5FF`); landing URL opens B2 Blue · Dark. |
| Additional colour themes under Appearance | Appearance subpage offers B2 Blue (default), Emerald, Violet, Amber; each defines AA-checked light/dark accent values and changes only accent tokens. Live switch tested. |

### NETWORK
| Owner requirement | Implementation |
|---|---|
| Dedicated flagship Network Stream page | Own bottom tab; top bar "Network / Stream any link"; clean URL panel, StreamBoost panel, Recent streams and Favourites columns (two columns on tablet). |
| Simple URL input, paste and playback | Stream URL field with link icon/clear action, primary Play and Paste buttons, inline validation ("Enter a stream URL to play." / "Enter a valid http(s) or rtsp URL."). Paste fills from the simulated clipboard sample; Play opens the preserved approved playback interface with the stream title and adds it to Recent streams. |
| Recent streams and favourites | Recent list with play, favourite star, remove and Clear recents; Favourites list (independent store) with play/star toggle. Verified: play adds/reorders recent, remove works, Clear recents keeps favourites, playing from favourites re-adds to recents. |
| Preserve existing playback interface | Network Play and local library Play both use the same approved playback mock (top band 56 px, seek row 50 px, 6-slot transport 46 px, 196 px drawer, BrandNavy/AccentCyan tokens); tested controls, drawer, seek, play/pause, chrome toggle, back navigation. |

### SK STREAMBOOST
| Owner requirement | Implementation |
|---|---|
| Efficient standard streaming by default | StreamBoost switch defaults OFF; status copy states "Standard streaming by default — efficient, never artificially slowed." No throttling behaviour exists. |
| Optional StreamBoost toggle | Toggle works in prototype; when ON copy states adaptive buffering + automatic reconnect. No entitlement needed. |
| Smart adaptive buffering and automatic reconnect | Described as StreamBoost behaviour on Network page and in architecture doc; UI toggle only in prototype (native implementation later). |
| Extended buffering and disk caching under StreamBoost Pro | Pro row gated by the lab's **Entitlement** control (Free/Premium). Free: locked, "Requires the existing Premium entitlement" + Details opens Pro sheet. Premium: unlocks two real toggles (Extended buffering, Disk cache) and Pro status. No pricing or buffer numbers shown. |
| Integrate Pro with existing premium entitlement architecture | Architecture doc maps Pro to the existing `MonetizationBridge` / `Entitlement.ACTIVE` policy from `feat/4.1-monetization`; no new billing flow/SDK/account; pending/unknown/revoked never grant; branch untouched. |
| Protect battery, RAM, storage and mobile data; stop buffering when playback stops | Resource rules in architecture doc and Pro sheet/network fine print: active only during playback, stops buffering/reconnect/cache when playback stops, respects battery saver/metered/RAM/storage, app-private bounded cache with eviction. |
| Never deliberately degrade free streaming | Explicit product rule in prototype copy, Pro sheet and architecture doc. |
| Do not finalize pricing or buffer limits without benchmarks | No currency, price, buffer MB/time or cache limit values appear in UI or architecture; all limits marked pending benchmarks. |
| Do not promise zero buffering under all network conditions | Copy states StreamBoost improves resilience/reconnection and "no zero-buffering guarantee"; Pro sheet says it "cannot guarantee zero buffering on every network." |

## 2. Verification (live HTTPS preview)

- **Interaction suite:** `evidence/preview-verification.json` / `.log` — **117/117 checks passed** against `https://sk-preview.140-245-240-222.sslip.io/`. Covers 3-tab shell, folders-only Home, View toggle, Search, global Sort separation, folder/video context menus, three-dot + long-press parity, explicit Hide + Undo, hidden-folder recovery, Settings subpages + Appearance palettes, library clear history, local playback preservation, Network URL validation/paste/play, recents/favourites, StreamBoost free/premium states, Pro sheet copy checks (no pricing/zero-buffer promise, no internal class names), components board, mobile 360×640 & 320×568, tablet scale-to-fit, 0 JS errors, 0 external requests.
- **Layout audit:** `evidence/responsive-audit.log` — **384/384 states pass, 0 overflow issues**: 256 baseline (4 palettes × 2 themes × 2 devices × 16 screens), 8 premium-entitlement states, 36 small-screen 320×568 states, 84 host-page states across 320–1440 px.
- **Hosting evidence:** `evidence/hosting-verification.txt` — HTTPS/Let's Encrypt, headers/CSP, asset checks, 404 isolation probes, secret scan 0 matches, static-only deployment.
- **Previews:** 25 final PNGs in `previews/` (previous 48 concept previews archived in `previews/archive-pre-final/`); regenerate with `tools/generate_previews.sh`.

## 3. Artifacts / changed files

- `prototypes/index.html`, `prototypes/css/{tokens,app,b2}.css`, `prototypes/js/{data,icons,screens,screens-more,app}.js`, `prototypes/assets/thumbs/*` (8 local stills, credits unchanged in `THUMBNAIL_CREDITS.md`).
- `STREAMBOOST_ARCHITECTURE.md`, `B2_FINAL_CORRECTIONS.md`, updated `COMPONENTS.md`, `tokens.json`, `README.md`, `HOSTED_PREVIEW.md`, `CONCEPT_B2_REFINED.md`, research note.
- Tools: `tools/verify_preview.mjs`, `tools/audit_layout.mjs`, `tools/generate_previews.sh`.
- Evidence: `evidence/preview-verification.{json,log}`, `evidence/responsive-audit.log`, `evidence/hosting-verification.txt`.
- **No Android application code, Gradle configuration, stable release or Google Play configuration was modified.** Hiding/visibility in this design pass lives only in the prototype; native implementation waits for owner review.


## Final owner review follow-up (2026-12-23)

The owner asked for Resume Playback, Auto Play Next, Rename, Hide folder and Delete to be restored
with safe confirmation for destructive actions. The prototype was updated and re-verified live
(128/128 interaction checks, 384/384 layout states), and the approved B2 design was implemented
natively for the verified B2 checkpoint (see `../NATIVE_B2_CHECKPOINT.md`). StreamBoost engine and
Playback Rescue remain deferred to the next phase per the owner's stop instruction.

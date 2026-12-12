# SK Player 4.2 — media library specification

The library keeps SK Player's identity. It takes from MX Player only what was
measured and what improves navigation speed: row density, the tag chips, the per-row
overflow, and the sort keys a large collection needs.

## 1. What was measured in MX Player 3.7.1

| element | measurement | capture |
|---|---|---|
| toolbar | `Folders` title · search 126×126 px (48 dp) · View Menu 126×126 · overflow 105×126 | `01-welcome`, `Lib01` |
| content start | y = 210 px (80 dp) below the top of the screen | `01-welcome` |
| folder row | **72 dp** tall; folder icon **72 × 72 dp**; title 16.8 dp; sub-label `9 videos` 14.5 dp; count badge on the icon | `01-welcome` |
| file row | **78 dp** tall; thumbnail **100.5 × 59.8 dp** (16:9) at x = 14 dp; title at x = 123 dp; `SRT` chip; duration badge inside the thumb's bottom-right; `NEW` badge inside the thumb's top-left; per-row `more` button 40 × 38 dp | `02-folder-list`, `41-library-list` |
| selection | long-press → 24 dp check badge at the thumb's top-right + action bar with `Done` at 0,73–147,199 | `Lib08` |
| view menu | one panel, no OK: View Mode (All folders / Files / Folders) · Layout (List / Grid) · Sort (11 keys) · Fields | `Lib02` |
| sort keys | Title, Date, Played time, Status, Length, Size, Resolution, Path, Frame rate | `Lib02` |
| search | the toolbar becomes `EditText` "Search media files" with a magnifier | `Lib12` |
| resume | modal on opening: "Do you wish to resume from where you last stopped" + `START OVER` / `RESUME` + `Use by default` | `91-after-reset` |

## 2. SK Player 4.2 library layout

### 2.1 Toolbar (56 dp)

| slot | size | behaviour |
|---|---|---|
| back (folders root: none) | 56 × 56 dp | one level up; at root, closes the app |
| title | flexible, 18 dp from back | current folder name, or `Library`; long-press copies the path |
| search | 48 × 48 dp | expands the toolbar into a field (MX behaviour) |
| view menu | 48 × 48 dp | opens the **View panel** (§2.6) |
| sort | — | *inside* the view panel only (SK 4.1 fixed V01/V02 duplication; do not add a second entry point) |
| overflow | 48 × 48 dp target (40 dp icon column) | settings, hidden folders, refresh, About |

### 2.2 Folder row — 72 dp *(SK design value, provenance below)*

```
┌───────────────────────────────────────────────┐
│ [56 dp icon]⓷  Folder name                    │   72 dp row
│                 9 videos                       │
└───────────────────────────────────────────────┘
```
* Icon: **56 dp** rounded square (`BrandPanel`, 12 dp radius) with a folder glyph, at
  a 16 dp leading inset, vertically centred — 8 dp of air above and below inside the
  72 dp row. A **thumbnail mosaic** (up to 4 of its videos) replaces the glyph once a
  thumbnail cache exists.
* Title 15 sp/600, sub-label 12 sp `TextSecondary`, both starting 12 dp after the icon.
* Count badge **14 dp, overlapping the icon's top-trailing corner by 6 dp**, so it is
  anchored to the icon and never collides with the title; 10 sp/700, `BrandNavy` on
  `AccentCyan`, with a 2 dp `BrandNavy` ring so it reads on any thumbnail.
* Row divider is the last 1 dp of the row, inset to match the text column (not under
  the icon).

**Provenance (corrected in round 2).** The 72 dp row height is an **SK value**, not a
measured MX value: MX Player 3.7.1's library is a **folder grid**, so it has no list row
to measure. A pixel probe of `research/4.2-evidence/screens/41-library-list.png` finds
no stable 72 dp pitch (edges land at 45 / 43 / 54 / 40 / 42 / 39 dp). The earlier
"(measured MX)" label on this heading was unsupported and is withdrawn. The 56 dp icon
+ 14 dp badge is what the round-2 alignment pass settled on, verified in
`prototype/4.2/check.js` (icon inside the 72 dp row, badge inside the row bounds).
* Long-press → selection (§2.5). Tap → open.

### 2.3 File row — 78 dp *(SK design value, same provenance note as §2.2)*

```
┌───────────────────────────────────────────────┐
│ [16:9 thumb]  Name                     ⋮      │   78 dp
│  NEW / duration badge   SRT · 4K · 720p        │
│               ────── resume bar ──────         │   2 dp, only when > 0
└───────────────────────────────────────────────┘
```
* Thumbnail **100 × 60 dp**, 8 dp radius, at 14 dp from the edge; MediaStore thumb,
  generated off the main thread (`VideoThumbnail`, 4.1 rules kept: never on the
  composition thread).
* `NEW` badge (≤ 3 days old, MX-measured position: inside the thumb, top-left) —
  11 sp, `BrandNavy` text on `AccentCyan`.
* Duration badge inside the thumb, bottom-right, 11 sp, `TextPrimary` on 60 % black.
* Name 15 sp/500, one line, ellipsis; below it a chip row of measured facts:
  `SRT` / `ASS` (has subtitles), `4K`/`1080p`/`720p` (from MediaStore `WIDTH/HEIGHT`),
  `HEVC`/`AV1` (codec, only when not H.264).
* Resume bar: 2 dp line under the chips, `AccentCyan`, width = watched fraction. This
  is SK's own (MX shows a small corner mark instead); it is more legible at 78 dp.
* Per-row overflow `⋮` **40 × 38 dp** (measured MX) instead of long-press-only.

### 2.4 Grid layout

* 2 columns at 411 dp, 3 at ≥ 600 dp, 4 at ≥ 840 dp.
* Card = 16:9 thumbnail + 2 lines, 8 dp gap, 14 dp radius.
* Selection check badge at the top-right of the thumbnail (24 dp), as measured in MX.

### 2.5 Selection

* Long-press enters selection and selects the row; a tap toggles while in selection.
* Toolbar becomes an action bar: `Done` (56 dp), `N selected`, then actions:
  Play all, Share, Delete, Add to queue, (Rename when N = 1).
* Back exits selection before it exits the folder.

### 2.6 View panel (one panel, no OK button — measured)

| group | options |
|---|---|
| View mode | All folders · Files · Folders |
| Layout | List · Grid |
| Sort | Newest · Oldest · Name A–Z · **Played time** · **Resolution** · Length · Size · Path |
| Show | Hidden folders (switch) · Video duration · Resolution chip · Codec chip |

Every change applies immediately; the panel stays open (measured MX behaviour).
`Played time`, `Resolution` and `Path` are new in 4.2 (parity items L4).

> `Path` sorting matters for a media-server-shaped collection, and it is the only way
> to get "by season then episode" ordering without adding a metadata layer.

## 3. Resume behaviour

Measured MX behaviour: a modal prompt on open, with `Use by default`.

SK 4.2 (D-05):
* First time a partly watched file is opened → a **single** inline sheet: "Resume from
  12:32?" with `Resume`, `Start over`, and a `Don't ask again` checkbox.
* The answer is stored per file-class preference `resume_prompt` = `ask` / `always` /
  `never`; `always` resumes silently, `never` starts at 0 and keeps the resume bar.
* The library row always shows the resume bar, so the state is visible without a
  prompt.
* A finished file (≥ 95 % watched) never prompts; it starts at 0 and its resume bar is
  cleared (SK 3.5 rule `completed` marker).

## 4. Search

* Toolbar search expands to a field, autofocus, IME search action.
* Searches file names, folder names and (4.2) **chips**: `4k`, `hevc`, `sub`.
* Results are grouped `Folders (n)` then `Files (n)`; each row is the normal row.
* Empty state: "No results for '…'" plus the two most recent queries as chips.
* Back closes search and restores the list scroll position.

## 5. Hidden folders, refresh, empty and error states

| state | contract |
|---|---|
| hidden folders | a folder is hidden by name or by a `.nomedia`-like marker; the View panel's switch shows them dimmed at 40 % |
| refresh | pull-to-refresh; a failure shows an inline banner "Could not refresh: <typed reason>" with `Retry` (kept from 3.5 R08 / D-01…D-05), never a bare toast |
| empty library | icon + "No videos found" + `Refresh` + "Where to look" (opens the folder picker) |
| permission denied | "SK Player can't read this folder" + `Grant access` (per-folder isolation kept from 4.1) |
| huge library | 2,000+ videos: thumbnails loaded in a bounded LRU, resume lookups precomputed off-thread (4.1 `ResumeLookup` + `LibraryDerived`: 17.1 ms snapshot + 42.0 ms lookups on 2,000 items, measured in session 32) |

## 6. Monetisation (unchanged contract)

* **Exactly one** banner ad slot, in the library only, below the list, inside the
  navigation-bar inset.
* No ad in the folder view, the player, PiP, the notification or the lock screen.
* Lifetime Ad-Free removes the slot (banner space collapses to 0 dp, no blank band).
* No interstitials, no rewarded video, no "watch to unlock" — MX's own ad behaviour
  was not studied (no Play Services in the container) and copying it is explicitly
  out of scope.

## 7. What the library will **not** do

* No content carousels, no "continue watching" hero, no poster grid for local files.
* No sorting by "recommended" or anything that needs a server.
* No rename/delete without a confirmation sheet naming the file.
* No second sort control in the toolbar (the V01/V02 duplication fixed in 4.1 must not
  come back).

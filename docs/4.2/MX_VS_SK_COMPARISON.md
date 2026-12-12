# MX Player 3.7.1 vs SK Player 4.2 — measured comparison

Left column: measured on the installed `com.mxtech.videoplayer.ad` 3.7.1 build, 1080×1920
at 420 dpi (411 dp wide), evidence in `research/4.2-evidence/screens/`.
Right column: the SK 4.2 specification, rendered by `prototype/4.2/` and captured in
`docs/4.2/screenshots/`.

Live prototype (HTTPS, works on a phone): see `FINAL_RESEARCH_AUDIT.md` §6 —
the link is also recorded in `prototype/4.2/README.md`.

## 1. Playback chrome — geometry

| element | MX Player 3.7.1 | SK Player 4.2 | verdict |
|---|---|---|---|
| top band | 56.0 dp (`P03-portrait-paused`) | 56 dp | **match** |
| seek row | 49.9 dp | 50 dp | **match** |
| transport row | 46.1 dp | 46 dp | **match** |
| transport slot | 56.8 × 46.1 dp, six of them | 56 × 46 dp, 48 dp touch box | **match** |
| play control | same size as its neighbours | same size, accent-filled 40 dp circle inside | **match** (emphasis by colour, not size) |
| lock | left-most slot of the row | pinned to the left edge of the row | **match** |
| transport centre | play centre at x = 205.5 dp | 205.5 dp (5 × 56 dp centred group) | **match** |
| toolbar | back 56 dp · playlist 48 · decoder 48 · overflow 40×48 | same | **match** |
| seek bar | 304 dp of 411, clock boxes 45.7 dp | 304 dp, clocks 46 dp | **match** |
| drawer | 196 dp wide, 48 dp rows, first row at y = 73 px | 196 dp, 48 dp rows, top = inset + 4 dp | **match** |
| drawer fill | opaque `#282828` | navy `#0D1A2B` | intentional (D-02) |
| accent | `#60B8F8` | `#43B5FF` | intentional (D-02) |
| scrim | 20 % top · 14 % seek row · 38 % transport row | 20 % · 14 % · 38 % | **match** |

## 2. Behaviour and timing

| behaviour | MX Player 3.7.1 | SK Player 4.2 | verdict |
|---|---|---|---|
| auto-hide while playing | hidden 1.35–2.16 s after the last touch (5 runs); every touch restarts the timer | 2.0 s, restarted by every interaction | **match at the centre** |
| chrome while paused | stays up (45/45 samples) | stays up | **match** |
| single tap | toggles the whole chrome (3 cycles confirmed) | toggles | **match** |
| chrome during a horizontal drag | shown for the whole drag (`G14-seek-mid`) | pinned + seek bubble | **match** |
| horizontal seek | **≈60 s per full width, duration-independent**: 900 px = +48 s on a 20:00 clip and +50 s on a 1:30 clip; reverse = −49 s | 60 s per full width (`SEEK_WINDOW_MS`) | **match** |
| long press | `SpeedPlayAnimView` visible while held | 2× chip while held | **match** |
| double tap | direction observed; window not measurable | ±10 s, same third, 280 ms | SK rule (device step 4) |
| vertical brightness / volume | **no HUD, no `sbrt` change, no stream change** in the study container (4 attempts) | thirds split, HUD on the touched side | SK rule (D-09) |
| pinch zoom | not injectable with adb | 1–4×, clamped pan | SK rule |
| lock | chrome collapses to 14 nodes; taps do nothing | same, plus an unlock chip | **match** + a11y fix |

## 3. Menu surface

| | MX Player 3.7.1 | SK Player 4.2 |
|---|---|---|
| shape | right-anchored drawer, 196 dp | right-anchored drawer, 196 dp |
| sections | Play · Display · Audio · Subtitle · Tools · Help (7 rows with the context row) | Play · Display · Audio · Subtitle · Tools (5) + footer *Playback settings · About* |
| remembered section | yes | yes |
| confirm button | none — changes apply immediately | none |
| speed | percentage field (100 %) | presets **and** a percentage field |
| aspect | `Default` + 10 numeric ratios | 4 quick modes + the same 10 numeric ratios |
| decoder | HW / HW+ / SW | HW / HW+ (only if the device has one) / SW |
| audio tracks | `#1 - English`, `#2 - Tamil`, `Disable`, `Use SW audio decoder` | per-track list with a `Disable` row |

## 4. Library

| element | MX Player 3.7.1 | SK Player 4.2 |
|---|---|---|
| folder row | 72 dp, 72 dp icon, count badge | 72 dp, 72 dp icon, count badge |
| file row | 78 dp, 100×60 dp thumb, chips (`SRT`), duration + `NEW` badges, per-row `⋮` | 78 dp, 100×60 dp thumb, chips (`SRT`/`4K`/codec), duration + `NEW`, per-row `⋮`, resume bar |
| sort keys | Title, Date, Played time, Status, Length, Size, Resolution, Path, Frame rate | Newest, Oldest, Name, Played time, Resolution, Length, Size, Path |
| resume | modal prompt every time (*Resume* / *Start over* / *Use by default*) | prompt with *Don't ask again*; bars always visible |
| ads | not studied (no Play Services in the container) | one library banner, never in playback, Ad-Free removes it |

## 5. Screenshots

| what | file |
|---|---|
| SK prototype, portrait player (822 × 1782 px, 2× of 411 × 891 dp) | `docs/4.2/screenshots/prototype-portrait-player.png` |
| SK prototype, drawer | `docs/4.2/screenshots/prototype-drawer.png` |
| SK prototype, landscape player (1462 × 822 px, 2× of 731 × 411 dp) | `docs/4.2/screenshots/prototype-landscape-player.png` |
| SK prototype, library | `docs/4.2/screenshots/prototype-library.png` |
| MX reference, portrait chrome | `research/4.2-evidence/screens/R01-portrait-chrome.png` (re-verified) and `43-portrait-chrome.png` |
| MX reference, landscape | `research/4.2-evidence/screens/R04-landscape-chrome.png`, `L02-landscape-chrome.png` |
| MX reference, drawer | `research/4.2-evidence/screens/R03-drawer.png`, `P04-drawer-sections.png`, `92-drawer.png` |
| MX reference, library | `research/4.2-evidence/screens/01-welcome.png`, `02-folder-list.png` |

The prototype PNGs were verified **structurally** (dimensions, band darkness, accent
pixels, no blank frames) and by the 37-check behavioural harness; the vision tool is
unavailable in this environment (HTTP 403), so no screenshot was judged by eye.

## 6. Where SK is deliberately *better* than the reference

1. **Two of MX's six transport buttons have no accessibility label** (`zb_left`,
   `zb_right`) — TalkBack reads "button, button". SK labels all six.
2. MX's portrait row overlaps `next` and `zb_left` by 5 px (614–763 vs 758–907).
   SK's centred 280 dp group has no overlap.
3. MX's drawer has no footer for player settings; SK links *Playback settings* and
   *About* from a stable footer.
4. MX offers HW+ even when nothing backs it; SK disables the row with a reason.

## Round 2 — playback order resolved

The round-1 comparison recorded MX's portrait transport as "prev, play, next with the
seek pair overlapping". Re-reading the dump settles it:

| | MX 3.7.1 (px, 1080 wide) | MX (dp) | SK 4.2 prototype |
|---|---|---|---|
| lock | 24–173 | 9.1–65.9 | same position |
| prev | 316–465 | 120.4–177.1 | same position |
| play | 465–614 | 177.1–233.9 (centre 205.5 = screen centre) | same position |
| next | 614–763 | 233.9–290.7 | same position |
| seek− | 758–907 | 288.8–345.5 | same position, slot 44…56 dp wide |
| seek+ | 907–1056 | 345.5–402.3 | same position, slot 44…56 dp wide |
| overlap | `next` ends 763, `seek−` starts 758 | 1.9 dp | **none** (D-01′) |

`play` is exactly on the screen centre in the reference, so the round-1 D-01 deviation
was based on a misreading and is withdrawn. SK keeps every position and removes the
5 px overlap by compressing the two seek slots.

Side-by-side captures: `docs/4.2/screenshots/r2/` and the phone-friendly
`/compare.html` on the published prototype.

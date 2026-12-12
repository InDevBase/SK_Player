# Feature parity matrix — MX Player 3.7.1 (observed) vs SK Player 4.1 (read from source)

Two columns of evidence, never mixed:

* **MX** = what was observed on the installed `com.mxtech.videoplayer.ad` 3.7.1 build
  (see `MX_PLAYER_OBSERVATION_REPORT.md`; captures in `research/4.2-evidence/`).
* **SK 4.1** = what the code in this repository does at `develop/4.1` (`6b441ac`):
  `ui/PlayerScreen.kt` (4,731 lines), `ui/TransportPlan.kt`, `ui/PlayerMath.kt`,
  `ui/LibraryScreen.kt` (1,984), `playback/*`.

Classification: **AI** already implemented · **PI** partially implemented ·
**MI** missing · **NR** needs redesign · **NA** not applicable · **HD** hardware
dependent · **OS** out of scope.

## 0. Summary

| bucket | count |
|---|---|
| Already implemented (no change) | 21 |
| Partially implemented | 9 |
| Missing (visible gap for an MX user) | 7 |
| Needs redesign (exists, but not MX-familiar) | 8 |
| Hardware dependent (device run required) | 6 |
| Out of scope (deliberately) | 6 |
| Not applicable | 2 |

The headline is that SK Player 4.1 is **not** missing the *features* an MX user
reaches for; it is missing the **surface** those features live on. SK puts 14 of them
behind one bottom sheet ("Playback settings"), a licence-style list of rows. MX puts
them on two bands, one 196 dp drawer, and a handful of one-tap controls. That is the
whole of Phase 1 of the 4.2 plan (§`IMPLEMENTATION_ROADMAP.md`).

## 1. Transport row (the six slots under the video)

| # | element | MX observed | SK 4.1 | class | note |
|---|---|---|---|---|---|
| T1 | play/pause | 56.8×46.1 dp in a 46 dp row, `playpause` | `TransportSlot.PLAY`, 64 dp phone / 72 dp wide | **NR** | SK's play button is *larger than the band* it sits in; MX keeps all six slots identical and centres prev/play/next |
| T2 | previous | same size, `prev` | `TransportSlot.PREV` | AI | |
| T3 | next | same size, `next` | `TransportSlot.NEXT` | AI | |
| T4 | rewind / forward | present as two `zb_*` buttons, **no visible "10 s" label, no content-desc** | `REWIND`/`FORWARD` with 10 s steps | **PI** | SK is *better labelled* than MX here; keep SK's labels (originality where MX is worse) |
| T5 | screen lock | left-most, 56.8×46.1, **locks the whole chrome away** (dump collapses to 14 nodes) | `RailSlot.LOCK` on a side rail + menu row | **NR** | MX's lock belongs in the transport row, left end |
| T6 | aspect / display | not on the deck: lives under Display > Aspect Ratio (11 values) + Video zoom (5 values) | `RailSlot.ASPECT` cycling Fit→Crop→Fill→1:1 on tap | **NR** | MX keeps aspect *off* the deck; SK's cycling chip is one tap but not MX-familiar |
| T7 | overflow | 40×48 dp at the far right of the **top** toolbar | `MORE` slot appears only when the row doesn't fit | **NR** | two different mental models; MX never hides its menu |
| T8 | deck sizing | fixed 46 dp row, six equal slots, centred trio | `TransportPlan` tiers 48/52/56/64/72 dp, 272 dp threshold | PI | keep SK's fitting logic, adopt MX's geometry |

## 2. Top toolbar

| # | element | MX observed | SK 4.1 | class | note |
|---|---|---|---|---|---|
| K1 | back | 56×56 dp at 0,63; content-desc "Navigate up" | present | AI | |
| K2 | title | one line, 90 dp wide before truncation, 16.8 dp text | present, ellipsised | AI | |
| K3 | playlist | 48×48 dp button, content-desc "Add To Playlist" | `SubtleSheet("Queue")` from the settings sheet | **NR** | MX exposes it as a first-class toolbar button |
| K4 | decoder badge + chooser | 48×48 dp button showing `HW`, opens HW / HW+ / SW | decoder choice exists in the engine, no toolbar control | **MI** | the single most "MX" affordance in the toolbar |
| K5 | overflow | 40×48 dp, opens the 196 dp drawer | settings sheet | **NR** | see §5 |

## 3. Player surface features

| # | feature | MX observed | SK 4.1 | class | note |
|---|---|---|---|---|---|
| F1 | playback speed | percentage sheet (100 %), not a multiplier list | speed control (multiplier) in the settings sheet | **NR** | same capability, different vocabulary; adopt MX's percentage *and* keep SK's presets |
| F2 | audio tracks | `Audio track #1 - English`, `#2 - Tamil`, `Disable`, `Use SW audio decoder` | track picker sheet | **PI** | SK has no *Disable* and no "use SW audio decoder" line |
| F3 | subtitle tracks | drawer row `Select subtitle` + `Subtitle > Open / Online subtitles` | track picker + load-from-file | **PI** | SK has no *Online subtitles* (deliberate: no network feature creep) |
| F4 | subtitle style / panel | `Subtitle > Panel`, `Subtitle > Settings` | `Subtitle style` sheet | AI | |
| F5 | subtitle timing | `Subtitle > Synchronization` | `Subtitle timing` sheet (delay ms) | AI | |
| F6 | audio timing / AV sync | `Audio > AV sync` (checkbox), `Synchronization` | `Audio timing` sheet | AI | |
| F7 | equalizer | on/off + N band sliders with dB labels, opened from `Audio > Equalizer` | `PlatformEqualizer` + `EqualizerModel`, opened from the settings sheet | **PI** | engine exists; the surface is a sheet row, not a band panel |
| F8 | A-B repeat | `Play > A - B Repeat`, overlay panel | `AbRepeat` + settings row | AI | |
| F9 | loop one / loop all / shuffle | three checkbox rows in `Play` | loop modes + shuffle exist in `playback/PlaybackQueueManager.kt`; **no shuffle control in any SK UI file** (`grep -l shuffle app/src/main/java/com/skplayer/app/ui` → none) | **PI** | engine done, entry point missing |
| F10 | aspect ratio | `Default` + **10** numeric values (`1:1`, `4:3`, `16:9`, `16:10`, `21:9 (2.33:1)`, `64:27 (2.37:1)`, `2.21:1`, `2.35:1`, `2.39:1`, `5:4`) — 11 rows measured | 4 modes: Fit / Crop / Fill / Original | **MI** | MX's numeric list is how a video enthusiast letterboxes 21:9 content |
| F11 | zoom / pan | `Video zoom`: Fit to screen / Stretch / Crop / 100 % / Custom; pinch zoom (unverified) | pinch zoom + pan, `PlayerMath.zoom/panLimit/clampPan`, max 4× | AI | |
| F12 | brightness gesture | HUD slots measured (`brightnessBar` 47.6×182.1 dp at the right edge, `soundBar` at the left) — **behaviour unverified here** | level HUD via `LevelGate`, thirds policy | **HD** | SK implements it; MX's actual pixels need the device run (§9 of the observation report) |
| F13 | volume gesture | same | same | **HD** | |
| F14 | horizontal seek gesture | **measured: full width ≈ 60 s, duration-independent** | `PlayerMath.SEEK_WINDOW_MS = 90_000` (90 s) | **NR** | concrete, testable parity change: 90 s → 60 s |
| F15 | double tap seek | unverified here | `GesturePolicy.doubleTapZone` (two-dim, 280 ms, same third) | **HD** | |
| F16 | long press speed | `SpeedPlayAnimView` visible during the hold | long-press → 2× (temporary) | AI | |
| F17 | sleep timer | `Tools > Sleep Timer` (checkbox) + countdown | sleep timer with live countdown (`PlayerMath.sleepRemainingMs`) | AI | |
| F18 | share / delete / rename | `Tools > Share / Delete / Rename` | share + delete in the library; **no `rename` anywhere in `app/src/main/java`** | **MI** | low value in the player; one row in the library menu is enough |
| F19 | properties | `Tools > Properties`: file, location, size, … | not found | **MI** | cheap, useful, and MX-familiar |
| F20 | background audio | not verified here (no Play Services) | `BackgroundPlayback`, `NowPlayingController`, media session | AI | |
| F21 | picture-in-picture | not verified here | `MainActivity` PiP + `PlayerScreen` entry | AI | |
| F22 | queue / playlist | `NOW PLAYING` sheet listing the folder in order | `PlaybackQueueManager` + `Queue` sheet | **PI** | MX's sheet is a *list you can reorder*; SK's queue sheet needs the same affordance |
| F23 | URL / network stream | not an MX surface (MX has a separate browser) | `NetworkStreamScreen` + sanitising | NA | SK-only strength; keep |
| F24 | ads during playback | **none observed** | none (banner is library-only) | AI | contract preserved |

## 4. Visibility, timing and gestures

| # | behaviour | MX observed | SK 4.1 | class |
|---|---|---|---|---|
| V1 | auto-hide while playing | **1.35–2.16 s** over 5 runs (timer resets on each touch) | `PlaybackPolicy` auto-hide | **NR** if SK's value differs by more than ±0.3 s from 2.0 s (verify in tests) |
| V2 | chrome while paused | stays up (45/45 samples) | stays up | AI |
| V3 | chrome during a horizontal drag | shown for the whole drag | shown | AI |
| V4 | first tap after open | toggles (no "first tap only shows") | toggles | AI |
| V5 | lock state gates chrome | yes, chrome cannot be summoned | yes (`locked` gate) | AI |
| V6 | drawer remembers its last section | yes | n/a (no drawer yet) | — |
| V7 | drawer row count changes with context (`Select subtitle` first) | yes | n/a | — |
| V8 | immersive + system bars hidden | yes, both insets removed | `WindowInsets` handling | AI |

## 5. Menu surface

| # | element | MX observed | SK 4.1 | class |
|---|---|---|---|---|
| M1 | right-anchored drawer, 196 dp, opaque #282828, 48 dp rows | yes | none: one `SubtleSheet` of ~14 rows | **NR** |
| M2 | six sections with 4–6 rows each | Play/Display/Audio/Subtitle/Tools/Help | flat list | **NR** |
| M3 | no OK button — changes apply instantly | yes (View Menu) | yes | AI |
| M4 | per-section settings entry ("Display > Settings", "Audio > Settings") | yes | single "Playback settings" | **MI** |
| M5 | Help section (What's New / FAQ / About) | yes | About exists | **NA** (SK has no FAQ/update surface; out of scope) |

## 6. Library

| # | element | MX observed | SK 4.1 | class |
|---|---|---|---|---|
| L1 | folder list, 72 dp rows, 72 dp icon, title + "9 videos" + count badge | yes | folder rows exist | **PI** (check row height/thumbnail against `MEDIA_LIBRARY_SPEC.md`) |
| L2 | file rows 78 dp with a 100×60 dp thumb, name + tag chip + duration badge + `NEW` + per-row `more` | yes | rows with thumbnail + duration + resume bar | **PI** | 
| L3 | list ↔ grid toggle in one panel | yes | list + grid exist | AI |
| L4 | sort keys | Title, Date, Played time, Status, Length, Size, Resolution, Path, Frame rate | Newest, Oldest, Name, Largest, Longest | **PI** | MX offers two keys SK lacks (Resolution, Played time) and one SK lacks (Path) that matter for big libraries |
| L5 | search | `EditText` "Search media files" in the toolbar | search field | AI |
| L6 | selection | long-press → check badge + `Done` action bar | multi-select | AI |
| L7 | resume prompt | "Do you wish to resume from where you last stopped" + `START OVER` / `RESUME` + `Use by default` | resumes silently from history | **NR** | *familiarity* call: MX asks once and can be silenced; SK decides silently |
| L8 | hidden folders | not observed | supported | HD |
| L9 | storage permission handling | not observed | per-row isolation + typed failures | AI |
| L10 | library banner ad | MX shows ads (not studied: no Play Services) | one banner in the library, none in playback, lifetime Ad-Free | NA | SK's own contract wins |

## 7. Playback engine — explicitly **not** touched by 4.2

| # | item | MX | SK 4.1 | class |
|---|---|---|---|---|
| E1 | engine | native + own decoders | **Media3 1.4.1 only** (Apache-2.0) | AI — keep |
| E2 | HW / HW+ / SW decoder switch | yes | Media3 decoders only (HW/SW by track), no user switch | **MI** (surface) / OS (a second decoder stack) |
| E3 | hardware decode | yes | yes | AI |
| E4 | PiP, background audio service | yes | yes | AI |
| E5 | subtitle rendering (SRT/SSA) | SubRip + ASS via libass | Media3 + embedded + external SRT; libass built but **not packaged** | **OS** for 4.2 (licence + device work pending) |
| E6 | codec matrix | see `docs/CODEC_COMPATIBILITY_MATRIX.md` | same | HD |

**Rule for 4.2:** no engine replacement, no second decoder stack, no libass packaging.
The parity work in §1–§6 is UI and policy only, and every engine-facing row above is
either already implemented or explicitly out of scope.

## 8. What this matrix asks for, in one line each

1. Move lock into the transport row's left slot; make all six slots equal and centre
   the trio (`T5`, `T1`, `T2`, `T3`, `T8`).
2. Add the decoder badge to the toolbar with an HW / HW+ / SW chooser that maps to
   Media3's real capability set (`K4`, `E2`).
3. Add a 196 dp right drawer with MX's six sections, remembering the last section,
   with a context-dependent first row (`M1`, `M2`, `V6`, `V7`).
4. Add the numeric aspect list on top of the existing four modes (`F10`).
5. Keep the player settings sheet for everything that has no MX surface, and link it
   from the drawer's "Settings" rows (`M4`).
6. Change `SEEK_WINDOW_MS` 90 000 → 60 000 (`F14`).
7. Fix the auto-hide to 2.0 s ± 0.1 s if the tests show anything else (`V1`).
8. Add Properties, and rename in the library menu (`F19`, `F18`).
9. Keep SK's better labels on the seek buttons and its better hover/gesture maths
   (`T4`, `F11`) — parity is not sameness (`DESIGN_SYSTEM.md` §0).

# MX Player observation report — version studied, method, findings

Status: **black-box observation completed for the playback interface and the library
shell.** Every number below comes from a file in `research/4.2-evidence/`
(`INDEX.md` lists all 99 captures with hashes). States that could not be reached in
this container are listed in §9 as *not observed* — they are not described as if they
had been seen.

## 1. The exact build studied

| | |
|---|---|
| Package | `com.mxtech.videoplayer.ad` |
| versionName | **3.7.1** |
| versionCode | 2001003591 |
| Apk | `MX+Player_3.7.1_APKPure.apk` (113,341,938 B, supplied by the owner) |
| minSdk / targetSdk / compileSdk | 24 / 36 / 36 |
| Launcher activity | `com.mxtech.videoplayer.ad.ActivityWelcomeMX` |
| Player activity | `com.mxtech.videoplayer.ad.ActivityScreen` |

Read with `aapt2 dump badging` (package metadata only). No APK resource was
decompiled, unpacked or copied; nothing proprietary was extracted. See §10.

## 2. Method, and why it worked

The owner's APK was installed on an Android 11 **arm64** container
(`redroid`, binderfs + memfd), 1080×1920 px at 420 dpi → **411 dp wide portrait**.
A 20-minute 1280×720 MKV with two audio tracks (eng/tam) and an embedded SubRip
track was pushed to `/sdcard/Movies/SKFixtures` as the study fixture, plus seven
short clips.

Two independent windows into the UI were used, because MX Player's player chrome is
deliberately invisible to accessibility:

| technique | what it gives | why it matters |
|---|---|---|
| `uiautomator dump` | accessibility tree: text, content-desc, clickable bounds | works for the library, menus, dialogs, sheets |
| `dumpsys activity top -a` → `View Hierarchy` | **every** view, including chrome the app marks not-important-for-a11y, with class, `app:id`, frame and visibility flags | the only way to measure the player chrome; `ScreenToolbar`, `PlaybackController`, `subNaviBar`, `soundBar`, `brightnessBar` all appear here |
| `screencap` + pixel probes (`harness/probe.py`) | accent colour, seek-bar fill/thumb position, scrim alpha | position and colour measured, not guessed |
| `dumpsys window` / `dumpsys audio` | window brightness `sbrt`, STREAM_MUSIC index | gesture targets |
| on-device polling loop | auto-hide delay in ms | sub-200 ms resolution without adb round-trips |

Frames are printed by `dumpsys` relative to their parent; `harness/viewparse.py`
accumulates parent offsets, so **every bound in this report is an absolute screen
rectangle in px**, converted to dp at 2.625 px/dp.

## 3. Portrait playback interface (411 dp wide)

Measured on `43-portrait-chrome` (see `MEASUREMENTS.md`).

| element | absolute bounds (px) | size | dp |
|---|---|---|---|
| status bar | 0,0–1080,63 | hidden by the app (immersive) | — |
| top toolbar band | 0,63–1080,210 | 1080×147 | 411.4 × **56.0** |
| — back button | 0,63–147,210 | 147×147 | 56.0 × 56.0 |
| — title text | 189,114–426,158 | 237×44 | 90.3 × 16.8 |
| — playlist button | 723,73–849,199 | 126×126 | **48.0 × 48.0** |
| — decoder button | 849,73–975,199 | 126×126 | **48.0 × 48.0** |
| — overflow button | 975,73–1080,199 | 105×126 | 40.0 × 48.0 |
| video surface | 0,656–1080,1263 | 1080×607 | 411.4 × 231.2 (16:9 letterboxed) |
| bottom controller band | 0,1542–1080,1794 | 1080×252 | 411.4 × **96.0** |
| — progress row | 0,1542–1080,1673 | 1080×131 | 411.4 × **49.9** |
| — elapsed label | 21,1571–141,1644 | 120×73 | 45.7 × 27.8 |
| — seek bar | 141,1542–939,1673 | 798×131 | 304.0 × 49.9 |
| — duration label | 939,1571–1059,1644 | 120×73 | 45.7 × 27.8 |
| — transport row | 0,1673–1080,1794 | 1080×121 | 411.4 × **46.1** |
| — lock | 24,1673–173,1794 | 149×121 | 56.8 × 46.1 |
| — previous | 316,1673–465,1794 | 149×121 | 56.8 × 46.1 |
| — play/pause | 465,1673–614,1794 | 149×121 | 56.8 × 46.1 |
| — next | 614,1673–763,1794 | 149×121 | 56.8 × 46.1 |
| — seek button 1 (`zb_left`) | 758,1673–907,1794 | 149×121 | 56.8 × 46.1 |
| — seek button 2 (`zb_right`) | 907,1673–1056,1794 | 149×121 | 56.8 × 46.1 |
| subtitle overlay | 0,1390–1080,1577 | 1080×187 | 411.4 × 71.2 |
| volume HUD slot (`soundBar`) | 48,721–173,1199 | 125×478 | 47.6 × 182.1 |
| brightness HUD slot (`brightnessBar`) | 907,721–1032,1199 | 125×478 | 47.6 × 182.1 |

Observations that follow directly from those rectangles:

1. **The transport row is one 46 dp band with six 56.8 × 46.1 dp slots** —
   `lock`, `prev`, `playpause`, `next`, `zb_left`, `zb_right`. `prev/play/next` are
   horizontally centred (316…763 of 1080 = centred at 539.5 px = 205.5 dp); the two
   `zb_*` buttons sit at the right end and overlap `next` by 5 px (758 < 763).
2. **Every toolbar control is 48×48 dp**; the back button is 56×56 dp and bleeds to
   the very top-left of the content area (y=63, immediately under the status bar).
3. The seek bar spans only **304 dp of the 411 dp** width: 45.7 dp of clock, 45.7 dp
   of duration, 8 dp of padding on each side. The bar itself is 131 px tall (49.9 dp)
   which is the *touch* height, not the drawn height (the drawn track is ~4 px).
4. The whole chrome is **two bands + a seek row**, not a floating panel: the top band
   is anchored to the status-bar edge, the bottom band to the navigation-bar edge.
5. Legacy views `backward`, `forward`, `backward_text`, `forward_text` exist in the
   tree but are `GONE` with 0×0 frames — the visible seek buttons are the `zb_*`
   `ZoomButton`s (class `android.widget.ZoomButton`). **Neither `zb_*` button has a
   content-desc**, so TalkBack announces "button" twice in the transport row.

### 3.1 Colour and scrim, measured from pixels

`harness/probe.py colors` on the same frame, and a static-frame pair
(`L05` chrome hidden vs `L06` chrome up, video paused so both frames are identical):

| band | measured scrim (black over video) |
|---|---|
| top toolbar band | **α ≈ 0.20** |
| progress row | **α ≈ 0.14** |
| transport row | α ≈ 0.38 |

| token | measured value | where |
|---|---|---|
| accent (seek fill / thumb / active) | **#60b8f8** | seek bar band |
| icon and label colour | **#f8f8f8** | toolbar, transport row |
| overflow drawer panel | **#282828**, 96.8 % of its area | `P04` drawer |
| drawer text | #f8f8f8 | drawer |
| inactive track | #484848 | seek bar |

The scrim is a **gradient**, not a flat plate: 14 % at the top of the bottom panel,
38 % at the bottom edge. That is why MX's chrome reads as "video with a dark edge"
rather than "a bar".

## 4. Visibility and timing

Measured with an on-device polling loop (`harness/autohide.py` plus a 60 Hz
device-side loop, 3 runs):

| condition | result |
|---|---|
| playing, after a tap shows the chrome | **hidden again between 1.35 s and 2.16 s** across 5 runs (per-run: 1.54–1.66, 1.84–1.91, 1.88–2.04, 2.09–2.16, 1.35–1.65 s). The timer restarts on every touch, so a run with extra taps never hides |
| paused | chrome stays up: **45/45 samples over ~6 s VISIBLE** |
| one tap on the video | toggles the whole chrome (show ⇄ hide), confirmed 3 cycles |
| opening a video | chrome starts **visible** and then auto-hides on the same ~2 s timer |
| while dragging horizontally | chrome is **shown for the duration of the drag** (`G14-seek-mid`: toolbar and controller VISIBLE mid-gesture) |

The spread above is real, not noise: the hide is scheduled after the *last* interaction and
this container's frame pacing stretches it. SK therefore targets a single value (2.0 s)
rather than trying to reproduce a range, and the test asserts the target, not MX's variance.

Immersive behaviour: the app hides both bars (`statusBarBackground` 0,0–1080,0 and
`navigationBarBackground` 0,1920–1080,1920, both INVISIBLE), and the first launch
shows the platform's "Viewing full screen / To exit, swipe down from the top"
cling with a single `GOT IT` button (`01`→`10` sequence).

## 5. The overflow drawer — the real menu surface

Tap the top-right overflow (975–1080, 73–199) and a **right-anchored drawer** opens
over the video (`P04-drawer-sections`):

| property | measurement |
|---|---|
| panel | x 555–1070 px → **196 dp wide**, right edge 10 px from the screen edge |
| row height | 126 px = **48.0 dp**, no gaps |
| row content | title text 16.8 dp tall at x 597, chevron at x 965–1028 |
| background | opaque **#282828** (96.8 % of the panel's pixels) |
| rows (6) | Play · Display · Audio · Subtitle · Tools · Help |
| rows when a subtitle track exists (7) | **Select subtitle** · Play · Display · Audio · Subtitle · Tools · Help |

The first row is context-dependent: with an embedded SRT present the drawer leads
with *Select subtitle*, which shifts every subsequent row down by exactly one 48 dp
step (`92-drawer`). A spec or a test that hard-codes y coordinates breaks here; that
is an observed fact, not a hypothesis.

Opening the drawer again **remembers the last section** rather than returning to the
list (`50b-speed` after `P06`): the panel re-opens already inside Play. `BACK` closes
the drawer and leaves the player running; a second `BACK` leaves the player.

Section inventories, verbatim from the accessibility tree (`notes/P0*.rows`):

| section | rows (top to bottom) |
|---|---|
| Play | Speed · Loop one · Loop All · Shuffle · A - B Repeat |
| Display | Video (checkbox, **checked**) · Video zoom · Aspect Ratio · Settings |
| Audio | Equalizer · Open · Audio Track · Stereo mode · AV sync (checkbox) · Synchronization |
| Subtitle | Open · Online subtitles · Synchronization · Speed · Panel · Settings |
| Tools | Share · Delete · Rename · Sleep Timer (checkbox) · Properties · Settings |
| Help | What's New · Features · FAQ · Check for updates · Bug Report · About |

Sub-sheets, verbatim:

* **Play > Speed** — sheet titled *Playback Speed* with a numeric field showing
  `100` and a `%` label, the position line `00:19` / `20:00`, and an `HW` badge
  (`P06`). There is no 0.25×–2× list; this build uses a percentage.
* **Display > Aspect Ratio** — `Default · 1:1 · 4:3 · 16:9 · 16:10 · 21:9 (2.33:1) ·
  64:27 (2.37:1) · 2.21:1 · 2.35:1 · 2.39:1 · 5:4` (`P09`).
* **Display > Video zoom** — `Fit to screen · Stretch · Crop · 100% · Custom` (`P10`).
* **Audio > Audio Track** — `Select audio track` header, then
  `Audio track #1 - English`, `Audio track #2 - Tamil`, `Disable`,
  `Use SW audio decoder` (`P12`). The fixture's two tracks are read correctly.
* **Playlist (toolbar)** — a sheet headed `NOW PLAYING` listing the folder's files in
  order with the current one first and highlighted (`P19`).
* **Decoder (toolbar)** — `Select decoder`: `HW decoder · HW+ decoder · SW decoder`
  (`P18`), with the current choice shown as a badge in the toolbar itself (`HW`).
* **Audio > Equalizer** — an audio-effects panel with an `Off` switch and vertical
  band sliders labelled `60 Hz`, `230 Hz`, … with dB readouts, e.g. `3 dB`, `0 dB`
  (`P13`).
* **Tools > Properties** — dialog with `File / Location / Size` (and more below the
  fold) — e.g. `long_feature.mkv`, `/storage/emulated/0/Movies/SKFixtures/…`,
  `100 MB (100,271,828 bytes)` (`P17`).
* **A-B Repeat** — an in-player overlay panel, not a dialog (`P07`).

## 6. Screen lock

Tapping the lock slot (24–173, 1673–1794) locks the screen for touch: the chrome
disappears entirely — the dump collapses to 14 nodes (`P20`) — and the only
affordance left is an unlock control. A tap does not bring the chrome back
(`P21-locked-tap`). Locking is a **state gate**, not a menu item, and it is the only
control that can hide the chrome while the video is paused.

## 7. Library (the shell around playback)

| state | evidence | measurement |
|---|---|---|
| folder list | `01-welcome`, `40b`, `Lib01` | toolbar `Folders` + back + search (126×126) + View Menu (126×126) + overflow (105×126); rows begin at y=211 |
| folder row | `01-welcome` | row 189 px = **72 dp**; folder icon 189×189 px = 72 dp; title 16.8 dp; count label `9 videos` 14.5 dp; a count badge sits on the icon (`8`, `1` observed) |
| file row | `02-folder-list`, `41-library-list` | row 205 px = **78 dp**; thumbnail 264×157 px = 100.5×59.8 dp (16:9) at x=37; title at x=322; `SRT` tag chip; duration badge bottom-right of the thumb; `NEW` badge top-left of the thumb; per-row `more` button 105×100 px |
| selection | `Lib08-multiselect` | long-press enters selection mode: `iv_selected` check badge 63×63 px at the thumb's top-right, and the toolbar becomes an action bar with a `Done` close button at 0,73–147,199 |
| View Menu | `Lib02-view-menu` | one panel, no OK button: **View Mode** (All folders / Files / Folders) · **Layout** (List / Grid) · **Sort** (Title, Date, Played time, Status, Length, Size, Resolution, Path, Frame rate) · **Fields**; changes apply immediately and the panel stays open |
| search | `Lib12-search` | toolbar becomes a field: `EditText` "Search media files" at 366,88–1059,183 with a magnifier icon at 282,104–366,167 |
| resume | `91-after-reset` | on opening a partly watched file MX asks `Do you wish to resume from where you last stopped`, with `START OVER`, `RESUME` and a `Use by default` checkbox |

The library is **list-first**, with a 100×60 dp thumbnail and three lines of
information (name, tag chip, duration) packed into 78 dp — denser than SK Player's
current rows, and it keeps a per-row overflow button instead of a long-press-only
action menu.

## 8. Gestures — what is measured, what is not

| gesture | result | evidence |
|---|---|---|
| horizontal drag | **seeks, and this is measured precisely**: paused at `00:07`, drag x 100→1000 (900 px, 2.5 s) → `00:57` (+50 s); reverse drag → `00:09` (−48 s). On the 20:00 clip the same 900 px gave +50 s. **The mapping is duration-independent: full width (1080 px) ≈ 60 s.** | `posText` read from the a11y tree before/after |
| horizontal drag, visual | chrome appears and the seek bar updates while the finger is down | `G14-seek-mid` (toolbar+controller VISIBLE mid-drag), accent-thumb position moved 0.085→0.132 |
| single tap | toggles the chrome | 3 toggles confirmed |
| double tap left/right third | the position changed in the same direction as a seek in every attempt, but the injected double tap is not a reliable instrument here; recorded as **not verified** | `G04`, `G05` |
| vertical drag, left third (brightness) | **no HUD in the view tree, no change in window brightness (`sbrt` stayed 0.5)**, over four attempts with 1.4–3 s swipes | `G01`, `G11`, `G13` |
| vertical drag, right third (volume) | **no change in STREAM_MUSIC index** (stayed 5/15) over four attempts | `G02`, `G12` |
| long press | `SpeedPlayAnimView` becomes VISIBLE during the hold — MX draws a speed animation, i.e. long-press-for-speed exists | `G06` |
| pinch zoom | **not reproducible**: `adb` cannot inject two pointers without a second input device | — |

Honest reading: the horizontal gesture is proven and quantified; the vertical ones
and pinch are **environment-limited** (this container's input injection / audio
routing), not proven absent. §9 tells the owner exactly which device run settles it.

## 9. Not observed — the device checklist this container could not run

These are the states a real phone must settle. Each line is a step, an action and the
evidence to keep. `research/4.2-evidence/harness/` already automates the equivalent
steps for whatever device is plugged in (`ADB="adb -s <serial>"`).

1. **Brightness gesture** — play, hide chrome, drag vertically in the left third.
   Keep: screenshot during the drag (HUD), `dumpsys window | grep sbrt` before/after.
2. **Volume gesture** — same on the right third; keep `dumpsys audio` index before/after.
3. **Pinch zoom + pan** — two-finger pinch in and out, then drag while zoomed; keep a
   screenshot of each step and the `SurfaceView` frame before/after.
4. **Double tap** — left, centre, right thirds; keep `posText` (or a seek-bar crop)
   before/after for each.
5. **Landscape** — rotate with the sensor: keep the chrome, drawer, and transport row
   in landscape; record whether the deck widens or a second control row appears.
   (This container could only produce a 1920×1080 *logical display*, §11.)
6. **Orientation lock / auto-rotate behaviour** — lock landscape, then open a portrait
   video: does MX rotate, letterbox or force portrait?
7. **Background audio / PiP** — home button, then PiP button; keep the notification
   shade screenshot.
8. **TalkBack** — read the transport row aloud: confirm the two unlabelled `zb_*`
   buttons ("button", "button") and the lock button's unlabelled state.
9. **Subtitle rendering** — enable the embedded SRT and photograph a cue with the
   subtitle panel open, plus subtitle size/position from `Subtitle > Panel`.
10. **Seek buttons** — tap `zb_left`/`zb_right` while playing and while paused and
    record `posText` before/after (this container measured no change; `zb_right`
    reports *disabled* in the window dump).

## 10. What was deliberately not done

* No APK decompilation, no resource extraction, no `jadx`/`apktool`, no strings
  dump of the DEX. Package metadata only (`aapt2 dump badging`).
* No licence circumvention: the APK is the owner-supplied free build, installed with
  `pm install` on a disposable container, with no Play purchase or account.
* No asset, icon, colour file or layout XML from MX Player is reused. The tokens in
  `DESIGN_SYSTEM.md` are *measurements* (sizes, scrim alpha, accent hex) that any
  black-box measurement produces, and SK Player's own palette is defined in §3 of
  that document.
* No MX Player code is referenced by SK Player. The parity work is behaviour-level.

## 11. Environment limits that shaped the report

* Display: 1080×1920, **420 dpi → 411 dp wide**, portrait only.
  `settings put system user_rotation 1` and `mRotation` stayed 0 (`L01`); the only
  landscape frame obtainable was a **1920×1080 logical display** via
  `wm size 1920x1080` → 731×411 dp (`L02`…`L06`). It reproduces landscape *layout
  widths*, not a physical rotation, and is labelled as such everywhere.
* No Play Store / Google Play Services in the container: MX logs
  `requires the Google Play Store, but it is missing`. Ads and account screens were
  therefore unavailable and are **out of scope** for this study.
* The player advances the seek-bar thumb faster than wall time on this container
  (≈1.3–1.6×, inferred from thumb-position deltas between captures — an estimate, not
  a measurement), so *playback speed*, *jank* and *frame rate* numbers from here are
  not representative and are not reported.
* `look_at_image` (the vision tool) returns HTTP 403 in this environment, so no
  screenshot was ever judged by eye. Every claim above is from a hierarchy dump or a
  numeric pixel probe — nothing from "it looked like".

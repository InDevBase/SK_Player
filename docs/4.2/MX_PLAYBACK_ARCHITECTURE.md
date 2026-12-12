# MX Player 3.7.1 — playback architecture as measured

This document is the evidence base for the SK Player 4.2 playback rebuild. It records
what the reference player *is*, not what it looks like: the view hierarchy, the layout
rules, the visibility state machine, the gesture resolution and the orientation
handling. Every number below was read from the runtime, not from an article.

**Method.** The reference app (`com.mxtech.videoplayer.ad`, versionCode 2001003591) was
driven on an Android 11 arm64 container at 1080 × 1920 px / 420 dpi (411.4 × 731.4 dp)
through `adb`, and each state was captured three ways:

| artifact | command | what it proves |
|---|---|---|
| screenshot | `adb exec-out screencap -p` | what the user sees |
| full view hierarchy | `adb shell dumpsys activity top -a` + `viewparse.py` | class names, resource ids, bounds, visibility of **every** view, including custom ones |
| accessibility tree | `uiautomator dump` + `uiparse.py` | text, checkable state, dialog rows |

Landscape is a logical display (`wm size 1920x1080`, 731.4 × 411.4 dp): the container
has no sensor, so `settings put system user_rotation 1` does not rotate it. This is
recorded as a limitation, not presented as sensor rotation.

**Evidence**: `research/4.2-evidence/arch/` — 32 captures
(`A01…A24` portrait, `B01…B08` landscape, `C01…C16` dialogs), each with
`screens/<name>.png`, `notes/<name>.dumpsys.txt`, `trees/<name>.viewall.txt` and
`trees/<name>.a11y.txt`; index in `manifest-arch.tsv` / `manifest-arch2.tsv`.

**Licensing.** Only runtime inspection was performed. No MX Player code, resource,
font or asset was extracted or reused, and nothing was decompiled; the class names
below are what Android's own view dump reports for a running process.

---

## 1. The player's component hierarchy (portrait, chrome up)

From `trees/A01-portrait-chrome.viewall.txt` (px at 1080 wide; ÷2.625 = dp):

```
ActivityScreen$TopLayout            top_layout            0,0-1080,1920   VISIBLE
├── SurfaceView                     surfaceView           0,0-1080,1920   VISIBLE   ← video
├── RelativeLayout                  systemWindowFittable  0,0-1080,1920   VISIBLE
│   ├── SubView                     subtitleView          0,1733-1080,1920 VISIBLE  ← text renderer
│   ├── ScreenToolbar               toolbar               0,63-1080,210    GONE→VISIBLE
│   │   ├── AppCompatImageButton    (back)                0,63-147,210     56 dp
│   │   ├── AppCompatTextView       (title)               189,114-426,158
│   │   └── ActionMenuView                                723,63-1080,210
│   │       ├── ActionMenuItemView  playlist              723,73-849,199   48 dp
│   │       ├── ActionMenuItemView  decoder               849,73-975,199   48 dp
│   │       └── zg                  (overflow)            975,73-1080,199  40 dp
│   ├── ActivityScreen$UILayout      ui_layout            0,0-1080,1920   VISIBLE
│   │   ├── PlaybackController       controller           0,1668-1080,1920
│   │   │   ├── LinearLayout         progressPanel        0,1542-1080,1673  50 dp
│   │   │   │   ├── TextView         posText              21,1542-141,1673
│   │   │   │   ├── BookmarkSeekBar  progressBar          141,1542-939,1673
│   │   │   │   └── TextView         durationText         939,1542-1059,1673
│   │   │   └── RelativeLayout       subNaviBar           0,1673-1080,1794  46 dp
│   │   │       ├── ImageButton      lock                 24-173
│   │   │       ├── ImageButton      prev                 316-465
│   │   │       ├── ImageButton      playpause            465-614
│   │   │       ├── ImageButton      next                 614-763
│   │   │       ├── ZoomButton       zb_left              758-907   (seek back)
│   │   │       └── ZoomButton       zb_right             907-1056  (seek forward)
│   │   ├── SoundBar                 soundBar             48,721-173,1199   INVISIBLE
│   │   │   ├── ProgressBar          bar                  104,816-116,1163
│   │   │   └── ImageView            iv_sound             80,1103-140,1163
│   │   └── BrightnessBar            brightnessBar        907,721-1032,1199 INVISIBLE
│   │       ├── ProgressBar          bar                  963,816-975,1163
│   │       └── ImageView            (sun)                939,1103-999,1163
│   ├── ViewStub                     player_right_menu_root  (the drawer, inflated on demand)
│   ├── ViewStub                     tap_seek_view_stub      (seek HUD, inflated on drag)
│   └── ViewStub                     ad_recommendation / vs_bottom_ad / supremeContainer
```

Three things matter for a reimplementation:

1. **The video is a `SurfaceView` filling the window**; every piece of chrome is a
   sibling drawn on top. There is no single "controls container" that animates — each
   band is its own view that is shown or hidden.
2. **The chrome is two bands plus a drawer.** `progressPanel` (50 dp) and `subNaviBar`
   (46 dp) stack directly on top of each other at the bottom; `ScreenToolbar` (56 dp)
   sits at the top. Nothing else is persistent.
3. **Gesture feedback is not in the view hierarchy** for seek and lock: those are drawn
   on a custom canvas (`tap_seek_view_stub` inflates a view, but the tree stays empty
   for the seek bubble; a locked screen exposes no a11y nodes at all). Volume and
   brightness *are* real views (`SoundBar`, `BrightnessBar`), which is why their
   geometry is measurable and the seek bubble's is not.

## 2. Layout rules

### 2.1 Vertical rhythm

| band | portrait (dp) | landscape (dp) | evidence |
|---|---|---|---|
| status-bar inset | 24 (63 px) | 24 | `A01`, `B01` |
| toolbar | **56** (147 px) | **48** (126 px) | `A01` 0,63-1080,210 · `B01` 0,63-1920,189 |
| progress row | **50** (131 px) | **50** | `A01` 1542-1673 · `B01` 702-833 |
| transport row | **46** (121 px) | **46** | `A01` 1673-1794 · `B01` 833-954 |
| navigation-bar inset | 48 (126 px) | 48 | `A01` ends at 1794 of 1920 · `B01` 954 of 1080 |

The bands are **identical in both orientations** except the toolbar, which loses 8 dp in
landscape. The whole stack is anchored to the bottom: in a paused player, where the
system bars are hidden, the same stack ends at the true bottom of the screen
(`A03`: 1668-1920; `B03`: 828-1080). **The chrome follows the system insets.**

### 2.2 Horizontal rule of the transport row — the single most important finding

| slot | portrait px | portrait dp | landscape px | landscape dp |
|---|---|---|---|---|
| lock | 24–173 | 56.8, **inset 9.1 from the left** | 24–173 | 56.8, same inset |
| prev | 316–465 | 56.8 | 556–825 | **102.5** |
| play | 465–614 | 56.8, centre at **539.5** | 825–1094 | 102.5, centre at **959.5** |
| next | 614–763 | 56.8 | 1094–1363 | 102.5 |
| seek− | 758–907 | 56.8 | 1598–1747 | 56.8, **right inset 9.1** |
| seek+ | 907–1056 | 56.8 | 1747–1896 | 56.8 |

* The screen is 1080 px wide in portrait and 1920 px in landscape; **play is at the
  exact centre in both** (539.5 / 959.5).
* The lock is pinned to the left edge; the two seek buttons are pinned to the right edge.
* The trio `prev / play / next` is *wider* in landscape (102.5 dp per slot) — the same
  three controls simply get more room.
* **`next` ends at 763 px and `seek−` starts at 758 px: the reference overlaps its own
  controls by 5 px.** That is a fact about the reference, not a recommendation.

### 2.3 Seek row

| element | portrait | landscape |
|---|---|---|
| `posText` | 21–141 (45.7 dp), text right-aligned | 21–141 |
| `progressBar` | 141–939 (304 dp) | 141–1779 (**624 dp**) |
| `durationText` | 939–1059 (45.7 dp) | 1779–1899 |

The clock boxes keep a constant 45.7 dp; the bar takes every remaining pixel, so only
the bar grows with the screen.

### 2.4 Subtitle placement (measured, not guessed)

| chrome | `SubText` bounds | meaning |
|---|---|---|
| visible | `0,1390-1080,1542` (`A24`) | the subtitle box ends exactly where `progressPanel` begins |
| hidden | `0,1733-1080,1885` (`A01`) | it drops to 35 px above the bottom, and the safe area grows |

The text column is inset to `94…986` (36 dp) inside the full-width box. So the subtitle
is **anchored above the chrome while the chrome is up, and re-anchors to the bottom when
it hides** — a two-state rule, not a fade.

### 2.5 Drawer (the menu surface)

`uiautomator` on `P04-drawer-sections` / `A04`:

* panel x **555–1070 px** → **196 dp wide**, 10 px from the right edge
* rows are **126 px = 48 dp** tall, starting at y = 63 px (the status-bar inset), i.e. the
  panel covers the toolbar's right side instead of hanging below it
* root rows in order: `Select subtitle` (contextual, appears when a track exists),
  `Play`, `Display`, `Audio`, `Subtitle`, `Tools`, `Help`
* section rows (measured by opening each section, `manifest-arch.tsv` + `C0x`):

| section | rows in order |
|---|---|
| Play | Speed · Loop one · Loop All · Shuffle · A - B Repeat |
| Display | Video (checkbox) · Video zoom · Aspect Ratio · Settings |
| Audio | Equalizer · Open · Audio Track · Stereo mode · AV sync · Synchronization |
| Subtitle | Open · Online subtitles · Synchronization · Speed · Panel · Settings |
| Tools | Share · Delete · Rename · Sleep Timer · Properties · Settings |

Nothing else exists in the drawer. There is **no Decoder row, no Orientation row, no
"Aspect ratio ▸" submenu and no OK button**; changes apply on tap.

## 3. Visibility state machine

Measured transitions (`A01`–`A03`, `A18`, `G0x`, plus the earlier timing study):

```
                 tap / any interaction
   ┌────────────── CHROME VISIBLE ◄────────────────┐
   │                   │                          │
   │    playing & 2 s  │  paused: never hides     │  tap
   ▼                   ▼                          │
 CHROME HIDDEN      (stays visible)               │
   │                                              │
   │  tap                                         │
   └──────────────────────────────────────────────┘

   lock  ──► LOCKED (chrome hidden, only the unlock chip; every gesture swallowed)
   unlock ──► CHROME VISIBLE
```

* Auto-hide: **1.35 – 2.16 s over five runs** (earlier session, `autohide.py`), i.e. ~2 s.
* The chrome **never** hides while paused (`A03`, `B03`).
* The drawer, the dialogs and an active drag all suspend the hide: `A04`…`A17` are all
  captured with the chrome still up long after 2 s.
* Entering landscape re-runs the layout but not the visibility: chrome state survives a
  rotation.

## 4. Gesture resolution

| gesture | result | evidence |
|---|---|---|
| tap | toggle chrome | `A01` ↔ `A02` |
| double tap left / right | −10 s / +10 s with a side ripple | `G04`, `G05` |
| horizontal drag | scrub, **60 s per full screen width, duration independent** | `G03`, `A20`: 900 px ≈ +48 s on a 20:00 clip and +50 s on a 8:00 clip |
| vertical drag, left third | brightness, `BrightnessBar` on the **right edge** of the screen | `A21`, `G01`: bar x 907–1032 |
| vertical drag, right third | volume, `SoundBar` on the **left edge** | `A22`, `G02`: bar x 48–173 |
| long press | temporary 2× while held | `G06`, `A23` |
| two fingers | pinch zoom, then drag to pan | not injectable via `adb`; the drawable state (`A09` Video zoom) is the only record |
| lock | every touch is swallowed; only the unlock chip reacts | `A18`, `A19`, `C12`, `C13` |

The two HUDs are 47.6 × 182 dp boxes with a 4.6 dp bar, vertically centred (y 721–1199,
centre 960 = screen centre) and inset 18.3 dp from the screen edge.

**Side mapping is the opposite of the intuitive one** and is easy to get wrong: the
*brightness* bar is drawn on the **right**, the *volume* bar on the **left**.

## 5. Orientation handling

`B01`–`B08` (1920 × 1080):

* the toolbar shrinks 56 → 48 dp and its `ActionMenuView` grows from three items
  (playlist, decoder, overflow) to **five** (playlist, decoder, **caption**,
  **audio**, overflow) — i.e. landscape exposes subtitle and audio shortcuts that
  portrait keeps in the drawer;
* the progress row and transport row keep their heights and their anchors (play still on
  the centre, lock still left, seek pair still right), and the trio widens to 102.5 dp;
* the drawer keeps its 196 dp width and its rows;
* the seek bar grows from 304 dp to 624 dp because the clock boxes stay fixed;
* the chrome still sits above the system navigation bar (48 dp), so the transport row
  ends 126 px above the physical bottom.

## 6. Dialogs (measured layout)

| dialog | structure | evidence |
|---|---|---|
| Aspect Ratio | full-width dialog, title + **12 ratio rows at 48 dp** (`Default, 1:1, 4:3, 16:9, 16:10, 21:9 (2.33:1), 64:27 (2.37:1), 2.21:1, 2.35:1, 2.39:1, 5:4, Custom`) + footer checkbox `Apply to all videos` | `A08` |
| Video zoom | title + 5 rows: `Fit to screen, Stretch, Crop, 100%, Custom` | `A09` |
| Audio track | `Select audio track`, one row per track with a check mark, `Disable`, footer checkbox `Use SW audio decoder` | `C05` |
| Playback speed | bottom-anchored control with `−` / `+`, the percentage and a close button, not a modal | `C02` |
| Properties | name/value rows: File, Location, Size, Date, … | `C11` |
| Settings | full screen list: `List, Player, Decoder, Audio, Subtitle, General, Development` | `C09` |
| Tools | Share, Delete, Rename, Sleep Timer, Properties, Settings | `C08` |

## 7. What the reference does *not* have

Measured absence matters as much as presence, because inventing these is exactly what
makes a rebuild feel unfamiliar:

* no floating centre play button, no enlarged play button, no accent-filled control —
  all six transport slots are the same 56.8 dp and the icons are plain glyphs;
* no "orientation" row in Display (rotation is a system setting and a gesture);
* no decoder row in Display (the decoder is a badge in the toolbar);
* no OK/Apply button in the drawer or in the ratio list beyond the footer checkbox;
* no settings sheet with a second copy of the playback options: Settings is a full
  screen with seven sections.

## 8. Limits of this evidence

1. **No sensor rotation.** Landscape is a logical display; a real device adds the
   rotation animation and cutout insets that are reserved here but not measured.
2. **Pinch zoom and the locked overlay are canvas-drawn**, so their internal geometry is
   not in the hierarchy and is not claimed here.
3. **Seek HUD geometry is not measurable** for the same reason; its existence and its
   behaviour (live preview while dragging) are.
4. **No physical-device timing.** Decode pacing, HDR, PiP and TalkBack speech were not
   observed.

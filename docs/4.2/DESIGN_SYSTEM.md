# SK Player 4.2 — design system

This is SK Player's own system. MX Player's measurements are used as *geometry and
behaviour reference*, never as assets: no MX colour file, icon, font, drawable or
layout is copied, and every token below is either SK's existing brand value or a
number this study measured on screen.

## 0. The three rules

1. **Familiar where it is muscle memory.** Positions, sizes and timing of the six
   transport slots, the two bands, the drawer and the seek gesture follow the
   measured MX values (documented per token).
2. **Original where MX is weak.** SK keeps its own palette, its own icons, its own
   labelled seek buttons, and its stricter gesture maths (two-dimensional double-tap,
   clamped pan, finite-value guards). Parity is not sameness.
3. **Nothing decorative.** No gradients on buttons, no glow, no animated backgrounds.
   The video is the interface; the chrome is a scrim with icons on it.

## 1. Colour

SK's brand (`ui/theme/Theme.kt`) with the player's dark tokens. Contrast ratios are
computed, not estimated.

| token | value | use | contrast |
|---|---|---|---|
| `BrandNavy` | `#060D18` | player backdrop, letterbox | — |
| `BrandPanel` | `#0D1A2B` | sheets, drawer panel, settings | text 16.83:1 |
| `ScrimTop` | `#000000` @ **20 %** | top band over video | — (measured MX 0.20) |
| `ScrimMid` | `#000000` @ **14 %** | seek row | — (measured MX 0.14) |
| `ScrimBottom` | `#000000` @ **38 %** | transport row | — (measured MX 0.38) |
| `TextPrimary` | `#F7FBFF` | titles, clock, labels | 18.73:1 on navy |
| `TextSecondary` | `#9FB3C8` | secondary labels, timestamps | ≥ 4.6:1 on navy |
| `AccentCyan` | `#43B5FF` | seek fill, active track, focus ring | 8.62:1 on navy |
| `AccentCyanDim` | `#2C7FB8` | inactive emphasis, pressed | ≥ 4.5:1 on navy |
| `TrackRest` | `#3A4A5C` | unfilled seek track | — |
| `DangerRed` | `#FF6B6B` | destructive rows only | 6.4:1 on navy |
| `SuccessGreen` | `#57D9A3` | "resumed" and saved states | 7.9:1 on navy |

Deliberate difference from MX: SK's accent is `#43B5FF`, not the measured MX
`#60B8F8`; SK's panels are navy `#0D1A2B`, not neutral `#282828`. Both were chosen
because they already pass AA on SK's backdrop and keep the app recognisably SK's.

Scrim: a **three-stop vertical gradient** (20 % → 14 % → 38 % from the top edge of the
top band, the seek row, and the transport row respectively), matching the measured MX
behaviour so the video still reads through the chrome. `TEXT` over the strongest stop
is 21:1 (white on black); icons never sit below 20 % scrim, which is why MX's icons
remain legible over a bright frame and SK keeps that floor.

## 2. Typography

| role | size / weight | notes |
|---|---|---|
| Title (toolbar) | 15 sp / 500 | one line, ellipsis after 18 characters (`TextOverflow.Ellipsis`), 90 dp min width |
| Clock (elapsed / duration) | 12 sp / 500, tabular figures | fixed 46 dp box so the seek bar never shifts |
| Section header (drawer/sheet) | 14 sp / 600, `TextSecondary` | 14.5 dp observed in MX; SK uses 14 sp |
| Row label | 15 sp / 400 | 48 dp row height |
| Helper / state | 12 sp / 400, `TextSecondary` | |
| Time label in HUD | 13 sp / 600, tabular | centred in a 44 dp circle |

System font only (`sans-serif`, `sans-serif-medium`). No bundled font: it would add
~200 kB to the APK for zero legibility gain, and MX's font is proprietary.

## 3. Spacing and touch targets

| token | value | evidence |
|---|---|---|
| Grid unit | 4 dp | — |
| Minimum touch target | **48 × 48 dp** | MX toolbar controls measured 48.0 × 48.0 dp |
| Transport slot | **56.8 × 46.1 dp** (use 56 × 46) | measured `lock`, `prev`, `playpause`, `next`, `zb_left`, `zb_right` |
| Transport row height | **46 dp** | measured 121 px / 2.625 |
| Seek row height | **50 dp** | measured 131 px |
| Total bottom band | **96 dp** | measured 252 px |
| Top band height | **56 dp** | measured 147 px |
| Side inset of the seek row | 8 dp | 21 px to the clock box |
| Clock box | 46 dp | 120 px measured |
| Sheet row | 48 dp | drawer rows measured 126 px |
| Drawer width | **196 dp** | 515 px measured, 10 px from the right edge |
| Card corner radius | 14 dp | SK brand (sheets 28 dp top corners) |
| Thumbnail | 100 × 60 dp | 264 × 157 px measured in MX's library |

Small screens: at 320 dp the transport row keeps six 46 dp slots (276 dp) inside the
row, so the deck does **not** lose a control; below 300 dp the row splits into two
rows of three, which is SK's own fallback (MX was only measurable at 411 dp).

## 4. Control geometry (portrait, 411 dp)

```
┌───────────────────────────────────────────────┐  y=0    (status bar removed: immersive)
│ ←   title…                    ▤  HW  ⋮        │  56 dp   top band, scrim 20 %
├───────────────────────────────────────────────┤
│                                               │
│                  video                        │  letterboxed, BrandNavy
│                                               │
│                                               │
├───────────────────────────────────────────────┤
│ 0:07  ▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁  20:00           │  50 dp   seek row, scrim 14 %
│ 🔒    ⏮  ⏪  ⏯  ⏩  ⏭                       │  46 dp   transport row, scrim 38 %
│       └──── 280 dp centred group ────┘       │
└───────────────────────────────────────────────┘  y=1794
```

* Six equal slots, `56 × 46 dp`: `lock` pinned to the left edge, then
  `prev | rewind | play | forward | next` as a 280 dp centred group (measured MX keeps
  every slot 56.8 dp and puts the centre of `play` at x = 205.5 dp on a 411 dp screen).
  The reading order is MX's: lock at the extreme left, the transport trio centred
  (centre of `play` at x = 205.5 dp), the two seek buttons at the right.
* **One deviation from MX, on purpose:** MX puts `prev / play / next` in slots 2–4 and
  the transport row is `lock | prev | play | next | seek− | seek+` with **play exactly on
  the screen centre** (measured x = 539.5 px of 1080) and the seek pair at the right
  edge. Round 2 adopts that order verbatim: it is the layout returning users reach for.
  The one departure is D-01′ — MX overlaps `next` and `seek−` by 5 px at 411 dp (24 dp
  at 360 dp); SK compresses the two seek slots (56 → 44 dp) instead of overlapping.
* The play button is **not** enlarged (`DESIGN_SYSTEM` §0 rule 1): MX keeps all six
  slots identical and the size difference is what makes SK feel "not quite MX".
  Contrast comes from the accent fill instead.
* Toolbar: `back 56 dp` · title · `playlist 48` · `decoder 48` · `overflow 48` (a
  measured 40 dp icon column inside a 48 dp touch target).
* Safe areas: the top band starts at the status-bar inset (hidden by default, but a
  gesture-navigation device still reports one) and the transport row ends at the
  navigation-bar inset. Nothing is drawn under either.

Landscape (731 dp wide, measured on the 1920×1080 logical display):

* Top band stays 56 dp; the seek row's bar grows to **624 dp** (measured 1638 px).
* Transport slots grow to **102.5 dp wide** (measured 269 px) because the row
  distributes width; SK caps them at 96 dp and centres the group, so the buttons do
  not become giant.
* A secondary cluster appears on the right of the transport row: `aspect` and
  `orientation` (SK-only, MX has neither on the deck), each 48 dp, which is why SK
  uses the free width rather than MX's stretched buttons.

## 5. Iconography

Own paths, 24 dp grid, 2 dp stroke, rounded caps. Required set (15):

`back`, `play`, `pause`, `prev`, `next`, `rewind10`, `forward10`, `lock`, `unlock`,
`playlist`, `decoder`, `overflow`, `subtitles`, `audio`, `aspect`.

Rules:
* Icons are **always** accompanied by a `contentDescription`; MX leaves two transport
  buttons unlabelled and TalkBack reads "button, button" (observed). SK will not.
* Active state uses `AccentCyan` + the standard `selected` semantics (already in
  SK's 4.1 a11y work).
* The decoder badge is **text**, not an icon: `HW`, `HW+`, `SW` in 11 sp / 700, in a
  40×20 dp pill. Text is unambiguous and translates.

## 6. Motion

| transition | duration | curve | source |
|---|---|---|---|
| chrome show | 180 ms | `FastOutSlowIn` | design choice (MX's animation could not be timed from dumpsys) |
| chrome hide | 200 ms, starts at **2.0 s** after the last interaction while playing | `FastOutSlowIn` | auto-hide measured 1.35–2.16 s over 5 runs; 2.0 s is the centre |
| drawer open / close | 220 ms, slide from the right, 20 % → 0 % scrim | `FastOutSlowIn` | design choice |
| sheet open | 240 ms, slide up 24 dp + fade | `FastOutSlowIn` | SK 4.1 already |
| HUD (brightness / volume) | fade 120 ms in, hold while dragging, fade 150 ms out | linear | design choice |
| HUD for seek (horizontal) | 120 ms | linear | design choice |
| long-press speed chip | appears at 300 ms hold, disappears 150 ms after release | linear | MX draws `SpeedPlayAnimView` during the hold |
| lock | chrome fades 200 ms, unlock chip follows 100 ms later | `FastOutSlowIn` | design choice |

No animation may delay a control's *touchability*: the chrome becomes tappable on the
first frame of the show animation (SK 4.1 behaviour, kept).

## 7. States

| state | rule |
|---|---|
| playing, chrome up | auto-hides after 2.0 s |
| playing, chrome hidden | tap shows; a drag shows and acts |
| paused | chrome stays; nothing auto-hides |
| locked | chrome cannot be shown; only the unlock chip |
| buffering | play button becomes a determinate/indeterminate ring, chrome stays until the first frame |
| error | inline card (`BrandPanel`, `DangerRed` icon) with `Retry` and `Details`; never a toast alone |
| end of media | chrome stays, play button becomes `replay`, one "Up next" row if a queue exists |

## 8. Accessibility

* Every control gets a **48 × 48 dp touch box**. The transport row is 46 dp of
  *visual* height, so its touch boxes extend 1 dp above and below the band — the
  measured MX slots are 56.8 × 46.1 dp, which is below the guidance in one axis and
  is exactly the kind of thing SK must not inherit without correcting.
* Ordered traversal: `back → title → playlist → decoder → overflow → seek bar →
  clock → duration → lock → prev → rewind → play → forward → next`.
* Time label announces itself ("Elapsed 0:07 of 20:00. Activate to show remaining") —
  kept from 4.1's A11Y-1.
* Lock state is announced and the unlock chip is the first focusable node.
* Reduced motion (`Settings.Global.ANIMATOR_DURATION_SCALE = 0`) collapses all
  durations to 0 ms; auto-hide still applies.
* Contrast: every text/background pair above ≥ 4.5:1; accent on navy 8.62:1.

## 9. Dark theme

The player is **always** dark, regardless of system theme: the video is the light
source and a light chrome costs contrast over bright frames. The library and sheets
follow the system theme (SK 4.1 behaviour). No pure-black `#000000` surfaces in the
library (OLED smear on scroll); the player's letterbox uses `BrandNavy`.

## 10. Intentional differences from MX Player (contract for the audit)

| id | difference | why |
|---|---|---|
| ~~D-01~~ | **withdrawn in round 2** — the prototype now uses the measured MX order `lock | prev | play | next | seek− | seek+` | the previous reading of the dump was wrong: MX does centre play |
| D-01′ | seek slots compress to as little as 44 dp below 412 dp so they never overlap the transport row | MX's own 411 dp layout overlaps by 5 px; an overlapping hit target is a defect, not a feature |
| D-02 | accent `#43B5FF`, panels navy | SK brand, AA-verified, no asset reuse |
| D-03 | seek buttons carry "10 s" labels and content-desc | MX's two buttons are unlabelled for TalkBack |
| D-04 | aspect menu keeps SK's 4 modes **and** adds MX's numeric list | numeric ratios are genuinely useful for 21:9 content; 4 modes stay as the quick cycle |
| D-05 | resume prompt is SK's own wording and can be silenced | MX's prompt was measured; copying its text verbatim is unnecessary |
| D-06 | no "Online subtitles", no "Help / What's New / Bug Report" | network features and vendor support surfaces are out of scope |
| D-07 | drawer shows 6 sections; MX shows 7 with a context row | SK's subtitle picker is already one tap from the toolbar |
| D-08 | decoder chooser shows only decoders Media3 actually supports | advertising `HW+` when no second stack exists would be a lie |

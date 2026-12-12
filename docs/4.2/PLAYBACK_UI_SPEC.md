# SK Player 4.2 — playback interface specification

Every component below has: position, size, behaviour, visibility rule, portrait and
landscape values, and its accessibility contract. Geometry follows the measured MX
reference (`MEASUREMENTS.md`) unless a row is marked **D-nn**, which refers to an
intentional difference listed in `DESIGN_SYSTEM.md` §10.

Reference device for all portrait numbers: 411 dp wide, 891 dp tall (1080×1794 px at
420 dpi after immersive insets). Landscape: 731 × 411 dp.

## 1. Structure

```
PlayerScreen
├── VideoSurface             (letterboxed, BrandNavy behind)
├── SubtitleLayer            (bottom-anchored, above the chrome when it is up)
├── TopBand       56 dp      (scrolls away on tap, scrim 20 %)
│   ├── BackButton          56 × 56 dp
│   ├── Title               1 line, 90 dp min, ellipsis
│   ├── PlaylistButton      48 × 48 dp
│   ├── DecoderBadge        48 × 48 dp  (HW / HW+ / SW)
│   └── OverflowButton      40 × 48 dp
├── BottomBand    96 dp      (scrim 14 % above, 38 % below)
│   ├── SeekRow   50 dp      clock 46 dp · seek bar 304 dp · duration 46 dp
│   └── TransportRow 46 dp   6 × 56 × 46 dp slots
├── GestureHud               (brightness / volume / seek / speed)
├── LockOverlay              (unlock chip only)
└── PlayerDrawer  196 dp     (right-anchored, 6 sections, 48 dp rows)
```

The two bands and the drawer are the *only* chrome. There is no floating panel, no
centre play button, no second toolbar.

## 2. Top band

| property | value |
|---|---|
| height | 56 dp (measured MX 56.0) |
| background | vertical gradient `ScrimTop` 20 % → 14 % over 56 dp |
| insets | top = status-bar inset (0 in immersive); left/right = display cutout inset |
| hide | with the chrome, 2.0 s after the last interaction while playing |

**2.1 Back button** — 56 × 56 dp at the left edge. Behaviour: hide chrome if visible;
otherwise leave the player to the library (SK 4.1 behaviour kept). Long-press: none.
a11y: `contentDescription = "Back"`, role button, focusable.

**2.2 Title** — starts at 72 dp, ends 8 dp before the first trailing control. One
line, 15 sp/500, `TextPrimary`, ellipsis. Shows the sanitised display name (never a
raw URI — `HistoryKeys`/`DataPolicy` rule from 3.5). Tapping the title does nothing
(no accidental menu). Landscape: same, but the title may use up to 240 dp.

**2.3 Playlist button** — 48 × 48 dp, icon `playlist`, badge with the queue length
when > 0 (11 sp, accent). Opens the queue sheet (§8.3). a11y: "Playlist, N items".

**2.4 Decoder badge** — 48 × 48 dp. Shows the **current** decoder as text (`HW`,
`HW+`, `SW`) in an 11 sp/700 pill, `TextPrimary` on `BrandPanel` 60 %. Tap opens the
decoder chooser (§8.4). a11y: "Decoder: HW. Tap to change."

**2.5 Overflow** — a 40 dp icon column inside a **48 × 48 dp touch target** (round B,
B-02: 40 × 48 was below the minimum target), icon `overflow` (three dots, vertical), at
the right edge with 8 dp inset. Opens the drawer (§9). a11y: "More options".

## 3. Seek row

| property | value |
|---|---|
| height | 50 dp (measured 49.9) |
| clock box | 46 dp wide, 12 sp/500 tabular, right-aligned inside its box |
| bar | fills the remaining width: **304 dp** at 411 dp wide, 8 dp inset each side |
| bar touch height | 50 dp (the drawn track is 3 dp, the thumb 14 dp) |
| drawn track | 3 dp, `TrackRest`; fill `AccentCyan`; buffered `AccentCyanDim` at 40 % |
| thumb | 14 dp circle, `AccentCyan`, 3 dp white ring when pressed |

Behaviour:
* **Drag** → continuous seek with a preview bubble above the thumb showing
  `m:ss` and the delta (`+0:42`); the seek commits on release **and** continuously
  (commit on release, SK 4.1 behaviour: one seek per gesture, not 60).
* **Tap on the bar** → seek to that fraction immediately.
* **Tap the clock** → toggles elapsed ⇄ remaining (measured MX behaviour; SK 4.1 has
  it as A11Y-1). The clock announces the switch.
* While dragging, the chrome is pinned visible and auto-hide is suspended.

Chapter markers: if the media has chapters (Media3 `Tracks`/`Timeline`), draw 2 dp
ticks on the track. MX shows bookmark ticks; SK uses chapters, which is the same idea
with no extra storage.

Landscape: bar 624 dp (measured), clock boxes stay 46 dp.

## 4. Transport row

Six slots, each **56 × 46 dp**, in the **observed MX order**:

```
lock        prev        play         next        seek−       seek+
9.1–65.9    120.4–177.1 177.1–233.9  233.9–290.7 288.8–345.5 345.5–402.3   (dp, MX @411)
```

* `play` sits **exactly on the screen centre** (MX centre 205.5 dp of 411) — this is the
  anchor a returning user reaches for, and it is not negotiable.
* `lock` is pinned to the left edge with a 9 dp inset; the **seek pair is right-aligned**
  with a 9 dp inset, which is where MX puts it.
* Row height 46 dp. Measured MX slot width: 56.8 dp; SK uses 56 dp.
* **D-01′ (the only geometric departure):** MX's own row overlaps — `next` ends at
  290.7 dp while `seek−` starts at 288.8 dp (5 px at 411 dp, 24 dp at 360 dp), so one
  tap can land on two controls. SK keeps every position and compresses the two seek
  slots instead:

  ```
  seek slot width = clamp(44 dp, 25 % of screen width − 46 dp, 56 dp)
                  = 56 dp at ≥ 412 dp, 51.5 dp at 390, 44 dp at 360
  ```

  The centred trio, the lock and the right-aligned pair never move; only the seek slots
  narrow, and never below the 44 dp minimum target. From 412 dp upward the row is
  pixel-identical to the reference.

Round 2 withdrew the earlier D-01 ("centre prev/play/next, move rewind/forward
outboard"): re-reading `trees/11-player-portrait-controls.viewall.txt` shows MX already
centres the trio, so the earlier claim was wrong and the deviation was unnecessary.

| slot | icon | action | long-press | state | a11y |
|---|---|---|---|---|---|
| 1 lock | `lock` / `unlock` | lock the screen (§6) | — | active when locked | "Lock screen" / "Unlock screen" |
| 2 prev | `prev` | previous in queue; **restart** current if at > 3 s | seek to 0 | disabled when no queue | "Previous" |
| 3 rewind | `rewind10` + "10" | −10 s | repeat fast-rewind (−10 s every 250 ms) | disabled at 0 s | "Rewind 10 seconds" |
| 4 play | `play` / `pause` / `replay` | toggle | — | `replay` at end | "Play" / "Pause" / "Replay" |
| 5 forward | `forward10` + "10" | +10 s | repeat fast-forward | disabled at end | "Forward 10 seconds" |
| 6 next | `next` | next in queue | seek to end | disabled when no queue | "Next" |

The observed MX portrait order (`lock, prev, play, next, ←seek, seek→`) is what SK
copies, minus the 5 px overlap (D-01′ above). Measured evidence:
`research/4.2-evidence/trees/11-player-portrait-controls.viewall.txt`.

The play slot is the **only** control with a filled background: a 40 dp circle,
`AccentCyan` at 90 % opacity, icon `BrandNavy`. Every other slot is an icon on the
scrim, 24 dp, `TextPrimary`. This is the one place SK allows a filled control; it is
not a gradient and it is not larger than the slot.

Disabled slots: 38 % opacity, still 56 × 46 dp touch box, `contentDescription`
unchanged, `enabled = false`.

## 5. Drawer (the menu surface)

| property | value |
|---|---|
| anchor | right edge: **top = status-bar inset + 4 dp, bottom = 8 dp above the seek row**. Measured MX: the panel's first row starts at y = 73 px (27.8 dp) on a device whose status bar ends at 63 px — i.e. the panel **covers the toolbar's right side** instead of hanging below it |
| width | **196 dp** (measured 515 px, right edge 10 px from the screen edge) |
| background | `BrandPanel` at 98 % (MX measured opaque `#282828`) |
| rows | **48 dp**, 16 dp leading inset, label 15 sp, chevron 16 dp |
| section header | when inside a section: 48 dp row, label 14 sp/600, `TextSecondary`, back chevron |
| corner radius | 14 dp on the leading edge only |
| animation | slide from the right 220 ms; scrim over the video 20 % |

Sections and rows (SK 4.2 contract):

| section | rows |
|---|---|
| Play | Speed · Loop one · Loop all · Shuffle · A-B repeat · Sleep timer |
| Display | Aspect ratio ▸ · Video zoom ▸ · Orientation ▸ · Decoder ▸ · Settings |
| Audio | Audio track ▸ · Subtitle track ▸ · Equalizer · Audio timing · AV sync |
| Subtitle | Subtitle track ▸ · Load file… · Subtitle style ▸ · Subtitle timing |
| Tools | Properties · Share · Rename · Delete |
| (footer) | Playback settings · About |

Rules taken from observation:
* The drawer **remembers the last section** (observed MX behaviour) and re-opens
  inside it; a back chevron returns to the section list.
* A section's first row may be context-dependent (MX showed `Select subtitle` first
  when a track existed). SK implements this for **Subtitle**: a `Subtitle off` row
  appears first when a track is selected.
* Changes apply immediately; there is **no OK button** (observed in MX's View Menu).
* `BACK` closes only the drawer; a second `BACK` leaves the player (observed).

## 6. Lock

| property | value |
|---|---|
| trigger | transport slot 1, or a long-press on the video while locked is *not* used (no hidden gestures) |
| effect | chrome hidden and un-summonable; taps on the surface do nothing |
| affordance | 48 dp `unlock` chip, centred vertically at the left edge, 60 dp from the left, 60 % opacity, invisible for 2 s after entering lock then fading in |
| exit | tap the chip; there is no gesture to unlock |
| a11y | "Screen locked. Unlock" is the only focusable node; announced on entry |
| persists | lock survives rotation and the screen turning off; it is cleared when playback stops |

## 7. Gesture HUDs

| HUD | geometry | content |
|---|---|---|
| Brightness | 48 × 182 dp, left edge at 18 dp, vertically centred | vertical track + `sun` icon + `NN %` |
| Volume | 48 × 182 dp, right edge at 18 dp (mirror) | vertical track + speaker icon + `NN %` |
| Seek | centred bubble 96 × 44 dp, 24 dp above the seek bar | `m:ss  (+/− d)` |
| Speed | chip 72 × 32 dp, top centre, 24 dp below the top band | `2× (hold)` |

Measured MX slots: a `soundBar` 47.6 × 182.1 dp at the left edge (x 18 dp) and a
`brightnessBar` 47.6 × 182.1 dp at the right edge. **Neither was ever made visible in
this environment**, so MX's actual side for each gesture is unknown — the view names
alone do not prove the mapping. SK therefore states its own rule (D-09): the HUD
appears on the side being touched, so the user never looks across the screen to
confirm a gesture. The device checklist (observation report §9 step 1–2) records MX's
real sides and the finding goes into the next revision.

## 8. Sheets (each a `SubtleSheet`, 28 dp top corners, 240 ms)

**8.1 Speed** — title `Playback speed`, one row of presets `0.25 0.5 0.75 1 1.25 1.5
1.75 2` (chips, 48 dp), plus a percentage field (MX measured a numeric `100 %` field;
SK keeps the presets and *adds* the field, D-04 spirit). Footer: "Hold the screen for
2× while playing."

**8.2 Tracks** — one sheet, two tabs? **No.** Two sheets, opened from the drawer rows:
`Audio track` (list of tracks with language + channel count, a `Disable` row when
muted playback is possible, and a `Use software audio decoder` switch only when the
engine reports a second decoder for the track) and `Subtitle track` (list + `Off` +
`Load file…`). Rows 48 dp with a check on the active item, `AccentCyan` on the label.

**8.3 Queue** — title `Queue · N items`, list with drag handles, current item marked,
swipe-left to remove, `Clear` in the header. Opening with 0 items is impossible
(button hidden).

**8.4 Decoder** — three rows, each with a one-line description and a support check:
`HW decoder` (Media3 hardware), `HW+ decoder` (only if `MediaCodecSelector` reports an
async/secure variant — otherwise disabled with "not available on this device"), `SW
decoder`. Selecting one restarts the track at the current position and shows a 1.5 s
inline confirmation.

**8.5 Aspect ratio** — MX's numeric list (`Default, 1:1, 4:3, 16:9, 16:10, 21:9,
64:27, 2.21:1, 2.35:1, 2.39:1, 5:4`) **plus** SK's four modes at the top (`Fit, Crop,
Fill, Original`). Selecting a numeric ratio sets a fixed ratio on the surface; `Fit`
restores auto.

**8.6 Properties** — `File, Location, Size, Duration, Resolution, Bitrate, Codec,
Container, Audio tracks, Subtitle tracks` — two-column rows, values selectable.

**8.7 Playback settings** — the 4.1 sheet, unchanged, reached from the drawer footer.
It stays the home of everything that has no MX surface (subtitle style, AV sync,
timing, background audio, PiP, fullscreen).

## 9. Errors and edge states

| situation | UI |
|---|---|
| cannot play | centred card: icon, "Cannot play this video", the sanitised format, `Retry`, `Details` (a11y-expanded text), `Close` |
| decoder switch fails | inline snackbar "HW+ failed, back to HW", automatic fallback, no dialog |
| track selected but missing | the row stays but shows "unavailable" and is disabled |
| end reached | `replay` icon, chrome stays up, "Up next: <name>" row above the transport row when a queue exists |
| rotating mid-playback | chrome state is preserved; lock is preserved; position is not touched |
| PiP entered | chrome state is preserved; on return, chrome shows for 2 s |

## 10. Portrait vs landscape (measured)

| element | portrait 411 dp | landscape 731 dp |
|---|---|---|
| top band | 56 dp, 56/48/48/40 dp controls | same; title max 240 dp |
| seek bar width | 304 dp | **624 dp** (measured) |
| seek row | 50 dp | 50 dp |
| transport row | 46 dp, 6 × 56 dp | 46 dp, 6 × 96 dp (capped, centred) + `aspect`/`orientation` chips at the right (SK-only, 48 dp) |
| drawer | 196 dp | 196 dp |
| HUD | 48 × 182 dp | 48 × 260 dp |
| letterbox | video centred, `BrandNavy` above and below | full-height video, `BrandNavy` on the sides |

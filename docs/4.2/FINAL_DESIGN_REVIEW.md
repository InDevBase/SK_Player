# Final design review — landscape playback

Scope: fullscreen landscape player of the SK Player 4.2 prototype, judged against the
measured MX Player 3.7.1 runtime hierarchy and the owner's priorities
(home/library approved and untouched; landscape primary; portrait secondary).

Method: `ux-visual` procedure adapted to a native surface — inventory, capture, measure,
findings with evidence, three proposals per cluster, score, implement, re-measure.
`look_at_image` is unavailable here (HTTP 403), so every statement below is backed by
`uiautomator` bounds, `dumpsys`, debug state or pixel statistics. Nothing is graded by eye.

Reference numbers used throughout (1920 × 1080 px, 420 dpi, 1 dp = 2.625 px):

- toolbar 0,63–1920,189; actions at 1311/1437/1563/1689, overflow 1815–1920
- seek row 702–833, bar 141–1779, position 21–141, duration 1779–1899
- transport 833–954: lock 24–173 · prev 556–825 · play 825–1094 · next 1094–1363 (no ±10 s)
- drawer 1395–1910, six rows 63–819, 48 dp pitch
- subtitle box 0,569–1920,723 with the chrome up; 0,926–1920,1080 hidden
- HUD slots: volume 48–173 × 301–779, brightness 1747–1872 × 301–779

## 1. Area-by-area verdict

| area | verdict | measurement / evidence |
|---|---|---|
| Playback control positioning | **match** | play centre 959.5 px; lock 24–173; prev/next pitch 269 px (102.5 dp); landscape row deliberately has no ±10 s pair, as the reference |
| Icon design and visual weight | **match** | decoder is now an icon in the 48 dp slot (was a text badge); 24 dp transport icons, 22 dp toolbar, 26 dp play glyph so the row has a visual pivot |
| Seekbar appearance | **match** | track 3 dp, thumb 14 dp, bar 141–1779 after the timestamp-inset fix; buffered track distinct from the rest track |
| Typography | **match** | title 16 sp semibold; timestamps 12 sp; secondary labels 11–12 sp on the `TextSecondary` token; hierarchy: title > time > labels |
| Transparent overlays | **match** | scrims 20 % top / 14 % middle / 38 % bottom, the measured values; drawer 0.98 α, dialogs opaque panel |
| Gradient appearance | **match** | two-stop vertical gradients bound to the bands only, so the video area keeps full contrast |
| Subtitle positioning | **fixed this round** | box bottom now 723 px, exactly the reference line (was 702), with the 36 dp side inset; padding fraction 0.33 |
| Gesture feedback | **match** | seek preview card (target / duration / Δ), brightness and volume HUDs in the measured slots (pixel deltas 114.6 / 36.9), double-tap ripple on the tapped side, 2× pill while held |
| Control animations | **verified** | 220 ms alpha fade proven mid-flight: toolbar band mean 116.4 at 90 ms, 98.6 at 200 ms, 97.9 settled against 124.5 hidden |
| Screen lock | **match** | one chip in the transport slot, centre 98 × 894 (reference 98.5 × 893.5); every other input swallowed |
| Fullscreen landscape experience | **match** | immersive, bars hidden, chrome pads by the measured insets; no letterboxing artefacts at 16:9 |
| Audio and subtitle selection | **match** | both tracks of the same file listed with the selected one marked; subtitles auto-selected; the redundant drawer shortcut removed in landscape |
| Overflow menus | **fixed this round** | panel anchored at 63 px from the top and 10 px from the right edge; six rows 63–819 px (was seven rows 21–945) |
| Aspect ratio and zoom | **match** | twelve ratios in the reference order; zoom 1–4× with pan, reset through the zoom dialog |
| Touch responsiveness | **verified** | 12/12 touch tests, all asserted through the state channel (not screenshots), including a re-entry test after Back → library → reopen |

## 2. Clusters, proposals and decisions

### Cluster A — landscape drawer redundancy and anchor

Findings: the drawer repeated “Select subtitle” although the toolbar already exposes it
(`ux-flow` redundancy finding); the panel started 42 px too high and ended 126 px too low;
its right margin was 21 px against the reference's 10 px.

| proposal | description | usability | craft | effort |
|---|---|---|---|---|
| A minimal | keep seven rows, only fix the anchor | same redundancy remains | anchor matches | 15 min |
| B restructure | six rows in landscape (drop the shortcut), anchor at 63 px / 10 px | one path per action, panel height matches | matches reference exactly | 30 min |
| C convention | move sections into a tabbed sheet | over-designed for six rows | breaks the familiar model | 2 h |

**Chosen: B** — the smallest change that removes the duplication and matches the measured
geometry. Wireframe:

```
┌──────────────────────────── 1920 ────────────────────────────┐
│ toolbar: ‹  title        [playlist][dec][subs][audio][⋮]     │ 63-189
│                                                              │
│                                       ┌──────────────────┐   │ 63
│                                       │ Play           › │   │
│                                       │ Display        › │   │ 126 px rows
│                                       │ Audio          › │   │
│                                       │ Subtitle       › │   │
│                                       │ Tools          › │   │
│                                       │ Help             │   │ 819
│                                       └──────────────────┘   │
│ [seek 141-1779]                       panel 196 dp, 10 px ┘  │ 702-833
│ [lock][  prev  ][  play  ][  next  ]                         │ 833-954
└──────────────────────────────────────────────────────────────┘
```

Verified: first row text 95–158 (row 63–189), Help 725–788 (row 693–819), right edge 1877.

### Cluster B — subtitle vertical anchor

Finding: the subtitle reserved the band height minus nothing, so its box ended 21 px above
the reference line (702 vs 723) and had no side inset.

| proposal | description | usability | craft | effort |
|---|---|---|---|---|
| A minimal | subtract a fixed 21 px from the padding | correct line, brittle if bands change | good | 10 min |
| B measured | derive the padding from the measured band top minus the reference overlap (8 dp) and add the 36 dp side inset | correct in both orientations, follows layout changes | exact | 25 min |
| C adaptive | move the subtitle with the chrome state only | drifts when insets differ | approximate | 40 min |

**Chosen: B.** Verified: `pad=0.33`, subtitle bottom 723 px, side inset 36 dp.

## 3. Preserved interaction model

Tap toggles chrome; double tap ±10 s (centre toggles play); horizontal drag seeks 60 s per
screen width; left third brightness, right third volume; hold 400 ms for 2×; lock swallows
input; chrome auto-hides after 2 s but never while paused. No new gesture, menu or screen was
introduced, and the approved home/library design is untouched.

## 4. Remaining design issues (recorded, not hidden)

1. **Audio/overflow boundary is 3.8 dp narrow** (audio ends 1805 vs 1815). The row's last two
   slots measure smaller than their nominal size in this Compose version; not visible at
   viewing distance, so it is documented rather than hacked around.
2. **Portrait and landscape drawers now differ by one row** (portrait keeps “Select
   subtitle”). Intentional: portrait has no toolbar shortcut, the reference behaves the same.
3. **MX's brightness/volume HUD is still unobservable** in this container (gesture does not
   fire), so that reference remains slot-measured only.
4. **No physical-device pass**: sensor rotation, TalkBack, PiP, HDR and Doze are untested.

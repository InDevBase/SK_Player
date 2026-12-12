# SK Player 4.2 — playback architecture specification

Implements the measured reference described in `MX_PLAYBACK_ARCHITECTURE.md`.
Every geometry value here comes from that document (1 dp = 2.625 px in the captures).
Behaviour that the reference does not show is marked **SK** and justified; nothing else
is allowed to drift, because drift is what made the first two prototypes feel foreign.

Delivered as `playerdemo/` (module `:playerdemo`, applicationId `com.skplayer.demo42`),
a prototype that reuses the product's own stack — AndroidX Compose, Media3 ExoPlayer
1.4.1, the SK brand tokens from `app/src/main/java/com/skplayer/app/ui/theme/Theme.kt` —
and does not touch `app/`.

---

## 1. Principles

1. **The reference's positions are the contract.** A returning MX Player user must reach
   for a control and find it. Creative changes to placement are only permitted where the
   reference is self-contradictory (the 5 px overlap, §4.3).
2. **Two bands and a drawer.** No floating panels, no second toolbar, no centre overlay
   button.
3. **The gesture vocabulary is fixed**: tap, double tap, drag, long press, pinch. No new
   gestures, no chorded gestures.
4. **States are explicit.** Chrome, lock, drawer, dialog and gesture feedback are one
   state machine; a dialog can never coexist with a hidden chrome that then eats the
   back gesture.
5. **The engine is the product's engine.** Media3 ExoPlayer, no second decoder stack.

## 2. Architecture

```
MainActivity
└── AppRoot (Compose)
    ├── DemoLibrary                     launcher only; the approved home stays in app/
    └── PlayerScreen(state)             one composition, no activity recreation on rotate
        ├── VideoSurface                PlayerView (SurfaceView) + aspect + zoom/pan transform
        ├── GestureLayer                custom View; owns the whole touch vocabulary
        ├── TopBand                     56 dp (48 dp landscape)
        ├── BottomBand
        │   ├── SeekRow                 50 dp: clock 45.7 · bar · duration 45.7
        │   └── TransportRow            46 dp: lock | prev | play | next | seek− | seek+
        ├── VolumeHud / BrightnessHud   47.6 × 182 dp, left / right edge
        ├── SeekHud                     top-centre preview while dragging
        ├── DoubleTapFlash              side ripple + label
        ├── UnlockChip                  only interactive surface while locked
        ├── DrawerOverlay               196 dp right-anchored, 48 dp rows
        └── PlayerDialogs               aspect · zoom · tracks · speed · properties ·
                                        settings · sleep timer · queue · spec-only
```

`PlayerState` is the single source of truth: it owns the `ExoPlayer`, the chrome
visibility, the lock, the drawer/dialog, the gesture HUDs, the aspect/zoom/speed/loop
options and the track selection. The UI is a pure function of it, so rotation, lock and
dialogs cannot desynchronise the chrome from the player.

**Why a custom `GestureLayer` and not Compose gesture modifiers:** the reference resolves
a gesture once, on the first movement past the slop, and keeps that decision for the rest
of the pointer sequence (a drag cannot become a brightness swipe half way). Expressing
that, plus a 400 ms hold, a 280 ms double-tap window, two-pointer zoom and pan, as one
`onTouchEvent` is both shorter and testable; `GestureLayer.kt` is ~250 lines.

## 3. Geometry

### 3.1 Portrait (411.4 × 731.4 dp reference)

| element | value |
|---|---|
| toolbar | 56 dp, scrim 20 % → 14 % |
| back | 56 × 56 dp at the left edge |
| title | flexible, 1 line, ellipsis |
| playlist · decoder | 48 × 48 dp each, from the right |
| overflow | 40 dp icon column inside a 48 dp target (**SK**: the reference's 40 dp is under the 48 dp minimum) |
| seek row | 50 dp; clock box 45.7 dp; bar = remaining width (304 dp at 411 dp) |
| transport row | 46 dp |
| lock | 56.8 dp, inset 9.1 dp |
| prev · play · next | 56.8 dp each, trio centred, play centre = screen centre |
| seek− · seek+ | 56.8 dp each, right inset 9.1 dp |
| drawer | 196 dp wide, 48 dp rows, top = status-bar inset, 10 px from the right |
| HUDs | 47.6 × 182 dp, bar 4.6 dp, inset 18.3 dp, vertically centred |
| subtitle | above the chrome (`bottom = chrome height + 4 dp`), 36 dp side inset |

### 3.2 Landscape (731.4 × 411.4 dp reference)

| element | value |
|---|---|
| toolbar | 48 dp |
| toolbar actions | playlist · decoder · **subtitle** · **audio** · overflow (measured 5-item ActionMenuView) |
| seek row | 50 dp; bar 624 dp because the clock boxes stay 45.7 dp |
| transport row | 46 dp; prev/play/next widen to **102.5 dp**, lock and seek pair stay 56.8 dp |
| everything else | unchanged from portrait |

### 3.3 Insets

The chrome is laid out inside the window and the player runs immersive; when system bars
are shown transiently the bands keep their measured heights and are pushed by the
insets, exactly as the reference behaves (its bands move 126 px down between `A01` and
`A03`). Both orientations reserve cutout space.

## 4. Interaction contract

### 4.1 Chrome

* tap on the video toggles the chrome; auto-hide after **2000 ms** while playing, never
  while paused (measured 1.35–2.16 s).
* a drawer, a dialog, a drag or the lock suspends auto-hide.
* back button: close the drawer/dialog first, then leave the player.

### 4.2 Transport

| slot | tap | long press |
|---|---|---|
| lock | lock the screen, hide the chrome | — |
| prev | restart the clip (to 0) | — |
| play | play / pause / replay at end | — |
| next | jump to the end (next in queue when a queue exists) | — |
| seek− / seek+ | ±10 s (configurable 5/10/15/30 in Settings) | — |

### 4.3 The overlap decision

The reference puts `next` at 614–763 px and `seek−` at 758–907 px: **5 px of overlap at
411 dp, 24 dp at 360 dp**, so one tap can hit two controls. SK keeps every position and
gives the seek pair a higher z-order (as the reference's own draw order does), so the
*visual* result is identical while the touch result is deterministic. This is the only
deviation in the transport row and it is recorded as **D-01′** in `DESIGN_SYSTEM.md`.

### 4.4 Gestures

| gesture | behaviour |
|---|---|
| double tap left / right | ∓10 s, ripple + `-10 s · 0:42` label on that side |
| double tap centre | play / pause |
| horizontal drag | scrub, **60 s per screen width**, live clock update + seek bubble |
| vertical drag left third | brightness (window `screenBrightness`), HUD on the **right** |
| vertical drag right third | volume (stream music), HUD on the **left** |
| long press | 2× while held, `2× speed` chip |
| pinch | 1× – 4× zoom; while zoomed, drag pans; `Video zoom → Fit` resets |
| tap while locked | ignored |

Slop 16 px, hold 400 ms, double-tap window 280 ms.

### 4.5 Lock

Lock hides the chrome and every gesture; only the 48 dp unlock chip reacts. Unlock
restores the chrome (and its auto-hide timer).

## 5. Dialogs and menus

Measured structure, SK styling:

| dialog | content | wired |
|---|---|---|
| Aspect Ratio | 12 ratio rows + `Apply to all videos` | yes — changes the surface aspect |
| Video zoom | Fit · Stretch · Crop · 100% · Custom | yes — resize mode + zoom reset |
| Audio track | one row per track, check mark, Disable, `Use SW audio decoder` | yes — real Media3 track override (demo clip has 2 tracks) |
| Subtitle track | one row per track, Disable | yes — real track override |
| Subtitle panel | text size, turn off, position note | yes — size and on/off |
| Playback speed | −/+ , percentage, presets | yes |
| Properties | File, Location, Size, Duration, Video, Audio, Subtitles, Decoder | yes — from the player |
| Settings | 7 sections (List, Player, Decoder, Audio, Subtitle, General, Development) | yes for auto-hide, seek step, keep-screen-on, orientation lock, subtitle size; the rest state that they are specified |
| Sleep timer | Off · 15 · 30 · 45 · 60 · 90 min | yes — pauses playback |
| Drawer | 5 sections with the measured row order | yes for Speed, Loop one, Loop All, Shuffle, A-B, Video zoom, Aspect, Audio Track, Panel, Sleep Timer, Properties, Settings, Share |

Every row that is structurally present but not implemented opens a sheet that says so
(`Specified in PLAYBACK_ARCHITECTURE_SPEC.md · not wired in this prototype`). Nothing is
faked.

## 6. Orientation

* the activity declares `configChanges="orientation|screenSize|screenLayout|smallestScreenSize|density"`
  so the player, position and options survive a rotation without recreation;
* the layout re-reads the orientation on every recomposition: toolbar 56 → 48 dp and two
  extra toolbar actions appear;
* Settings can lock Auto / Portrait / Landscape (functional);
* immersive mode is applied in the player and removed in the library.

## 7. What is deliberately not copied

* MX colours (`#60B8F8`, `#282828`) and assets — SK uses `#43B5FF` / `#0D1A2B`;
* the `Online subtitles`, `Help` and `Development` behaviours (network/service features);
* the ad containers (`supremeContainer`, `vs_bottom_ad`) that occupy the real app's tree;
* the reference's 40 dp overflow target and its 5 px control overlap.

## 8. Verification

| check | how |
|---|---|
| geometry on device | `uiautomator dump` of **our own** app: every control's bounds against the table in §3 |
| behaviour | adb-driven script: play/pause, seek, hide timing, lock, dialogs, track switch, rotation |
| orientation | `wm size 1920x1080` (logical rotation) and Settings → Landscape |
| visual comparison | side-by-side captures of the reference (`A01`, `B01`) and the APK at the same dp size |
| regression | `./gradlew :app:testDebugUnitTest` (production suite) must stay green; the demo module adds no tests to it |

Results are reported in `PLAYBACK_AUDIT_APK.md`.

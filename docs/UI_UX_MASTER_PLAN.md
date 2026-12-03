# SK PLAYER 3.5 — UI/UX MASTER PLAN

## 1. Mission

Turn SK Player 3.4 into a stable, responsive, accessible 3.5 release without
changing its identity: a local-first Android video player (Kotlin, Jetpack
Compose, Media3 ExoPlayer), package `com.skplayer.app`, Android 8.0+.

Non-negotiables carried over from 3.4: no WebView playback, no analytics, no
accounts, no ads, no new network backend, user files and preferences preserved.

## 2. Baseline (3.4)

| Item | Value |
|---|---|
| Application id | `com.skplayer.app` |
| Version | `versionCode 24` / `versionName 3.4` |
| minSdk / target | 26 / 34 |
| UI | Compose Material 3, custom SK navy/cyan palette |
| Player | Media3 ExoPlayer 1.4.1 (HLS, DASH, RTSP), `PlayerView` in a TextureView |
| Storage | MediaStore video query, folders by display name |
| History | SharedPreferences `sk_positions`, keys `pos_<raw uri>` |

Verified baseline: `assembleDebug`, `testDebugUnitTest` (3 classes, 20 tests),
`lintDebug` all succeeded before any change (log `/tmp/sk/baseline.log`).

## 3. Problem statement

The audit of 3.4 (see UI_UX_AUDIT.md) found defects in four areas:

1. **Player correctness** — duration-dependent seek gesture, an accidental
   centre-screen speed gesture, brightness starting from 50 %, gestures active
   under dialogs, screenshots polluted by the UI, back exiting a locked screen,
   PiP failures silent, portrait videos forced landscape.
2. **Responsive UI / accessibility** — 36 dp touch targets, 7.5 sp labels,
   contrast 2.3:1 on the selected-control gradient, no seek/toggle semantics.
3. **Library / privacy** — hidden folders keyed by name (merged same-name
   folders, leaked into search), no sorting or continue-watching, raw URIs in
   preferences, global cleartext flag, no backup exclusions.
4. **Verification** — almost no automated coverage; no way to prove a fix.

## 4. Design system

| Token group | Location | Values |
|---|---|---|
| Colour | `ui/theme/Theme.kt` | Brand navy `#060D18`, panel `#0D1A2B`, blue `#1768F5`, cyan `#43B5FF`, text `#F7FBFF`; light + dark schemes |
| Typography | `AppTypography` | display 36sp → label 11sp, default font family |
| Shape | `AppShapes` | 10/16/24 dp corner radii |
| Spacing | `Spacing` | screen 16/8, section 22, item 8, tight 4 |
| Radius | `Radius` | pill 50, card 16, sheet 28 |
| Sizing | `Sizes` | touchTarget 48, icon 18/22, thumbnail card 164 |
| Elevation | `Elevation` | flat 0, raised 2, sheet 8 |

Rules: primary touch targets ≥ 48 dp, no text smaller than 9 sp for controls,
white content only on backgrounds with ≥ 4.5:1 contrast, selection never shown
by colour alone.

### Resume rail width (4.1 V03)

The rail shipped a fixed 164 dp card. On a 320 dp-wide screen that is more than half the window
per card, so only about 1.5 cards were visible and the rail read as oversized and half empty; a
411 dp phone got the same dead space because the number never moved.

`Sizes.railCardWidthDp(screenWidthDp)` derives it instead:

```
available = screenWidth - 2 × 16 dp edge padding
ideal     = (available - 8 dp gap) / 2.2 visible cards
width     = ideal clamped to [96 dp, 148 dp]
```

The 96 dp floor is deliberate: a 240 dp window (a foldable's cover pane) must still show two
cards, and a 120 dp floor left it at 1.69. `RailCardWidthTest` holds the function to the
properties: ≥ 2 cards on every window from 240 to 1024 dp, the 2.2 target within 10 % on
320/360/411 dp, monotonic non-decreasing, and clamped rather than extrapolated at 200/1200 dp.

### Legibility gate (4.1 P3)

`ui/theme/Contrast.kt` implements WCAG relative luminance, alpha compositing and contrast ratio;
`ContrastTest` asserts the palette: primary 15.8–18.7:1, secondary (composited from its `0xB3`
alpha) 6.3–6.9:1, accent 7.3–8.6:1 on background, panel and panelSoft. Anchors on black/white
(21:1), identical colours (1:1) and the `#767676` AA boundary keep the formula honest.

### One orientation owner (4.1 V06)

`requestedOrientation` had two writers with different values: the mode-driven
`LaunchedEffect(orientationMode, w, h)` and a `DisposableEffect(Unit)` that unconditionally forced
`SCREEN_ORIENTATION_SENSOR_LANDSCAPE`. The forced write could win, so Portrait was silently
overridden to landscape and the window stayed landscape after leaving the player. The
`DisposableEffect` now only keeps the screen awake and the bars hidden; orientation has exactly one
owner, and the library's portrait lock is restored on player exit.

## 5. Architecture

```
MainActivity (single activity, state-driven routing, PiP owner)
├── LibraryScreen        folders, search, sorting, continue watching, settings
│   ├── FolderIdentity / HiddenFoldersStore   stable folder keys, migration
│   ├── VideoRepository                        MediaStore scan + cache
│   ├── PlaybackHistory / HistoryKeys          hashed resume data + migration
│   └── LibrarySort                            persisted sort orders
├── NetworkStreamScreen  link validation, HTTP warning, connect state
└── PlayerScreen         Compose chrome over Media3 PlayerView
    ├── PlayerMath / GesturePolicy              pure seek, zoom, gesture policy
    ├── PlaybackPolicy                          status chip, PiP, sleep label
    ├── AspectMode / orientation                persisted playback modes
    └── ScreenshotStore                         PixelCopy output + sharing
```

Pure policy lives outside the composables so it is unit-testable on the JVM;
the composables only wire state to UI.

## 6. Phase plan and outcome

| Phase | Scope | Outcome |
|---|---|---|
| 1 | Player controls, gestures, seek bar, lock, lifecycle, settings/tools (72 items) | 68 PASS, 4 BLOCKED (device-only) |
| 2 | Responsive layout, component quality, accessibility (38 items) | 34 PASS, 4 BLOCKED |
| 3 | Library, navigation, network UX, privacy/security (57 items) | 56 PASS, 1 BLOCKED |
| 4 | Compatibility, playback matrix, interaction, performance, tests, build/release (104 items) | 39 PASS, 64 BLOCKED, 1 N/A |

## 7. Verification strategy

1. Static inspection of every requirement against the source.
2. Pure-JVM unit tests for every policy that used to be trapped inside Compose
   (`PlayerMathTest`, `PlaybackPolicyTest`, `StreamLinksTest`, `DataPolicyTest`,
   `PermissionPolicyTest`, `AspectModeTest`).
3. Compose UI tests for the network entry screen, compiled into the androidTest
   APK (execution needs a device).
4. Build, lint, APK metadata, signing and archive verification.
5. Explicit BLOCKED status (never PASS) for anything that requires real
   playback, gestures, PiP, TalkBack, performance or install/upgrade.

## 8. Out of scope

Ads, subscriptions, cloud accounts, telemetry, AI features, playback engine
replacement, package rename, minification changes, dependency major upgrades.

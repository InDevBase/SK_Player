# SK Player 4.2 — implementation roadmap

Status: **planning only.** Production code is frozen until the owner approves
`PLAYBACK_UI_SPEC.md` + `DESIGN_SYSTEM.md`. This document is the file-by-file plan a
later session executes.

Baseline: `develop/4.1` @ `6b441ac` — **335** JVM `@Test` cases across **25** test files
(+9 instrumentation assertions in 3 files), counted with `grep -c @Test` on this tree,
`lintDebug` 0/0, 3 APKs building. Nothing here may reduce that.

## 0. Order of work (and why this order)

| phase | content | risk | user-visible |
|---|---|---|---|
| **P-1** | extract the player chrome out of `PlayerScreen.kt` (4,731 lines) into `ui/player/` composables, **no behaviour change** | low (pure move) | no |
| **P-2** | geometry + timing parity: 56 dp slots, 46 dp row, 50 dp seek row, 2.0 s auto-hide, 60 s seek window | low | yes (looks/feels different) |
| **P-3** | the drawer: 6 sections, remembered section, sub-sheets | medium (new surface) | yes |
| **P-4** | library density + sort keys + resume prompt + properties | medium | yes |
| **P-5** | accessibility + polish + device run | low | yes |

Every phase ends with: `testDebugUnitTest`, `lintDebug`, `assembleDebug`,
`assembleRelease`, the 13-layer audit (`tools/audit_13_layers.py`) and a screenshot
set. A phase that cannot keep all of those green does not merge.

## 1. P-1 — extract, do not rewrite

`PlayerScreen.kt` is 4,731 lines with 40+ `remember`ed states. Adding a drawer to it
without splitting is how a 6,000-line file happens.

| new file | what moves out of `PlayerScreen.kt` | keeps |
|---|---|---|
| `ui/player/TopBand.kt` | the composable that renders the toolbar row (the `ScreenToolbar` equivalent: back, title, playlist, overflow) | exact callbacks |
| `ui/player/BottomBand.kt` | the composable that hosts the seek row and the transport row | `TransportPlan`, `RailSlot` usage |
| `ui/player/SeekRow.kt` | the seek bar + clock block (the `Aspect · …` / time labels stay with it) | `PlaybackPolicy` auto-hide calls |
| `ui/player/TransportRow.kt` | the transport buttons (`TransportSlot` rendering) | 48 dp minimum targets |
| `ui/player/GestureLayer.kt` | the `pointerInput` block that calls `GesturePolicy.classify` / `PlayerMath` | `PlayerMath`, `GesturePolicy` |
| `ui/player/Hud.kt` | the brightness and volume HUD composables | `LevelGate` |
| `ui/player/PlayerSheets.kt` | the `SubtleSheet` bodies: Queue, Subtitle style, Audio timing, Subtitle timing | sheet content |
| `ui/player/PlayerDrawer.kt` | **new** | §2 of `PLAYBACK_UI_SPEC.md` |
| `PlayerScreen.kt` | becomes the host: state, engine wiring, composition | public behaviour |

Anchors, not line numbers: `PlayerScreen.kt` is 4,731 lines and every line reference
would be stale within one commit. Each row names the block to find by its **content**
(the composable that renders `TransportSlot` values, the `pointerInput` block that
calls `GesturePolicy.classify`). Relocate with `grep -n` at implementation time and
record the function names in the commit message.

Acceptance for P-1: **zero diff in the rendered tree** (the emulator harness from 4.1
captures the same hierarchy before/after), all 335 tests unchanged and green, no new
`@Test` needed because nothing moved logically.

Guard rails (from 4.1's own lessons):
* do not touch `playback/**` in P-1;
* do not rename any state variable that a test or a semantics label reads;
* move code, never edit it in the same commit.

## 2. P-2 — geometry and timing parity

| file | change | test |
|---|---|---|
| `ui/TransportPlan.kt` | slot 56 dp (was 48/52/56/64/72 tiers); play 56 dp, filled circle 40 dp; lock pinned left; five transport slots in a centred 280 dp group | `TransportPlanTest`: `PLAY` centre == width/2 ± 1 px at 320/360/411/600 dp |
| `ui/PlaybackPolicy.kt` | `AUTO_HIDE_MS = 2_000` (measured range 1.35–2.16 s; 2.0 s is the centre), still disabled while paused | `PlaybackPolicyTest`: hide at 2 000, not at 1 900; paused never hides |
| `ui/PlayerMath.kt` | `SEEK_WINDOW_MS = 60_000`, and a `SeekWindow` enum (30 / 60 / 90) as a setting, default 60 | `PlayerMathTest`: 900 px on 1080 px → +50 s ± 1 s; duration independence |
| `data` prefs | `seek_window` key + migration (default 60) | `DataPolicyTest` migration case |
| `ui/AspectMode.kt` | keep 4 modes; add `AspectRatio` numeric mode + list from the spec | `AspectModeTest`: 14 entries, `next()` cycles modes only |
| strings | "Aspect ratio", "Video zoom", "Decoder" | doc-version test |

Numbers to hit, all measured:

| token | value |
|---|---|
| top band | 56 dp |
| seek row | 50 dp |
| transport row | 46 dp |
| transport slot | 56 × 46 dp |
| play centre | width / 2 |
| lock | left edge, 56 wide |
| auto-hide | 2 000 ms |
| seek window | 60 000 ms |

## 3. P-3 — the drawer

| file | change |
|---|---|
| `ui/player/PlayerDrawer.kt` | 196 dp panel, 48 dp rows, 6 sections, section state remembered in `rememberSaveable`, back chevron, `ScrimTop` 20 % |
| `ui/player/PlayerSheets.kt` | add `DecoderSheet`, `AspectSheet`, `TracksSheet(audio|subtitle)`, `PropertiesSheet`; keep the 4.1 sheets |
| `playback/DecoderPolicy.kt` | expose what is actually selectable: `HW` (hardware), `HW+` only when an async/secure `MediaCodecSelector` variant exists, `SW` |
| `playback/PlaybackBackend.kt` | `selectDecoder(DecoderKind)` with a restart-at-position path; **no new engine** |
| `ui/player/TopBand.kt` | show the decoder badge (`HW`/`HW+`/`SW`) and open the sheet |
| `playback/MediaItems.kt` | `Properties` data class (size, container, codecs, tracks) built from `MediaMetadata`/`MediaItem`, no extra I/O |

Acceptance: drawer opens < 250 ms (frame budget measured with `gfxinfo`), no state
loss when rotating with the drawer open, decoder switch keeps the position ± 250 ms,
and `HW+` is disabled (not hidden) when unsupported.

## 4. P-4 — library

| file | change |
|---|---|
| `ui/LibraryScreen.kt` | folder row 72 dp with count badge; file row 78 dp with 100×60 dp thumb, chips (`SRT`, `4K`, codec), resume bar, per-row overflow |
| `ui/LibrarySort.kt` | add `PLAYED_TIME`, `RESOLUTION`, `PATH` (parity L4) |
| `ui/ResumePrompt.kt` | **new**: one inline sheet `Resume from 12:32?` + `Resume` / `Start over` / `Don't ask again`; preference `resume_prompt` = ask/always/never |
| `data/PlaybackHistory.kt` | expose the completed marker to the prompt (95 % rule already exists) |
| `ui/player/PlayerSheets.kt` | `PropertiesSheet` reused from the library's overflow |

Acceptance: 2,000-item library still builds its list off the main thread with the
measured 4.1 budget (17.1 ms snapshot + 42.0 ms lookups), no preference read on the
composition thread, and the resume prompt never appears twice for the same file.

## 5. P-5 — accessibility, polish, device run

| item | requirement |
|---|---|
| labels | every transport slot has `contentDescription`; the lock announces state (MX fails this; SK must not) |
| focus order | back → title → playlist → decoder → overflow → seek → clocks → lock → prev → rewind → play → forward → next |
| touch targets | every control ≥ 48 dp box (56 × 46 visual) |
| reduced motion | `ANIMATOR_DURATION_SCALE = 0` → 0 ms transitions |
| contrast | every pair in `DESIGN_SYSTEM.md` §1 re-checked by `ContrastTest` |
| device run | the 10-step checklist + `DEVICE_ACCEPTANCE_CHECKLIST.md` |

## 6. Regression requirements (must all stay true)

1. Playback: audio focus, pause/resume, completion, error card, `DelayAudioProcessor`
   silence path (V07), no `ByteBuffer.put` self-copy.
2. Audio: two-track switch keeps position; `AudioSync` offsets apply; equalizer
   session is released.
3. Subtitles: embedded + external SRT, style, timing; no cue → no crash.
4. Storage: per-row MediaStore isolation (`LibraryAccessTest`), typed failure reasons,
   permission denial path.
5. Lifecycle: `ON_STOP` honours the background-audio opt-in (P1), PiP entry/exit,
   rotation during playback.
6. Background playback: notification, media session, headset keys.
7. Monetisation: exactly one banner in the library, none in the player, Ad-Free hides
   it, `ReleaseIsolationTest` still proves no debug seam ships.
8. Security: sanitised URLs only, history keyed by SHA-256, no secret in logs (the
   3.5/4.1 `DataPolicyTest` suite remains the gate).
9. Session restore: `PlaybackSession` round-trip (R07).
10. Queue: durable index advances **once** per skip (Q1), removal starts the
    replacement (Q2).

## 7. Performance gates (all measured on the device run, none claimed now)

Every gate is a **PASS/FAIL with a number**, recorded in `TEST_MATRIX.md` §6. A gate
with no measurement is `NOT VERIFIED`, never "looks fine".

| metric | budget | how measured |
|---|---|---|
| cold start → library visible | ≤ 1 200 ms | `adb shell am start -W` `TotalTime` |
| open a video → first frame | ≤ 700 ms for a local 720p file | `logcat` `Displayed` + frame timestamp |
| seek commit → new frame | ≤ 250 ms | video with burned-in timecode; `screencap` at 50 ms |
| chrome show animation | ≤ 200 ms | `gfxinfo framestats` |
| gesture → HUD visible | ≤ 1 frame (≤ 16.7 ms) | `gfxinfo` jank count over 100 drags |
| dropped frames during playback | ≤ 1 % over 10 min | `dumpsys gfxinfo` |
| janky frames in library scroll | ≤ 5 % over 1 000 dp | `dumpsys gfxinfo` |
| RSS while playing | ≤ 180 MB | `dumpsys meminfo` |
| CPU while playing 720p | ≤ 12 % of one core | `top -n 1 -b` |
| battery | ≤ 6 %/hour 720p software decode | `dumpsys batterystats` delta |
| long playback | 3 h with no leak (RSS Δ ≤ 10 MB) | `meminfo` at 0/60/180 min |
| drawer open | ≤ 250 ms | `gfxinfo` |

## 8. Rollback

Each phase is one branch off `develop/4.2`, merged only after its gate. Rollback is
`git revert` of the merge commit — no data migration is involved except `seek_window`
(default-valued) and `resume_prompt` (default `ask`), both of which tolerate being
absent.

## 9. What this roadmap refuses to do

* Replace Media3. *"Do not replace the existing Media3 engine merely to imitate
  another application's appearance."*
* Ship libass in 4.2 (licence review + device rendering still open).
* Copy MX strings, icons or its `#282828`/`#60B8F8` palette as *identity*: they are
  recorded as measurements and deliberately not adopted (`DESIGN_SYSTEM.md` §10).
* Start before owner approval.

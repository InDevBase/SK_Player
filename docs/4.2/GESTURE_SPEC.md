# SK Player 4.2 — gesture specification

Three sources are kept separate below: **M** = measured on MX Player 3.7.1 in this
study, **C** = current SK Player 4.1 behaviour read from `ui/PlayerMath.kt` and
`ui/PlayerScreen.kt`, **V** = unverified in this container (blocked; device step given).

## 0. The measured MX mapping (the number that matters)

| test | start | action | result | derived mapping |
|---|---|---|---|---|
| 20-minute clip, paused | `00:07` | drag x 100→1000 (900 px), 2.5 s | `00:57` | +50 s / 900 px |
| 20-minute clip, paused | `00:57` | drag x 1000→100 (900 px) | `00:09`* | −48 s / 900 px |
| 90-second clip, paused | `00:07` | drag x 100→1000 (900 px) | `00:59` | +52 s / 900 px |
| 90-second clip, paused | `00:59` | drag x 1000→100 (900 px) | `00:09` | −50 s / 900 px |

\* on a 20:00 clip; on the 90 s clip the reverse drag landed at `00:09`.

Two different durations, the same ≈50 s for the same 900 px ⇒ **the horizontal seek
window is duration-independent and equal to one full screen width ≈ 60 s**
(1080 px would be ≈ 60 s; measured 50 s at 900 px, i.e. 55.6 ms/px, within one second
of the 55.6 ms/px a 60 s window predicts). MX does *not* scrub the whole movie.

This settles a real SK/MX difference: `PlayerMath.SEEK_WINDOW_MS = 90_000` (C) is 50 %
more aggressive than the reference. 4.2 changes it to **60 000 ms** and adds a test
that pins the mapping to px.

## 1. Gesture map

| gesture | region | action | feedback | source |
|---|---|---|---|---|
| single tap | anywhere on the video (unlocked) | toggle chrome | chrome fade 180/200 ms | M (3 toggles verified) |
| double tap | left third | −10 s | seek HUD briefly + chrome | V (MX direction observed, instrument not reliable) |
| double tap | centre third | play / pause | none (state changes) | C, kept |
| double tap | right third | +10 s | seek HUD briefly + chrome | V |
| horizontal drag | anywhere | seek, 60 s per full width | chrome + seek bubble | **M** |
| vertical drag | left third | brightness | brightness HUD on the left | V (HUD not drawable in container) |
| vertical drag | right third | volume | volume HUD on the right | V |
| vertical drag | centre third | nothing | none | C (`GestureMode.INERT`) |
| pinch | video | zoom 1×–4× | zoom chip `1.4×` | V |
| drag while zoomed | video | pan, clamped to `panLimit` | none | C |
| long press | anywhere | temporary 2× speed | speed chip | M (`SpeedPlayAnimView` visible) |
| long press | transport rewind/forward | repeat seek every 250 ms | HUD stays up | C |
| tap | locked | nothing but the unlock chip | — | M (locked dump = 14 nodes) |

## 2. Arbitration rules (must be deterministic and unit-tested)

1. **Axis lock.** Once `|dx| > slop` or `|dy| > slop`, the gesture is fixed to that
   axis for its whole life. A later perpendicular movement never switches modes
   (C `GesturePolicy.classify`; MX behaviour is consistent with this but not
   measurable from dumpsys — recorded as C-only policy).
2. **Slop** = `ViewConfiguration.touchSlop` (8 dp). Below slop on release = a tap.
3. **Region** for vertical drags is decided by the **start x**, in thirds of the
   surface width. The measured MX HUD slots suggest a similar thirds split (the HUD
   bars sit at the far edges), but the split point itself was not observable: SK keeps
   thirds (C) because it is symmetric and testable.
4. **Long press** at 400 ms; releasing a long press must **not** also fire the tap
   (C `isTapCandidate`, BUG03). MX's long-press animation was observed; its release
   semantics were not, so SK's stricter rule stands.
5. **Double tap** needs: same third, both taps within 280 ms, and a 2-D distance inside
   `doubleTapSlop` (C `doubleTapZone`, R06). MX's window could not be measured.
6. **Lock** swallows everything except the unlock chip; a locked screen must not
   forward gestures to the player at all (single interception point).
7. **Chrome pinning**: any gesture that changes state (seek, brightness, volume, zoom,
   speed) pins the chrome visible for the gesture plus 2.0 s; a tap toggles instead.
8. **Disposal**: on pointer-up, cancel any pending long-press runnable and any pending
   auto-hide; the auto-hide timer restarts once.
9. **Multi-pointer**: a second pointer arriving during a single-pointer drag cancels
   the drag (undo preview, commit nothing) and starts pinch. This prevents the
   classic "seek while pinching" bug.
10. **Rotation, call, PiP, lock-screen** cancel any in-flight gesture and reset the
    preview without committing (except an already-committed seek).

## 3. Sensitivity, exactly

| quantity | formula | constant |
|---|---|---|
| seek | `target = base + (dx / screenWidth) × 60 000 ms`, clamped to `[0, duration]` | `SEEK_WINDOW_MS = 60_000` |
| brightness | `value = clamp(base - dy / screenHeight, 0.01, 1)`, `screenHeight` = surface height | full-height drag = full range |
| volume | `value = clamp(base - dy / screenHeight, 0, 1)`, mapped onto the stream's `min..max` steps | full-height drag = full range |
| zoom | `zoom = clamp(zoom × factor, 1, 4)`, factor from the pinch span ratio | `MAX_ZOOM = 4` |
| pan | `clampPan(pan, size, zoom)`, limit `size × (zoom − 1) / 2` | C, kept |
| long-press speed | 2× while held, restore on release | C, kept |
| repeat seek | every 250 ms while held, step 10 s | C, kept |

`dx`, `dy` are in **pixels** at the surface's own resolution; the divisor is the
surface width/height, so the same gesture has the same effect portrait and landscape
(a 731 dp landscape drag covers 60 s too — MX could not be tested in true landscape,
so this is C's rule extended; note it in the device checklist).

### 3.1 Why 60 s and not "the whole movie"

A duration-proportional scrub (full width = whole movie) makes a 3-hour film
unsteerable: 1 px ≈ 10 s. MX's measured behaviour (≈ 60 s per full width) is a
*coarse nudge*; the seek bar remains the precise instrument. SK 4.1 was already
duration-independent but chose 90 s; 4.2 matches the reference at 60 s and keeps the
finer control (250 ms repeat) on the buttons.

## 4. HUD behaviour

* Appears on the first event that crosses slop, not on touch-down (no flicker on a
  tap).
* Value updates every frame; the numeric label updates at 10 Hz to avoid a jittery
  readout.
* Brightness has a floor of 1 % so a full downward drag does not black the screen
  (`MIN_BRIGHTNESS = 0.01`, C).
* Volume writes to `STREAM_MUSIC` and never to the ring/notification stream; when the
  stream is already at max/min the HUD shows `100 %` / `0 %` and a subtle "max" tick.
* Both HUDs disappear 150 ms after release and never overlap the transport row.
* When `Settings.Global.ANIMATOR_DURATION_SCALE == 0`, HUDs are drawn without the
  fade.

## 5. Feedback while seeking

* The bubble shows the **target** time and the delta; it never shows the current time.
* The bar fill, the bubble and the clock all use the target, not the live position.
* Commit is a single `seekTo` on release; the preview is local state until then.
* Cancelling (second pointer, lock, rotation) restores the bar to the live position.

## 6. Edge cases

| case | rule |
|---|---|
| drag starts on a control (band / drawer) | the control consumes it; no gesture |
| drag starts within 8 dp of the left edge while the system back-gesture is enabled | SK claims the gesture only after slop on the X axis; a mostly-vertical drag near the edge is left to the system |
| video not seekable (`duration == 0`) | horizontal drag does nothing; no bubble |
| audio-only media | zoom/pan disabled; brightness/volume still work |
| during buffering | gestures still accepted; the seek is queued by the engine |
| during PiP | gestures disabled |
| with talkback on | the surface is not a gesture target; all actions have control equivalents |
| locked + screen off | lock survives; on wake the unlock chip is shown |

## 7. Tests this spec requires (all JVM, no device)

| id | assertion |
|---|---|
| G-01 | `SEEK_WINDOW_MS == 60_000` |
| G-02 | 900 px on a 1080 px surface on a 20-min clip → +50 s ± 1 s |
| G-03 | the same drag on a 90 s clip → +50 s ± 1 s (duration independence) |
| G-04 | drag beyond the ends clamps to `0` and `duration` |
| G-05 | `dx == 0 && dy == 0` classifies as `NONE` |
| G-06 | a 1 dp move classifies as a tap candidate, a 9 dp move does not |
| G-07 | `classify` never returns SEEK for a mostly-vertical drag |
| G-08 | brightness/volume map a full-height drag to the full range and clamp at both ends |
| G-09 | a non-finite gesture fraction never reaches brightness/volume/zoom |
| G-10 | double tap in different thirds returns `null` |
| G-11 | double tap > 280 ms apart returns `null` |
| G-12 | releasing a long press does not toggle the chrome (`isTapCandidate`) |
| G-13 | a second pointer during a drag cancels the preview and commits nothing |
| G-14 | lock swallows all gestures except the unlock chip |

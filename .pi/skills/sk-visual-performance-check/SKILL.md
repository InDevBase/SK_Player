---
name: sk-visual-performance-check
description: "Check the SK Player playback surface for visual craft and runtime cost: contrast, scrims, typography scale, spacing rhythm, frame timing and jank on the container. Use when judging whether the player looks and feels finished."
license: Project-internal, original SK Player 4.2 work.
compatibility: Pillow + numpy for pixels, adb for gfxinfo; no browser tooling.
metadata:
  version: "1.0"
---

# Visual and performance check

## Visual

- **Contrast**: sample the text colour and its local background from a capture and compute the
  WCAG ratio; body text must reach 4.5:1, large text 3:1. The player's own tokens are
  `#F7FBFF` on `#0D1A2B` (18.7:1), secondary `#9FB3C8` (9.1:1), accent `#43B5FF` (8.6:1).
- **Scrims**: sample the band gradient at three points and confirm the measured alphas
  (20 % top, 14 % mid, 38 % bottom) and that the video keeps full contrast between bands.
- **Type scale**: title 16 sp, timestamps 12 sp, labels 11-12 sp. Flag any size that is not on
  the scale, any all-caps label used for decoration, and any two elements within 2 sp that
  compete for the same level.
- **Spacing rhythm**: 4 dp grid; band heights 48/50/46 dp; drawer rows 48 dp. Measure with
  uiautomator bounds, not by eye.
- **Motion**: only motion that answers a user action; one fade for the chrome, no decorative
  loops.

## Performance

- `adb shell dumpsys gfxinfo com.skplayer.demo42 reset` before a scripted 30 s run, then read
  `Janky frames`, `50th/90th/95th/99th percentile` and `HISTOGRAM` from the same command.
- A decode check must accompany frame numbers (`MediaCodec` in logcat); jank with a software
  decoder is a different finding from jank with the hardware path.
- Record numbers as relative signals on the container, not phone-representative FPS; say so in
  the report.
- Watch for avoidable work in composition: full-screen overlays that recompose on every position
  tick, and `fillMaxSize` layers that intercept touches.

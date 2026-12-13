---
name: sk-media3-playback-review
description: "Review the SK Player Media3/ExoPlayer playback surface against the measured MX Player reference: state matrix, decode and track behaviour, subtitle anchoring, zoom and seeking. Use when auditing or changing playback behaviour in the 4.2 prototype."
license: Project-internal, original SK Player 4.2 work.
compatibility: playerdemo module (Media3 1.4.1, same stack as app/), assets in playerdemo/src/main/assets.
metadata:
  version: "1.0"
---

# Media3 playback review

## State matrix to walk (all 13 from the owner's review list)

1 controls visible · 2 hidden · 3 paused · 4 seekbar + transport · 5 brightness HUD ·
6 volume HUD · 7 horizontal seek preview · 8 locked · 9 subtitle (chrome up and hidden) ·
10 audio track · 11 aspect ratio · 12 overflow drawer · 13 zoom/pan.

Capture each in both orientations when the change touches shared code.

## What to verify, and how

- **Decode**: `adb logcat -d | grep -E "MediaCodec|Decoder"` must show the hardware decoder and
  `readyState 4`; a silent fallback to software is a P1 finding.
- **Tracks**: `dialog:audio` lists every real track of the file with the selected one marked;
  `dialog:subtitle` lists the sidecar/embedded subtitle. Empty lists mean the media item lost its
  subtitle configuration or the file lacks the track — check `PlayerState.open`.
- **Subtitle anchoring**: `report` prints `pad=` and `subtitleLeft=`. The box bottom must equal
  723 px in landscape with the chrome up (reference 569-723) and drop to the bottom edge when
  the chrome hides. A clamp at 0.6 means the padding was computed from a stale view height.
- **Seek**: the exposed position must update immediately while paused; assert with
  `seek:<ms>` then `report` (pos must equal the target, not the pre-seek value).
- **Zoom/pan**: `scale:<f>` and `pan:<x>,<y>` must reach `report` and the rendered frame; a
  pan persistence failure after chrome toggles means the gesture layer captured stale state.
- **Aspect**: twelve ratios in the reference order; switching must not letterbox incorrectly.

## Reference values

`docs/4.2/PLAYBACK_UI_SPEC.md` and `docs/4.2/MX_PLAYBACK_ARCHITECTURE.md`. Any deliberate
difference must be listed in `docs/4.2/REMAINING_DIFFERENCES.md` before it ships.

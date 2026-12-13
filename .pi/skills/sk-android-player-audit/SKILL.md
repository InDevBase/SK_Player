---
name: sk-android-player-audit
description: "Measure and audit the SK Player prototype on the Android container (redroid): set landscape/portrait, drive exact playback states, read control bounds and pixels, and record reproducible evidence. Use for any native layout, interaction or visual audit of this player."
license: Project-internal, original SK Player 4.2 work. No third-party code.
compatibility: adb to localhost:5555, python3 with Pillow and numpy, the prototype's debug bridge.
metadata:
  version: "1.0"
  evidence-root: research/4.2-evidence
---

# SK Android player audit

Everything below is measured on the device; nothing is inferred from mockups.

## Environment

- Device: `adb -s localhost:5555`, Android 11 redroid, 1080x1920 @ 420 dpi (1 dp = 2.625 px).
- Landscape is logical: `adb shell wm size 1920x1080` (and back with `1080x1920`). Rotation stays 0.
- Package `com.skplayer.demo42`; the debug bridge answers
  `adb shell am broadcast -a com.skplayer.demo42.DEBUG --es cmd "<command>"`.
- Read state with `--es cmd report`, then `adb logcat -d -s SKSTATE | tail -1`.
  Never trust a screenshot for state; read `SKSTATE`.

## Driving states

`hold` keeps the chrome up (otherwise it auto-hides after ~2 s), `hide` hides it, `pause`/`play`,
`seek:<ms>`, `lock`/`unlock`, `drawer:root`, `dialog:{aspect,audio,subtitle,speed,zoom,decoder,settings}`,
`closedialog`, `closedrawer`, `hud:{volume,brightness,seek}`, `hud:clear`, `scale:<f>`, `pan:<x>,<y>`,
`seekbtns:on|off`, `open:<index>`, `exit`.

## Measuring

1. Capture: `adb exec-out screencap -p > shot.png`; hierarchy:
   `adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml`.
2. Parse bounds with `research/4.2-evidence/harness/uiparse.py` and compare to the MX reference
   values in `docs/4.2/PLAYBACK_UI_SPEC.md` (toolbar 0,63-1920,189; seek bar 141-1779;
   transport 833-954; drawer 1395-1910, rows 63-819; subtitle box bottom 723).
3. For anything canvas-drawn (HUDs, ripples) use pixel statistics: crop the slot, compare mean
   and standard deviation with the same slot when the element is absent.
4. Save every capture under `research/4.2-evidence/<round>/{screens,trees,notes}` and add a
   manifest line; a finding without a capture + measurement is not a finding.

## Rules

- `input tap` is unreliable in this container: use `input swipe x y x y 80` (press-release).
- The first touch after the system bars hide is consumed by the system; prime once.
- Port 8080 serves `prototype/4.2/serve`; restart it yourself if a link is needed.

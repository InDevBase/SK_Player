# Design previews

These PNGs are **design previews rendered from the app's layout specifications**,
not screenshots captured from a device.

| File | Screen |
|---|---|
| `home.png` | Folder home (portrait, 360 × 800 dp) |
| `folder.png` | Inside a folder (portrait, 360 × 800 dp) |
| `player.png` | Landscape player with the new Aspect button (800 × 360 dp) |
| `network.png` | Network stream screen with Paste Link (portrait, 360 × 800 dp) |

They are produced by `tools/make_previews.py` using the same palette, spacing,
control sizes and icon geometry as the Compose implementation. To regenerate:

```bash
python3 tools/make_previews.py
```

For real device captures, install the APK and run:

```bash
adb exec-out screencap -p > home.png
```

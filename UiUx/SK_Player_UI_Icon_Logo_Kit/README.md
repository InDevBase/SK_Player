# SK Player UI Asset Kit

A small, original SVG asset pack for the SK Player interface refresh.

## Contents
- `logo/sk-player-logo.svg` — full app mark with dark rounded-square background.
- `logo/sk-player-adaptive-foreground.svg` — foreground artwork for an Android adaptive icon (transparent background).
- `icons/` — matching 24x24 outline playback and settings icons.

## Usage
- SVG icons use `currentColor`; set the tint in your app theme.
- Recommended UI palette: deep navy `#091321`, blue `#1768F5`, cyan `#43B5FF`, white `#F7FBFF`.
- Keep icon stroke weight consistent; render at 24dp or 28dp as appropriate.
- For Android production builds, convert the logo artwork to the raster/vector formats required by the existing project and place it in the existing launcher/adaptive icon resource structure. Do not replace existing app IDs, package names, or signing configuration.

## Important
This is an original concept asset pack, not official MX Player branding. The UI refresh should preserve the existing app architecture and playback engine.

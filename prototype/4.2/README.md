# SK Player 4.2 — interactive prototype

Open `index.html` from this folder (no build step; `style.css` and `app.js` sit beside it).
For a phone, use the published HTTPS link in `docs/4.2/FINAL_RESEARCH_AUDIT.md` §6.

| file | contents |
|---|---|
| `index.html` | markup only (icons are an inline SVG sprite, all paths original) |
| `style.css` | the design tokens from `docs/4.2/DESIGN_SYSTEM.md` |
| `app.js` | interaction: chrome toggling, gestures, drawer, sheets, lock |
| `check.js` | 37 behavioural checks through the Chrome DevTools Protocol (`node check.js`) |
| `shots.js` | captures `docs/4.2/screenshots/*.png` at 2× |
| `publish_sync.sh` | builds the FreePi Sites copy (that host strips inline scripts, so the copy references `app.js?_fpf=1`) |

Geometry in the prototype is the *measured* MX reference: 56 dp top band, 50 dp seek
row, 46 dp transport row, six 56 dp slots with lock pinned left and the trio centred,
196 dp drawer, 20/14/38 % scrim.

What it does not do: decode video, real aspect resizing (CSS scale only), audio tracks,
PiP, pinch zoom, sensor rotation.

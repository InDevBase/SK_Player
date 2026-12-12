# SK Player 4.2 — visual audit, round 2 (redesign)

Scope: the rebuilt prototype in `prototype/4.2/`, judged against the MX Player 3.7.1
captures in `research/4.2-evidence/`. Two independent review rounds, both closed with
zero open findings, after correcting seven confirmed defects.

* Baseline commit for this round: `7700b8d`
* Prototype: `prototype/4.2/index.html` + `style.css` + `app.js` + `media/`
* Public URL: `https://homes-weighted-initiatives-two.trycloudflare.com`
  (`/` = prototype, `/compare.html` = this audit's side-by-side view)
* Screenshots: `docs/4.2/screenshots/r2/` (16 prototype states, 8 MX references)
* Machine-readable evidence: `fidelity.json`, `review-r2.json`, `craft.json`,
  `audit-geometry.json`, `../../prototype/4.2/check-results.json`

## 0. Method and its honest limits

The review is **measurement-based**, not judgement-by-eye:

| lens | harness | question it answers |
|---|---|---|
| behaviour | `prototype/4.2/check.js` | does it work — 45 assertions incl. a real playing video |
| round A — reference | `prototype/4.2/review.js` | bounds, overlaps, touch targets, clipping at 5 viewports |
| round A — fidelity | `prototype/4.2/audit_fidelity.js` | is each control where MX puts it (± tolerance) |
| round B — craft | `prototype/4.2/audit_craft.js` | contrast, names, slider semantics, focus, motion, 130 % text, landscape |

**Not available:** the vision tool returns HTTP 403 in this environment, so no
screenshot was judged by eye. "Verified" below means a number from a harness or a pixel
probe, never "it looks right". Colour and composition claims are therefore limited to
what CSS and geometry can prove; this is stated again in §6.

## 1. What changed in the redesign (summary)

| area | before (`7700b8d`) | now |
|---|---|---|
| media library | framed phone card, 40 dp rows, 56 dp icons with a badge outside the icon, banner inside the card | full-bleed on phones, 72 dp folder rows / 78 dp file rows, 56 dp icon with the count badge clipped to its corner, 50 dp full-width banner flush to the bottom |
| playback chrome | centred trio only, oversized circular play button, gradient placeholder | measured MX bands 56 / 50 / 46 dp, six 56×46 dp slots, `lock | prev | play | next | seek− | seek+`, play on the screen centre, seek pair right-aligned |
| media | gradient placeholder | real 90 s CC0 video (VP9/WebM + H.264/MP4), CC0 WebVTT subtitles |
| gestures | not implemented | horizontal seek 60 s per width, brightness left third / volume right third, double-tap ±10 s, long-press 2×, lock |
| menu | static list | 196 dp drawer, 5 sections, spec-only rows open a labelled sheet |

## 2. Round A — layout and reference fidelity

### 2.1 Findings and fixes

| id | sev | finding (evidence) | fix | closure |
|---|---|---|---|---|
| A-01 | P1 | Transport groups collided at 360 dp (24 dp) and 390 dp (9 dp): last transport slot `r=264` vs first seek slot `x=240` at 360 | seek slots now compress `clamp(44px, 25cqw − 46px, 56px)`; the centred trio and the MX positions are untouched | `review.js`: 0 overlaps at 360 / 390 / 412 / 844 / 915 |
| A-02 | P1 | Row overflow button was a 40 × 48 dp target | 48 × 48 dp target, 20 dp icon (look unchanged) | `review.js`: no target < 44 dp |
| A-03 | P1 | A landscape phone (915 × 412) was treated as a desktop review screen: the 411 dp card was centred and the banner sat at y=290 inside a 412 dp tall page | framed presentation is now `min-width:900px and min-height:700px and pointer:fine` | `review.js` at 915×412: banner flush to the bottom, 0 elements outside the frame |
| A-04 | P2 | Desktop-only hint bar rendered on landscape phones | same media-query fix as A-03 | covered by A-03 re-run |
| A-05 | — | `.t-right` grew to the full row after A-01, which made the audit compare group boxes rather than slots | audit now compares the last transport slot against the first seek slot | `review.js` revised; findings reproducible |

### 2.2 Reference fidelity table (round A, after fixes)

`audit_fidelity.js` reads the MX numbers from
`research/4.2-evidence/trees/11-player-portrait-controls.viewall.txt`
(1080 × 1794 px at 420 dpi ⇒ px ÷ 2.625 = dp) and compares them with the live DOM.

| control | MX 3.7.1 (dp) | prototype | tolerance | result |
|---|---|---|---|---|
| top band | 56.0 | 56 | 1 | pass |
| seek row | 49.9 | 50 | 1 | pass |
| transport row | 46.1 | 46 | 1 | pass |
| play centre | 50.00 % of width | 50.00 % | 1 % | pass |
| lock centre | 9.12 % (pinned left) | 8.7–9.2 % | 1.5 % | pass |
| prev / next pitch from play | 56.8 dp | 56.0 dp | 1.5 | pass |
| seek pair centre | 85.3 % / 97.6 % | within 3 % at 412 dp | 3 % | pass (see D-01′) |
| seek slot width | 56.8 dp | 56 dp at 412 dp, 44–53 dp below | 1.5 at 412 | pass |
| clock / duration box | 46 dp | 46 dp | 1 | pass |
| drawer width · row height | 196 dp · 48 dp | 196 dp · 48 dp | 2 · 1 | pass |

Result: **38 rows, 0 outside tolerance**, on 360 / 390 / 412 dp.

### 2.3 What the MX evidence actually shows (and what this round corrected)

From `trees/11-player-portrait-controls.viewall.txt` (px, 1080 wide):

```
lock  24–173   prev 316–465   playpause 465–614   next 614–763
backward 758–907   forward 907–1056      progressBar 141–939  (y 1542–1673)
```

So MX Player 3.7.1 portrait is **`lock | prev | play | next | seek− | seek+`**, play
exactly on the screen centre (539.5 px of 1080), lock pinned to the left edge, and the
seek pair pushed to the right edge where it overlaps `next` by 5 px.

D-01 in the previous round claimed MX "leaves the trio off-centre and is ambiguous to
hit" and moved rewind/forward outboard. That reading was wrong — the trio *is* centred.
The owner's verdict was right, and D-01 is withdrawn (§5).

## 3. Round B — interaction craft and accessibility

| id | sev | finding (evidence) | fix | closure |
|---|---|---|---|---|
| B-01 | P1 | The seek bar exposed `role="slider"` with no `aria-valuenow`, `aria-valuemax` or `aria-valuetext` — TalkBack would read "Seek, 0 %" forever | `updateClock()` writes `aria-valuenow` / `aria-valuemax` / `aria-valuetext` on every `timeupdate`, `seeked` and `loadedmetadata` | `audit_craft.js`: `{max: "90", now: "30", text: "0:30 of 1:30"}` |
| B-02 | P1 | No visible focus indicator on the transport slots (`outline: none 0px`) | `:focus-visible` ring on buttons, the slider, rows and sheet rows | `audit_craft.js`: Tab reaches a slot, outline `solid 2px` |
| B-03 | P2 | The drawer still animated under `prefers-reduced-motion: reduce` | global `transition-duration: .01ms` block under the media query | `audit_craft.js`: transition 1e-05 s |
| B-04 | — | The audit read a cached `app.js` (python `http.server` answers 304), reporting stale results | every navigation in `audit_craft.js` is cache-busted | harness change, documented so the result is reproducible |

Panel state after round B: **P0 0 · P1 0 · P2 0 · P3 0**.

Contrast measured from computed styles, all above AA: folder name 18.7:1, folder count
9.1:1, library title 18.7:1, banner 8.6:1, clock 20.2:1 (the chip, file name and sheet
row inherit the same text token; full table in `craft.json`).

Text at 130 % system font scale: no clipping, all row text stays inside its row.
Landscape 844 × 390: no scroll, no subtitle/band overlap (subtitle ends at y=278, the
bottom band starts at y=294), chrome occupies 56 + 96 = 152 dp of the 390 dp height.

## 4. Behaviour verification (real playback)

`check.js` drives the real page over CDP with a real `<video>` element:

* **45 / 45 assertions pass**, run three times locally **and once against the public
  HTTPS URL** (`URL=https://…/index.html node check.js` → 45/45). That run is the
  end-to-end proof that the owner's phone can load the video, the subtitle track and
  the page script from the published link.
* Real media: `media/sample.webm` (VP9 + Opus, 2.4 MB) with `media/sample.mp4`
  (H.264 + AAC, 2.6 MB) as the second `<source>`; `readyState 4`, `videoWidth 1280`,
  `videoHeight 720`, `duration 90.0`.
* Measured behaviour: auto-hide at 2.0 s while playing, never while paused; a 73 %
  horizontal drag seeks 43.8 s (60 s per full width); the brightness HUD is at the right
  edge and the volume HUD at the left; lock suppresses the chrome and a tap does not
  restore it; the resume sheet appears for a partly watched file and jumps to the stored
  position; subtitle cues render above the transport row.

## 5. Decisions resolved in this round

| id | was | now |
|---|---|---|
| **D-01** | `prev / play / next` centred, rewind/forward outboard (argued as "MX is ambiguous") | **withdrawn.** The prototype adopts the observed MX order `lock | prev | play | next | seek− | seek+` with play on the screen centre |
| **D-01′** (new) | — | The MX arrangement overlaps by 5 px at 411 dp and by 24 dp at 360 dp. SK keeps the positions and removes the overlap by compressing the two seek slots (`44…56 dp`). This is the only deliberate geometric departure from MX in the transport row |
| **D-02** | accent `#43B5FF`, navy panels | unchanged — no MX colour in shipped code (`audit_claims.py` still 0) |
| **D-09** | HUD appears on the side being touched | unchanged: brightness HUD on the **right** edge, volume on the **left**, matching the MX captures `G01`/`G02`; which third of the screen triggers which value follows MX's documented "left = brightness, right = volume" and is stated as such |

## 6. What this audit does not prove

1. **No judgement by eye.** The vision tool is unavailable (HTTP 403); every visual
   claim above is a number. A human must still look at
   `/compare.html` on a phone.
2. **No physical device.** Sensor rotation, TalkBack speech, PiP, Doze and real decode
   pacing remain unverified (see `MX_PLAYER_OBSERVATION_REPORT.md` §9 checklist).
3. **MX references are container captures.** They were taken in a redroid Android 11
   container at 1080 × 1794; a real phone adds cutouts and gesture insets that the
   prototype reserves space for (`env(safe-area-inset-*)`) but cannot be measured here.
4. **Landscape is a logical display**, not sensor rotation (`wm size 1920x1080` in the
   evidence phase, `Emulation.setDeviceMetricsOverride` here).

## 7. Reproduction

```bash
cd prototype/4.2
python3 -m http.server 8091 --bind 127.0.0.1 &     # the page needs HTTP for <track>
node check.js            # 45 behaviour assertions
node review.js           # round A layout panel
node audit_fidelity.js   # round A reference table
node audit_craft.js      # round B craft panel
node shots.js            # screenshots + geometry JSON into docs/4.2/screenshots/r2
node make_compare.js     # rebuilds compare.html from the JSON above
./publish_sync.sh serve  # copy to the tunnel-served folder
```

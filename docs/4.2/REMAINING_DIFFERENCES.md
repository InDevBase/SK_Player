# SK Player 4.2 — remaining differences from the reference

Scope: what is still different between the prototype (`artifacts/4.2/sk-player-4.2-playback-demo-debug.apk`,
commit `2d6a23c`) and MX Player 3.7.1, with the measurement behind each line. Nothing here
is a redesign proposal; it is an inventory for the owner's decision.

Sources: `research/4.2-evidence/arch/` (MX runtime captures),
`research/4.2-evidence/apk/` (prototype captures), `research/4.2-evidence/apk/audit.json`
(38 geometry checks), `research/4.2-evidence/apk/hit-tests.tsv` (touch tests).

## 1. Layout — measured deltas

| # | element | MX Player 3.7.1 | SK 4.2 prototype | delta | note |
|---|---|---|---|---|---|
| L-1 | transport row | lock 24–173 · prev 316–465 · play 465–614 · next 614–763 · seek− 758–907 · seek+ 907–1056 | lock 24–173 · prev 316–465 · play 465–614 · next 614–763 · seek− 763–912 · seek+ 912–1061 | seek pair **+5 px** (1.9 dp) | SK lays the six slots as one row with edge spacers, so the pair lands 5 px right. MX's own `next` (ends 763) and `seek−` (starts 758) **overlap by 5 px**; SK never overlaps |
| L-2 | overflow button | 40 × 48 dp (icon column) | 40 dp icon inside a **48 × 48 dp** target | touch box +8 dp | deliberate: 40 dp is below the 48 dp minimum |
| L-3 | decoder control | 48 dp icon button (`decoder`) | 48 dp slot with a small **"HW" text badge** | visual | MX uses an icon, SK a badge; both open the decoder choice |
| L-4 | subtitle position (chrome up) | text box `0,1390–1080,1542` — bottom exactly at the chrome top (1542) | text sits ~`1616–1658` | **≈ 110 px (42 dp) lower** | SK feeds Media3 a bottom padding derived from the chrome height (+4 dp); MX anchors the subtitle to the band edge. Visible difference |
| L-5 | subtitle position (chrome hidden) | `0,1733–1080,1885` | follows the same Media3 padding (no chrome → no padding) | not measured | |
| L-6 | locked state | drawn on a custom canvas: **no view nodes, no a11y nodes** | 48 dp chip at the left centre (24 dp inset), chrome hidden | not comparable | MX's chip geometry is unmeasurable; SK's position is a choice |
| L-7 | seek gesture HUD | canvas-drawn, no nodes | card at the top centre: target time, `/ duration`, `±delta`, thin progress line | not comparable | visual parity not claimed |
| L-8 | drawer anchor | first row at `y = 63 px` (status-bar inset) | panel starts 8 dp below the inset, 8 dp from the right edge | +8 dp | SK keeps a small margin |
| L-9 | aspect dialog | title + 12 rows + footer, ~1510 px tall | 92–98 % height dialog, rows scroll, footer pinned | same content | row heights 48 dp in both |
| L-10 | landscape toolbar | 48 dp, five actions: playlist · decoder · subtitle · audio · overflow | 48 dp, same five | none | verified in `S01` |
| L-11 | landscape transport | prev/play/next 102.5 dp each, play centre 959.5 | same pitch, play centre 960 | ≤ 0.5 px | verified by the audit |

Everything else in the grid — toolbar 56 dp (63–210 px), seek row 50 dp (1542–1673),
transport 46 dp (1673–1794), drawer 196 dp wide with 48 dp rows, 12 aspect rows, audio
track rows, locked screen exposing only the unlock chip — matches the dump.

## 2. Gesture behaviour — what matches, what is not verified

| gesture | MX 3.7.1 (measured) | SK 4.2 prototype | status |
|---|---|---|---|
| tap on video | toggles chrome | toggles chrome | match |
| double tap left / right | −10 s / +10 s, side ripple | same, ripple + `±10 s · time` | match |
| double tap centre | not captured in the observation set | play / pause | **unverified parity** |
| horizontal drag | 60 s per screen width, duration independent | identical constant (`MX.SEEK_WINDOW_S = 60`) | match |
| vertical drag, left third | brightness; HUD drawn on the **right** edge | identical | match |
| vertical drag, right third | volume; HUD drawn on the **left** edge | identical | match |
| long press | temporary 2× while held | 400 ms hold → 2×, restored on release | match in behaviour; the exact MX threshold was not measured |
| pinch | not injectable in the container | 1×–4× zoom, one-finger pan while zoomed, reset via `Video zoom → Fit` | **unverified parity** |
| lock | every touch swallowed, only the chip reacts | identical (verified: `locked=true`, taps ignored) | match |
| chrome auto-hide | 1.35–2.16 s over five runs, never while paused | fixed 2.0 s (Settings: 1.5 / 2 / 3 s), never while paused | match; SK exposes the timing |
| seek while dragging | live preview | live preview, commits on release | match |

## 3. Verification evidence backing this table

| item | result |
|---|---|
| build | `:playerdemo:assembleDebug` → `BUILD SUCCESSFUL`, 35 tasks, APK 24,576,211 bytes, SHA-256 `89db8cb4…4807d` |
| production regression | `:app:testDebugUnitTest --rerun-tasks` → **25 suites, 335 tests, 0 failures, 0 errors, 0 skipped**, 3 m |
| production code | `git diff --name-only develop/4.1 -- app/` → **0 files** |
| geometry audit | 38 / 38 checks pass (`apk/audit.json`), portrait and landscape |
| state captures | 30 prototype states, each PNG + uiautomator dump + meta (`apk/manifest.tsv`) |
| touch evidence | logcat chain `onTap 540.0,1734.0` → `resolve play` → `togglePlay before=true state=3` → `playing=false` |
| decode evidence | `MediaCodec: [OMX.google.h264.decoder] setting surface generation`, `readyState 4`, 1280 × 720 |
| unresolved | re-entering the player from the in-app library loses touch until relaunch; no physical device; container stopped after the audit run, so no new captures |

## 4. Status after the landscape refinement round (this build)

| item | status |
|---|---|
| L-2 overflow 48 dp target | kept (accessibility floor), 3.8 dp residual on the audio/overflow boundary |
| L-3 decoder badge | **resolved** — icon in the measured 48 dp slot |
| L-4 subtitle 42 dp too low | **resolved** — bottom now on the chrome edge (0.35 fraction, 702 px) |
| L-5 subtitle with chrome hidden | **resolved** — same measured padding |
| L-6 locked chip | **resolved** — transport slot 24–173 × 831–954 |
| L-7 seek HUD | unchanged (card at the top centre; MX draws on canvas) |
| L-8 drawer margin | unchanged (8 dp inset) |
| L-1 / D-5 landscape seek pair | **resolved by product decision** — hidden by default, opt-in in Settings |
| D-3 seek row | **resolved** — bar 141–1779, 8 dp timestamp insets |
| D-7 lock position | **resolved** |
| D-11 / D-12 HUD slots | verified by pixels (deltas 114.6 / 36.9) |

See `docs/4.2/LANDSCAPE_REFINEMENT.md` for the full evidence table and the five defects
found while verifying (library re-entry, stale gesture lambdas, frozen clock, first-touch
loss, portrait re-check).

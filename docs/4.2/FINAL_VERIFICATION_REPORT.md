# Final verification report — v4.2.0-preview.3 (feature round)

Scope: the owner's rejection of "UI ready = done". What was actually built, what was proven on the
device, what is still open. No claim in this file is based on "it compiles".

## 1. Owner-named gaps

| gap | state before | state now | proof |
|---|---|---|---|
| Picture-in-Picture | missing entirely | real Android PiP with play/pause action, chrome stand-down, position kept | `dumpsys activity activities` → `mode=pinned`; `pip-toggle` flipped to `playing=false`; `pip-demo.mp4`; `F08/F09/F10` |
| Sound Boost | missing | real `LoudnessEnhancer`, opt-in, +0…+6 dB, clipping warning ≥4 dB, live read-back | `SKSTATE … boostDb=4.0 readBack=4.0 session=585 eq=true`; `F01/F02` |
| Equalizer | missing | real 5-band `Equalizer` + device presets | `F03`, `notes/equalizer.xml`, `eq=true` only with a live session |
| Menus that pretend | 3 dead rows | 0 dead rows; unsupported ones say why | `COMPLETE_FEATURE_INVENTORY.md` placeholder count = 0 |

## 2. Full gates

| gate | command | result |
|---|---|---|
| prototype unit tests | `:playerdemo:testDebugUnitTest` | **18 / 0 failures** (5 new this round) |
| production regression suite | `:app:testDebugUnitTest --rerun-tasks` | **335 / 0 failures** |
| device hit tests | `apk_hit_test.sh` | **12 / 12 PASS** |
| portrait structural audit | `apk_audit.py --only portrait` | **29 / 29** |
| landscape structural audit | `apk_audit.py --only landscape` | **14 / 14** |
| production source untouched | `git diff develop/4.1 -- app/` | **0 files** |
| build | `:playerdemo:assembleDebug` | BUILD SUCCESSFUL |

## 3. Feature verification, area by area

| area | verified on device | method |
|---|---|---|
| PiP enter/exit/action | yes | stack mode, state read-back, screenshots, video |
| Sound Boost applied | yes | effect read-back in dB, not the UI label |
| Equalizer bound | yes | `eq=true` only after `Equalizer(0, sessionId)` succeeded; presets read from device |
| Audio focus | source + attributes | `setAudioAttributes(..., handleAudioFocus = true)` |
| Subtitle colour / box / lift | yes | `pad` 0.33 → 0.27 with lift; yellow capture `F05` |
| Queue next/prev | yes | duration changed 30 s → 20 s on `next` |
| Share | yes | `ACTION_SEND` chooser path, failure toast when nothing can handle it |
| Video information | yes | real codec/resolution/fps/decoder values in `F06`, `notes/videoinfo.xml` |
| Drawer discoverability of the new menus | yes | `F07-drawer-audio.png` |
| Chrome geometry | unchanged | portrait 29/29, landscape 14/14 after the build |

## 4. New defects found and fixed in this round

Six, two of them HIGH (`G-01` audio session, `G-02` PiP). Full table with reproduction and fix in
`AUDIT_FIX_HISTORY.md`; independent review notes in `GLM_AUDIT_FINDINGS.md`.

## 5. What is still not working (explicit)

| item | status | why |
|---|---|---|
| Background media notification / `MediaSessionService` | **PARTIALLY WORKING** | playback survives backgrounding while the process lives, but no service/notification; scheduled P-6 |
| Resume position / history | **MISSING** | no persistent store; needs a design for completion handling |
| Shuffle | **PARTIALLY WORKING** | flag set on the real player, but the demo queue has one item |
| Subtitle timing sync | **MISSING** | listed as unsupported rather than faked |
| A-V sync, stereo mode | **UNSUPPORTED** | not in the public Media3 1.4.1 API |
| Decoder switching (HW/SW) | **UNSUPPORTED** | single renderer path; would need a custom renderers factory |
| Delete / rename | **UNSUPPORTED** | demo media is read-only inside the APK |
| Online subtitles | **UNSUPPORTED** | needs a network service |

## 6. Hardware / environment blockers (not PASS)

| item | status |
|---|---|
| Touch latency, 120 Hz feel | BLOCKED — container only |
| Sensor-driven rotation | BLOCKED — rotation driven by `wm size` |
| TalkBack speech output | BLOCKED — semantics audited, speech not heard |
| Bluetooth / headphone routing | BLOCKED |
| Doze, PiP with screen off, thermal | BLOCKED |
| Hardware decoder names, HDR, real decode pacing | BLOCKED — container reports `OMX.google.h264.decoder` |
| Two-finger pinch injection | BLOCKED — exercised via debug commands only |
| GLM as an automated reviewer | BLOCKED — provider key unavailable to the SDK; local review protocol used (stated in `GLM_AUDIT_FINDINGS.md`) |
| Visual review by model | BLOCKED — `look_at_image` returned HTTP 403; all visual claims are measured bounds/deltas |

## 7. Release

`v4.2.0-preview.3` — assets, sizes and SHA-256 are listed in `EVIDENCE_MANIFEST.md` §preview.3 and
were re-downloaded and hashed after upload.

APK: 26,996,622 B · SHA-256 `fe68ad16eaed77963e915951dee03af8718c0ad9279b4b08838ccc1b476b38e0`

## 8. Verdict

- The two features the owner named are **really implemented and verified**, not simulated.
- No dead control remains in the player menus.
- Production code, 4.1 and monetization are untouched; the 335 production tests still pass.
- The player is **not** complete: the background service, resume history and subtitle sync are open
  and listed above. Anything requiring hardware is marked BLOCKED, not PASS.

---

# Final verification — integrated preview.4

Commit `9794bdb`, build `app-preview.apk` (`com.skplayer.app.preview`), APK size 25,794,480 B.

| check | command / method | result |
|---|---|---|
| production unit tests | `:app:testDebugUnitTest --rerun-tasks` | **345 / 345 pass**, 0 skipped |
| preview unit tests | `:app:testPreviewUnitTest` | 345 / 345 pass |
| portrait hit test | `harness/p4_hit_test.sh` | **14 / 14 PASS** |
| landscape toolbar | `harness/p4_land_toolbar.sh` | **7 / 8** — `land-double-tap-forward` cannot be injected with adb; the rule is covered by `IntegrationPolicyTest` |
| decoder read-back | `SKSTATE` | `decoder=OMX.google.h264.decoder kind=software` |
| background audio | position across 6 s on the launcher | `17546 → 31657 ms`, `PlaybackService` present, 0 `startForeground` violations |
| sound boost | `SKSTATE` | `session=1737 boostDb=4.0 readBack=4.0` (screen-owned engine) |
| sync offsets | `suboffset:500`, `avoffset:250` | `subOffset=500`, holder persists per clip |
| queue / loop / shuffle | `next`, `loop:ALL`, `shuffle` | `q=0→1`, Loop All advanced `q=1→2` at the end, Shuffle Next picked a different clip |
| resume position | watch with chrome hidden, Back, read prefs | `pos:demo42/demo_4x3.mp4 = 20024 ms` (previously a stale value) |
| PiP | Home while playing | `mode=pinned`; action glyph matches the state after the fix |
| stability | 10 seeks + 2 landscape round trips | 0 crashes, 0 ANRs, PSS 185 → 193 MB, janky 74/467 (15.85 %) |
| audit loop | rounds 4 → 10 | round 10: **0 critical, 0 high**; 4 medium / 5 low open and documented |

## Honest status of the mission's Phase 3 list

| feature | status |
|---|---|
| PiP + lifecycle | PASS (emulator) |
| background audio | PASS (emulator); **system notification NOT delivered**, stated |
| Sound Boost | PASS with effect read-back |
| equalizer | PASS with effect read-back |
| resume / history | PASS |
| real queue + shuffle | PASS after the round-7 fix |
| subtitle timing | PASS |
| A/V sync | PASS through the production renderer (delay only; the negative buttons were removed) |
| stereo / channel mode | NOT SUPPORTED, explained in the UI |
| HW/SW decoder selection | PARTIAL: preference reorders selection on rebuild; no mid-playback switch |
| properties / rename / delete / share | share works; rename/delete blocked by read-only packaged media (packaging decision) |
| settings persistence | PASS |
| landscape controls and gestures | PASS except adb double-tap injection |

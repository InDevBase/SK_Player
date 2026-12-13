# Autonomous work progress — SK Player 4.2 feature round

Branch `develop/4.2`, worktree `/home/ubuntu/SK-4.2`, baseline `b78f8ed`.
Every checkpoint was committed; production diff (`git diff develop/4.1 -- app/`) stays empty.

## Checkpoints

| # | phase | result | evidence |
|---|---|---|---|
| 0 | environment / model check | dev model `deepseek-v4.1-flash` via `free-pi`; GLM ids resolve but an SDK prompt fails with `No API key found for undefined` → local reviewer protocol used | this doc §3 |
| 1 | feature discovery (MX, 4.1, 4.2, monetization) | `COMPLETE_FEATURE_INVENTORY.md` (52 rows) | — |
| 2 | PiP implementation | real PiP: manifest flag, policy, activity hooks, action receiver, chrome stand-down | `mode=pinned` in `notes/pip-stack.txt` |
| 3 | Sound Boost + Equalizer | `AudioEnhance.kt` on the live session, opt-in, capped, read-back verified | `notes/boost-report.txt`: `boostDb=4.0 readBack=4.0` |
| 4 | real menus | Sound Boost, Equalizer, Subtitle style, Video information; fake rows replaced by explicit unsupported notes | `F01…F07` screenshots |
| 5 | queue / navigation / share | prev/next drive a real queue; share opens the system chooser; library taps and Back work again | `dur=20000` after `next` |
| 6 | tests | 18 prototype unit tests (was 13) + 12/12 device hit tests | `playerdemo/build/test-results` |
| 7 | evidence | 10 feature screenshots, PiP demo video, walkthrough video | `research/4.2-evidence/features/`, `artifacts/4.2/video/` |
| 8 | release | `v4.2.0-preview.3` with verified assets | release page |

## Defects found and fixed during this round

1. **Audio session never attached** — `session=0`, so Sound Boost and the equalizer were silent
   no-ops. Fixed by taking `exo.audioSessionId` on `STATE_READY` *and* after `prepare()`; verified
   `session=577`, `eq=true`, `readBack=4.0`.
2. **`ShortRange` / `Short` mismatches** — equalizer band APIs are `Short`; fixed and the range is
   now `eqBandMin/eqBandMax`.
3. **Private composables** — `DialogShell`/`OptionRow` were file-private, so the new dialogs could
   not compile; made `internal`.
4. **Empty `onOpenClip`** — after the activity rewrite, library taps did nothing; wired again.
5. **PiP chrome** — the toolbar would have drawn inside the PiP window; now gated by
   `PipPolicy.chromeVisible`.
6. **Fake rows** — "Stereo mode", "AV sync", "Synchronization" were silent spec panels; they are now
   labelled unsupported with a reason instead of pretending.

## Blocked / not verifiable here

| item | reason |
|---|---|
| GLM as an automated reviewer | provider credentials are not available to the SDK; the local reviewer protocol (independent pass over source + evidence) was used instead |
| physical device behaviour | no hardware: sensor rotation, TalkBack, Doze, BT routing, HDR, thermal |
| pinch gesture injection | adb cannot inject reliable two-finger sequences; exercised through debug commands |
| background media notification | requires the `MediaSessionService` step (P-6), deliberately deferred |

## Next actions

1. Owner review of `v4.2.0-preview.3`.
2. On approval: P-1 extraction into `app/ui/player/`.
3. Then P-6 (`MediaSessionService`) as its own design + regression pass.

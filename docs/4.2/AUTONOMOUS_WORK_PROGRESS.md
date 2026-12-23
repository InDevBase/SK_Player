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

---

# Integration round (preview.4)

Branch `develop/4.2`; the sanctioned integration of the approved player into `app/`.
Checkpoints are commits; the audit loop is driven by `harness/audit_runner.py`.

| # | phase | result | commit |
|---|---|---|---|
| 1 | multi-model automation | GLM could not be driven through the SDK (`No API key found for undefined`); solved by driving the real CLI in a pty (`harness/glm_pty.py`) with model-header verification, plus a resumable runner (`harness/audit_runner.py`) | `791769c` |
| 2 | integration into the real app | `app/src/main/java/com/skplayer/app/ui/player4/` on the production Media3 stack, isolated id `com.skplayer.app.preview`, production manifest +1 activity | `fc6854a` |
| 3 | engine ownership and features | process-owned engine for background audio, screen-owned otherwise; resume/history, sync offsets, decoder preference, real queue | `d0fde87` |
| 4 | audit round 4 (independent) | 17 findings incl. **1 critical** (background audio never worked) | report `audit/round-4-glm.md` |
| 5 | fixes + re-verify | all confirmed findings fixed; settings sheet crash found and fixed | `d7ece27` |
| 6 | audit round 5 | 17 findings, 2 high (decoder read-back empty, effect stand-down dead code) | `audit/round-5-glm.md` |
| 7 | fixes | decoder read-back works (`OMX.google.h264.decoder · software`), A-B dialog, per-clip offsets, persisted orientation, layout-time seek geometry | `50a326f` |
| 8 | audit round 6 | 3 high (effect leak in `open()`, listener leak per visit, failure channel missing for the shared engine) | `audit/round-6-glm.md` |
| 9 | fixes + docs | listener removed on detach, external failure channel, brightness/volume honesty; integration and performance reports | `37d4078` |
| 10 | audit round 7 | 2 high (reopen reset the engine; Loop All / Shuffle were flags on a one-item timeline) | `audit/round-7-glm.md` |
| 11 | fixes | adopt the running engine on reopen, real queue advance and shuffle, live-position double-tap, decoder as snapshot state | `564d8c1` |
| 12 | audit round 8 | re-audit of the round-7 fixes; report and result in `audit/round-8-glm.md` | this round |
| 13 | release | `v4.2.0-preview.4` with the integrated APK, walkthrough video, comparison PDF, screenshots, audit reports | — |

## What was actually checked on the device

* `SKSTATE owner=process|screen`, `decoder=OMX.google.h264.decoder kind=software`,
  `session=1737 boostDb=4.0 readBack=4.0`, `clip=… q=… loop=ALL shuffle=true`.
* background audio: position `17546 → 31657 ms` while on the launcher, `PlaybackService` present,
  0 `startForeground` violations.
* reopen with background audio: queue index preserved (`q=1`), position continued (`2344 → 12381`).
* Loop All advanced `q=1 → q=2` at the end of the clip; Shuffle Next moved to a different clip.
* hit test 14/14, landscape toolbar 7/8 (the failure is adb's double-tap injection limit).
* stability: 0 crashes/ANRs over 10 seeks and two landscape round trips; PSS 185 → 193 MB.

## Blocked (never reported as PASS)

Physical-device behaviour (sensor rotation, thermal, Doze, HDR, Bluetooth/headphone routing,
TalkBack speech, 120 Hz touch latency), real double-tap injection, and the system media
notification (the foreground-service start trips Android's deadline from this screen).

---

# Preview.6 / release-candidate completion round

Worktree `/home/ubuntu/SK-4.2`, branch `develop/4.2`, starting checkpoint `02df8b5`.
Commits: `52346c1` (recovered round-19/20 evidence), `a253144` (preview.6 code, fixes, harness,
docs). No other branch or worktree was modified (`develop/4.1`, `main`, `release/3.5.1-playstore`,
`feat/4.1-monetization` untouched).

| phase | result | evidence |
|---|---|---|
| recover state | reconciled stale round 4/14/15 `running` entries (reports exist); round 21 failure (free capacity) recorded; uncommitted p4/p5 captures committed | `docs/4.2/audit/state.json`, `runner.log` |
| round-19/20 fixes | G19-01..06 and G20-01..11 fixed; preview restore/picker/network routing; pending share null-wipe fixed | `Round22PolicyTest` + `p6_suite` |
| features | system picker → 4.2 player; process-scoped sleep timer (background + after screen exit); MediaStyle notification with reachable Stop; library metadata in Properties; "Play from beginning" start policy | `harness/p6_suite.sh` 16/16 |
| emulator-only defects | E6-01 Stop hidden in Android 11 shade; E6-02 settings row stale (Compose strong skipping); E6-03 "Play from beginning" resumed; E6-04 sleep timer screen-scoped; E6-05 background-audio external/library open paused + duplicate legacy notification; E6-06 critical nested-scroll crash in Video info / Sound Boost / Equalizer / Subtitle style dialogs | fixed; `bg-*`, `settings-refresh-stays-open` and `dialog-sweep-19-no-crash` checks |
| performance | decoder polling removed, failure polling replaced, hidden chrome ticker 5→1 Hz, subtitle state write guarded, entries snapshot state; paired A/B burst jank 5.71→2.30 % and 9.13→3.29 %; background CPU unchanged (software decode dominates) | `PERFORMANCE_REPORT.md`, `perf-*.tsv` |
| tests | 366 JVM tests (354 preserved + 12), p4 hit 14/14, landscape 7/8 (adb double-tap), p5 media 16/16, p6 suite 16/16 | logs in `/tmp/final*` copied into evidence at release |
| real-device-style runs | 10-cycle lifecycle stress 0 crashes; 300-file library stress; 65-min continuous playback with 30/60-min checkpoints | `lifecycle-stress.tsv`, `library-stress.tsv`, `longrun-65min.tsv`, `LONGRUN_REPORT.md` |
| captures | 39 screenshots (every screen/menu/dialog/gesture/PiP/boost/background notification), walkthrough + picker recordings, crash scan | `research/4.2-evidence/p6/`, `artifacts/4.2/video/sk-4.2-rc1-*.mp4` |
| GLM audit | round 22 attempted twice; model capacity unavailable (no report invented); local emulator pass found and fixed E6-01..07 (incl. 1 critical) | `GLM_AUDIT_FINDINGS.md` |
| release | release candidate 1 built and published (see `EVIDENCE_MANIFEST.md` §RC1) | GitHub pre-release `v4.2.0-rc1` |

## Not verified (unchanged limits)

* No physical Android device: sensor rotation, thermal, Doze, HDR, Bluetooth/headphone routing,
  TalkBack speech, true 60/90/120 Hz pacing.
* No Android 12+ device: PiP auto-enter and Android 13+ notification permission are code/unit
  checks; Android 11 paths were verified.
* Pinch and real double-tap injection impossible via adb on this container (debug/unit coverage).
* Residual emulator jank is dominated by the software H.264 decoder; large-library scroll on this
  container measured 61 % janky frames (300 items, 8 fast flings) — recorded in
  `library-stress.tsv`, not addressed in the shared 4.1 library UI this round.

---

# Native B2 checkpoint round (2026-12-23)

Starting checkpoint `e5a4f0d` (design + StreamBoost architecture). Owner asked for Resume Playback,
Auto Play Next, Rename, Hide folder and Delete in the approved B2 design implemented natively,
real-device verification on Emuly with screenshots + recording, an independent FreePi audit, and a
stop at the verified native B2 checkpoint before advanced StreamBoost / Playback Rescue engines.

| phase | result | evidence |
|---|---|---|
| prototype corrections | Resume Playback + Auto Play Next restored in Playback settings; video menu Rename threaded through MediaStore update, Hide folder explicit, Delete with cannot-be-undo confirmation; live preview redeployed | 128/128 live checks, 384/384 layout states, 25 previews regenerated, `design/evidence/` |
| research | platform MediaStore docs + source-level review of Aptura/Apache-2.0 (consent/delete pattern, folder key) and Asukaplayer/Apache-2.0 (folder routing); no code copied, no new dependency/permission | `design/research/RESEARCH_B2_NATIVE.md` |
| native B2 UI | new `ui/b2/` package (folders-only Home, 3-tab shell + tablet rail, Search, Sort, folder/video sheets, Settings subpages, Appearance palettes, Network URL/recents/favourites, real MediaStore rename/delete with system consent); preview MainActivity routes to B2App; Player4Activity Back now returns to existing B2 screen | `docs/4.2/NATIVE_B2_CHECKPOINT.md` |
| restored settings behaviour | Resume Playback + Auto Play Next bound to `Player4Prefs`; Media3 pause-at-end policy when Auto Play Next off + loop OFF; HUD/row action labels adapt to Resume setting | `android11-settings-behavior.log` (`SKSTATE`: auto-off pauses q=0/2; auto-on advances q=1/2; resume-off starts 0; resume-on resumes saved ms) |
| security | stream history URLs excluded from cloud backup/device transfer; no new permission/manifest or signing changes; consent-based MediaStore edits only | `backup_rules.xml`, `data_extraction_rules.xml`, RESEARCH doc |
| Emuly Android 16 | fresh install permission flow, folders-only Home, long-press/three-dot parity, real CC SRT, delete cancel/confirm, rename validation + write consent, local playback + Back state/history, hide/Undo + hidden recovery, search, sort/view, themes, playback switch persistence, clear history, legal, Network URL/recents/favourites, background-audio permission gate + disable stops service | **17/17 PASS**, `research/4.2-evidence/b2-native/emuly-tests.tsv`, `emuly-walkthrough.mp4` (15 MB), 25 screenshots |
| JVM tests | 375 existing + 12 new (B2 policy, durable restore guard, track group resolution, SessionWriter async now) | **387/387 pass**, `jvm-tests.log` |
| GLM audit round 23 | 12 findings (1 high, 4 medium, 7 low). Harness fixed (`--done-file`, working markers). High: B2 background audio permission/disable lifecycle; fixed with granted-only commit + service/engine teardown and covered by Emuly test. Other fixes: restore guard, IO offload, lazy search, 48 dp targets, adopt-only guard, dead state/casts/comments, stable track identity, KDoc, async session save | `audit/round-23-glm.md`, `AUDIT_FIX_HISTORY.md` |
| artifact | preview APK rebuilt and installed on Emuly (SHA-256 `d8a9990b...f3f7b`, 26,147,970 B; +565,210 B / +2.21% vs previous checkpoint, no new deps) | Emuly app-install job + `NATIVE_B2_CHECKPOINT.md` |

## Stopped at requested checkpoint

- Advanced StreamBoost engine / Pro entitlement wiring and buffering/caching controls are deferred; no
  dead StreamBoost switches are shown natively yet.
- Playback Rescue engine is deferred.
- Next action: owner review of the native B2 checkpoint, then approve/start the StreamBoost engine
  phase (benchmark plan + limits in `docs/4.2/design/STREAMBOOST_ARCHITECTURE.md`).

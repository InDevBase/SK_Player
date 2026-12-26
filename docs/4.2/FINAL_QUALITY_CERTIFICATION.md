# SK Player 4.2 — Final Quality Certification

Date: 2026-12-25
Branch: `develop/4.2` (base commit `c4b68c2`)
Subject: **release build type** of `com.skplayer.app` (versionCode 29, versionName `4.2.0`)

Certification was executed on local Redroid emulators because the Emuly cloud phone could not be
started during this pass (`POST /v1/phones/phone-vivid-whale/start` → `409 github_refused /
billing`). Physical-device-only items are marked **BLOCKED**.

| device | OS | role |
|---|---|---|
| `emulator-5554` | redroid Android 11 (API 30) | 3.5.2 → 4.2 upgrade compatibility |
| `localhost:5555` | redroid Android 11 (API 30) | 90-min continuous soak |
| `localhost:5556` | redroid Android 16 (API 36) | feature + network certification |

Build under test (post-fix final): `app-release-unsigned.apk` (SHA-256
`8867c02733366ee2f6798a27f5077cd87f38b11891c8a04e3e3b2db5a8caa422`), installed on the
emulators as a copy signed with this environment's debug key (test identity only):
`artifacts/4.2/release-final/sk-player-4.2.0-release-test.apk`
(SHA-256 `a0cd8ec561c696781057ea480ea4bbfef40789e69425c92fee6bae2928e11354`).
No production signing key was created and nothing was uploaded to Google Play.

Unit tests (post-fix): `testPreviewUnitTest` **403/403**, `testReleaseUnitTest` **403/403**
(0 failures, 0 errors). The earlier 401-test baseline was run against
SHA-256 `3670f05b…81b4c` before the G28 audit fixes and the sidecar fix.

---

## 1. Upgrade compatibility 3.5.2 → 4.2 — PARTIAL PASS (in-place BLOCKED, data PASS)

Evidence: `research/4.2-evidence/final-cert/upgrade/` (`upgrade-result.json`, `sk352_data.tar`,
`after_restore_prefs.txt`, `direct_upgrade_attempt.txt`, `42_home_after_restore.png`).

| Check | Result | Evidence |
|---|---|---|
| In-place signed upgrade 3.5.2 → 4.2 | **BLOCKED** | `adb install -r` over the installed signed 3.5.2 release → `INSTALL_FAILED_UPDATE_INCOMPATIBLE` (3.5.2 is signed with the SK Player Upload key; no production signing key exists, and creating/testing one is out of scope — BUG18) |
| Playback history and resume positions | **PASS** | Seeded 3.5.2 data restored under the 4.2 uid: 4.2 read `sk_positions` (`h_1fa34ae4…`, 9.9 s) and the 3.5.2 `sk_session`, restored the session in the 4.2 player, advanced and saved the entry to the end (`hd_…=20000`, `h_…=20000`, 20000 ms) |
| User settings and hidden folders | **PASS** | `library_sort=NAME` preserved → 4.2 home shows "sorted by Name A–Z"; hidden folder key `id:237490051` (B2AutoTest) preserved and still hidden in 4.2 home |
| Premium entitlement | **PASS (nothing to migrate)** | 3.5.2 had no entitlement store; 4.2 keeps Pro locked with no bypass |
| Data preservation | **PASS** | All 3.5.2 `shared_prefs` (`sk_positions`, `skplayer_library`, `sk_session`) preserved, readable and updated by 4.2 |

Limitation: because the 4.2 artifact cannot carry the upload signing key here, the true
in-place Android upgrade path was not exercised; the data-layer upgrade was exercised with the
real 3.5.2 data files.

---

## 2. Playback features (release build, Android 16 emulator) — PASS with BLOCKED items

Evidence: `research/4.2-evidence/final-cert/features/` (`features.tsv`, `features.json`, `screens/`).

| Check | Result | Detail |
|---|---|---|
| Local playback | PASS | MediaStore clip plays; frames rendered; history advances |
| Single-tap chrome | PASS | More options / Back nodes appear |
| Double-tap forward seek | PASS | shown position 1:28 → 1:42 after two taps on the right side |
| Swipe seek bar | PASS | position jumped 6 000 → 20 000 ms |
| Double-tap rewind | NOT VERIFIED | same code path as forward; retry adb tap timing was unreliable |
| Brightness gesture | NOT VERIFIED | window-brightness attribute not observable in this headless emulator |
| Long-press 2× speed | NOT VERIFIED | the 2× HUD is Compose canvas (no semantics); position sampling was too coarse to prove the speed change |
| Rotation landscape/portrait | **BLOCKED** | redroid headless display ignores `user_rotation` (`mRotation` stays 0) — not an app result |
| Screen lock control | PASS | controls hidden while locked; long-press unlock restores chrome |
| Decoder dialog | PASS | dialog opens from the toolbar; Settings → Decoder shows "Prefer software decoder" |
| Decoder prefer-software toggle | PASS | `prefer_sw` written to `sk_player_p4.xml` |
| Sound Boost dialog | PASS | LoudnessEnhancer gain steps +0/+2/+4/+6 dB, Off |
| Equalizer dialog | PASS | presets (Normal…Rock) + band sliders (screenshot `audio-equalizer.png`) |
| Audio Track dialog | PASS | track list + Disable |
| Stereo mode | PASS (honest no-op) | dialog states Media3 does not expose channel mixing in 1.4.1 |
| A/V sync + subtitle synchronization | PASS | offset dialogs with +50/+100/+200/+500 and Reset |
| Subtitle selector opens | PASS | "Select subtitle track" dialog |
| **Sidecar SRT auto-attach** | **PASS** | `SubtitleSidecars` now returns the sidecar content URI + MIME; it is threaded through `B2App` → `MediaEntry` → player queue extras → `QueueItem` → Media3 `SubtitleConfiguration`. Opening ClipOne from the library lists the sidecar track and marks it Selected (`harness/final_sidecar_test.py`, 7/7 PASS; `postfix/sidecar.tsv`, `postfix/screens/sidecar-attached.png`) |
| Multitrack audio list/switch | PASS | `multitrack.mkv`: English 440Hz + Hindi 880Hz listed; switching accepted |
| Multitrack embedded subtitles | PASS | "English SDH" listed + Disable |
| Background audio + notification | PASS | `id=4201` foreground notification, text "Playing in the background"; process stays alive in background |
| Notification controls | PASS | 4 actions (Previous / Play-Pause / Next / Stop); Pause → "Paused", Play → "Playing in the background" |
| Picture-in-Picture | PASS | HOME while playing → task `mode=pinned` (window bounds 440,1248–1038,1584) |

---

## 3. Network streaming (release build, local media server) — PASS

Harness: `harness/final_net_server.py`, `harness/final_network_test.py`; evidence
`research/4.2-evidence/final-cert/network/` (`network.tsv`, `network.json`, `screens/`).
The server was reached through `adb reverse tcp:8099`.

| Check | Result | Detail |
|---|---|---|
| HTTP progressive MP4 | PASS | `/mp4/stream.mp4` (long_120s), full 8 795 537 B fetched; rendered frames changing (frame diff 3.1) |
| HLS VOD | PASS | `/hls/index.m3u8` (10 s + 2 s segments); frames rendered (diff 2.2) |
| DASH VOD | PASS | `/dash/manifest.mpd`; frames rendered (diff 2.1) |
| Live HLS | PASS | rolling live playlist (no ENDLIST, advancing MEDIA-SEQUENCE); playlist polled 4→5 requests; frames rendered (diff 2.4) |
| StreamBoost enable | PASS | Network page switch persists `sk_stream_boost enabled=true` |
| StreamBoost session diagnostics | PASS | `sk_stream_boost_diag.xml` written: `mode=BOOST`, `buffer_target=50000`, `peak_kbps=2400`, `kind=VOD` |
| Network interruption + reconnect | PASS | server drop at 2 MB, 6 s outage recorded (`connection_dropped`, `rejected_during_outage`); player process alive and bytes resumed after outage (19.5 MB total served across retries) |
| Broken URL | PASS | 404 URL → no crash, process alive, no fatal exception |

---

## 4. 90-minute continuous playback soak — PASS

Harness: `harness/final_soak.py` on `localhost:5555` (release build, headless). Source: one
95-minute H.264/AAC 320×180 10 fps test clip (`long_95min.mp4`, 115 MB, MediaStore id 455).
Evidence: `research/4.2-evidence/final-cert/soak/` (`soak.jsonl`, `soak-summary.json`, `soak-end.png`).

| Metric | Result |
|---|---|
| Planned / actual duration | 92 min planned → **92 min 14 s** (11:42:50 → 13:15:04 UTC), 181 samples at 30 s |
| Playback position | 32 941 ms → **5 505 190 ms**; **179 / 179** advancing samples, 0 stalls |
| Process | alive at every sample; **0 crashes**, 0 FATAL EXCEPTION in logcat |
| Memory (PSS) | min 111 363 KB, max 142 505 KB, last 111 363 KB (stable, no upward trend) |
| CPU | avg **4.6 %** of one core (per-sample 4–6 %) |
| Frame drops | **NOT MEASURED** — redroid `SurfaceFlinger --latency` returned no timestamps (surface_frames_max=0); substitute evidence is continuous position advancement and zero failures |

---

## 5. Independent audit (FreePi free model) — done, 9 findings, 9 fixed

Report: `docs/4.2/audit/round-28-glm.md` (model `deepseek-v4.1-flash`, FreePi free unlimited).
`docs/4.2/audit/runner.log` records the GLM 5.3 Flash capacity timeouts before the audit completed
with DeepSeek V4.1 Flash at attempt 2 on the second runner pass (830 s, 7 files in scope).

Findings: 3 medium, 6 low, 0 critical/high. All 9 were confirmed against the source and fixed:

| id | sev | finding | fix |
|---|---|---|---|
| G28-01 | medium | `Player4Activity.onDestroy` cleared `externalFailure` but not `externalRecoveryNotice` on a process-owned engine | Both callback channels are cleared in `onDestroy` |
| G28-02 | medium | After notification Stop (or with notifications denied) the holder could keep a live engine forever | `Player4NotificationService.running` flag; `Player4Activity.onDestroy` now releases the engine unless the notification service is actually running |
| G28-03 | medium | `RETRY_MUTED_AUDIO` disable leaked on GIVE_UP and on `setMedia` of the same media id | Pre-rescue track parameters restored on GIVE_UP and in `setMedia`, then cleared |
| G28-04 | low | PiP aspect ratio hard-coded 16:9 | `pipAspectRatio()` uses the media `MediaEntry` width/height through the shared `pipRatio` clamp, 16:9 fallback |
| G28-05 | low | StreamBoost window did not drive the allocator target | `AdaptiveLoadControl` owns a `DefaultAllocator`; target size follows the active window (stock 50 s when inactive) from the selected track bitrate |
| G28-06 | low | `StreamBoostPlan.maxReconnectAttempts` not consumed by rescue | `RescueInputs.maxReconnectAttempts` wired from `currentPlan`; `PlaybackRescuePolicy` uses it (fallback keeps the old derivation) |
| G28-07 | low | `NowPlayingBar` KDoc claimed it exists in shipping builds | KDoc states the 4.2 preview/release exclusion |
| G28-08 | low | Notification service `onStartCommand` could create the engine then abandon it | Uses `PlaybackEngineHolder.peek()` and stops without creating an engine |
| G28-09 | low | 1 Hz diagnostics StateFlow emissions from a changing timestamp | Snapshot compared without the timestamp; emits only on real content change |

Regression after the fixes: `./gradlew :app:assemblePreview :app:assembleRelease
:app:testPreviewUnitTest :app:testReleaseUnitTest` — BUILD SUCCESSFUL; **403 tests** in each variant,
0 failures/errors. Post-fix release-based smoke re-run (`b2_release_cert_local.py`, 21/21 PASS) and
the sidecar auto-attach check (7/7 PASS) recorded in §7.

---

## 6. Verdict

**PASS for the verified scope, with no open defects and explicit BLOCKED items.**

Verified PASS: build variants + 403+403 unit tests; 3.5.2 data compatibility (history/resume,
settings, hidden folders, premium); PiP; background audio + notification controls; decoder/audio/
subtitle dialogs; multitrack audio/subtitles; HTTP/HLS/DASH/live network playback; StreamBoost;
interruption + reconnect; 92-minute continuous playback with stable memory and low CPU.

Open defect found by this certification — **fixed and verified** in the post-fix build:
- **Sidecar subtitle not attached**: the library showed the `CC SRT` badge but the player reported
  "No tracks in this clip" because the sidecar URI never reached `MediaEntry`. Fixed by carrying
  the sidecar content URI + MIME from `SubtitleSidecars` through `B2App` → `MediaEntry` → queue
  intent extras → `QueueItem` → Media3 `SubtitleConfiguration`; the sidecar track is now listed
  and selected when a library video is opened (`postfix/sidecar.tsv`, 7/7 PASS).

BLOCKED (environment / policy):
- In-place signed upgrade 3.5.2 → 4.2 (no production signing key; BUG18).
- Rotation tests (redroid headless display does not rotate).
- Physical-device-only behaviour (Emuly cloud phone unavailable — billing block on start).
- Frame-drop measurement on redroid (SurfaceFlinger latency unavailable).
- Google Play upload / production signing (explicitly excluded).

Limitations:
- Some gesture checks (rewind double-tap, brightness HUD, long-press 2×) could not be asserted
  objectively through adb on this headless emulator; their policy math is covered by the JVM tests.
- Notification action taps were exercised through the real shade; the full notification shade
  layout was screenshotted for audit.

---

## 7. Post-fix verification (G28 audit fixes + sidecar subtitles)

Evidence: `research/4.2-evidence/final-cert/postfix/` (`build-info.txt`, `local-cert.tsv`,
`release-cert-local.json`, `sidecar.tsv`, `screens/`).

| Gate | Result |
|---|---|
| `:app:assembleRelease` / `:app:assemblePreview` | PASS — release `8867c027…a422` (7,956,744 B), preview `0a7ae56e…ee25` |
| `testPreviewUnitTest` / `testReleaseUnitTest` | PASS — **403 / 403** each, 0 failures/errors/skips |
| Release local certification (`b2_release_cert_local.py`) | PASS — 21 / 21 checks |
| Sidecar auto-attach (`final_sidecar_test.py`) | PASS — 7 / 7 checks, sidecar listed + Selected, no decode error |
| Release bypass checks | PASS — `sk_test_entitlement` absent from release dex; `run-as` rejected; Pro locked |

The post-fix build supersedes the 401-test baseline in §1–§6. Nothing was uploaded to Google Play
and the test APK is signed only with this environment's debug key (test identity).

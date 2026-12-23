# SK Player 4.2 — StreamBoost & Playback Rescue checkpoint

Date: 2026-12-23 · Branch `develop/4.2` · Starting checkpoint `1275773`.
Research/baseline commit: `1ec2d2e` (`docs/4.2/STREAMBOOST_RESCUE_RESEARCH.md`).

## Delivered

### SK StreamBoost (Phase 2)
- **Standard streaming remains stock.** `StreamBoost` defaults to OFF; when off, the engine uses
  Media3's stock `DefaultLoadControl` and default data source with no cache wrapper. When
  StreamBoost is enabled for a stream but the media is local or standard-resolved,
  `AdaptiveLoadControl` delegates every call to a stock `DefaultLoadControl` (fixes a local playback
  regression found during device testing).
- **Intelligent adaptive buffering** (`StreamBoostPolicy` + `AdaptiveLoadControl`): forward buffer
  window adapts to measured bandwidth + recent rebuffer events (healthy / degraded / weak), with
  separate VOD and live windows. Standard mode is never artificially slowed.
- **Automatic reconnect with accurate resume** (`PlaybackRescuePolicy` + `Media3Backend`): bounded
  exponential backoff (0.5 s / 1.5 s / 3.5 s / 6 s + jitter), StreamBoost 4 attempts (Pro 6),
  standard 1 rescue attempt. VOD resumes at the failed position; live returns to the live edge.
  Stops when playback stops or is released; paused/not-playing failures never spawn background
  retries.
- **Network/buffer diagnostics:** sanitised numeric snapshot (mode, VOD/live, peak bandwidth,
  buffer target, rebuffer count, reconnect attempts, recoveries, cache on/off + bytes, outcome)
  saved to `sk_stream_boost_diag` and shown on Network → Playback diagnostics. Debug report appends
  `sbMode sbKind sbBufTarget sbBuf sbBwKbps sbCache sbRebuf sbNet sbRec sbRescue`.
- **VOD vs live strategies:** live uses shorter bounded windows (and no disk cache); VOD uses full
  adaptive windows and is eligible for Pro cache.
- **StreamBoost Pro:** extended buffering window + bounded app-private LRU disk cache
  (`SimpleCache`, 64 MiB ceiling, HTTP(S) VOD only, `CacheRoutingDataSource` gate so local/RTSP/live
  stay on the upstream path). Gated by `PremiumEntitlementSource`: default **locked** on
  `develop/4.2` (no billing module on this branch). The seam is the single integration point for the
  existing `MonetizationBridge`/`Entitlement.ACTIVE` architecture on untouched
  `feat/4.1-monetization`. UI shows locked status + Details copy (no pricing, no zero-buffer promise);
  when a real source is installed it shows Extended buffering + Disk cache switches.
- **Resource protection:** metered network or battery saver caps forward buffer and disables Pro
  cache; low-RAM devices cap buffer and disable cache; storage free below 512 MiB disables cache;
  environment is sampled at most every 5 s; buffering stops when playback is paused/stopped; cache is
  bounded and contains no URL metadata.

### SK Playback Rescue (Phase 3)
- **Decoder recovery:** decoder init/decode failures re-prepare at the saved position with the
  software-preferred decoder selector (`DecoderSelectorFactory.createDynamic` +
  `forceSoftwarePreferred`), preserving speed, play state, track parameters and position; one
  software attempt, then a clear actionable error.
- **Network recovery:** bounded reconnect as above; after exhaustion shows
  “Couldn't reconnect after N attempts. Check your connection and press play to retry.”
- **Audio recovery:** first retry re-initialises audio at the same position; if it fails again,
  continues muted with a notice; then gives up with an actionable audio message.
- **Subtitle recovery:** if a stream with a subtitle configuration fails as malformed/unsupported,
  retries once without subtitle configuration and reports that subtitles were skipped.
- **No infinite loops:** hard total cap (6), per-kind caps, progress-based reset (must advance
  >3 s beyond the failure position), pending timers cancelled on release, paused playback never
  retried, permanent failures (404/410, permission, unsupported container without subtitle) never
  retried.
- **Honest surface:** notices on recovery start (`Reconnecting…`, `Switching to the software
  decoder…`, `Retrying audio output…`, `Audio offline — continuing muted`, `Subtitle unavailable —
  continuing without it`, `Playback recovered`); final failure reuses the parser-safe, predefined
  messages, plus rescue-specific wording.

## Files

New:
- `app/src/main/java/com/skplayer/app/playback/StreamBoostPolicy.kt` — pure StreamBoost + Rescue policies.
- `app/src/main/java/com/skplayer/app/playback/StreamBoostRuntime.kt` — prefs, entitlement seam,
  diagnostics store, environment reader, `AdaptiveLoadControl`, bounded cache/router.
- `app/src/test/java/com/skplayer/app/playback/StreamBoostRescuePolicyTest.kt` — 11 JVM tests.
- `docs/4.2/STREAMBOOST_RESCUE_RESEARCH.md`, this checkpoint, benchmark evidence.
- `harness/bench_network_server.py`, `harness/b2_bench_device.py` — deterministic local
  Range-capable bench server (clean/throttle/outage/seek) + SKSTATE profiler.

Modified:
- `playback/Media3Backend.kt` — StreamBoost runtime/cache factory/diagnostics sampler/Rescue engine.
- `playback/DecoderSelectorFactory.kt`, `playback/AudioSync.kt` — dynamic software-preferred selector.
- `ui/b2/B2NetworkScreen.kt`, `ui/b2/B2App.kt` — real StreamBoost/Pro controls, Pro info sheet,
  last-session diagnostics, prefs persistence.
- `ui/player4/Player4Activity.kt`, `Player4State.kt`, `DebugBridge.kt` — recovery notices, final
  message handoff, diagnostics in debug report.
- No manifest permission, Gradle dependency, stable branch, signing or Play configuration change.

## Verification

- **JVM:** `./gradlew testPreviewUnitTest --offline` → **399 tests, 0 failures** (387 at checkpoint
  + 12 new StreamBoost/Rescue/audio-sync tests). Log: `research/4.2-evidence/stream-boost/jvm-tests.log`.
- **Emuly Android 16 (720×1440):** `python3 harness/b2_emuly_test.py` → **18/18 PASS**, including
  StreamBoost default-off/on persistence, Pro locked + info sheet copy, real Network diagnostics
  (`BOOST` mode after playback), plus all previous B2/background-audio checks. Recording:
  `research/4.2-evidence/b2-native/emuly-walkthrough.mp4`; screenshots including
  `emuly-20-network.png`, `emuly-20-pro-sheet.png`, `emuly-22-network-empty.png`.
- **Benchmarks (local Android 11 redroid, same 45 s/800 kbps H.264+AAC file, deterministic server):**

| Profile | SK Standard (1275773) | SK StreamBoost/Rescue | Notes |
|---|---|---|---|
| clean 45 s (22 s window) | TTF 4.58 s, max pos 17.9 s, 1 stall/2.0 s | TTF 6.93 s, max pos 15.4 s, 1 stall/2.0 s | Emulator load varies cold-start TTF; both play |
| throttle 65 kbps (20 s window) | max pos 5.17 s, 2 stalls / 11.8 s | max pos 5.25 s, 2 stalls / 10.1 s | both stall; adaptive buffers/restarts slightly less stalled time |
| 9 s outage at 1 MB (30 s) | **fails** — “The network connection dropped…” max pos 6.8 s | **recovers** — no error, 1 reconnect, 1 recovery, max pos 18.3 s | decisive recovery difference |
| seek +15 s from 3 s | resume 1.32 s | resume 1.57 s | both seek; no regression claim |

Raw evidence: `research/4.2-evidence/stream-boost/bench-baseline.json` and
`bench-streamboat.json`; logs and `server.events` included. Host load varied between runs and the
benchmark is one run per profile; outage recovery is the stable, qualitative result. No zero-buffer
performance promise is made.

- **Independent FreePi CLI audits:** round 24 (`docs/4.2/audit/round-24-glm.md`, 13 findings) then
  re-audit round 25 after fixes (`docs/4.2/audit/round-25-glm.md`, 14 findings). All actionable
  findings fixed (high: audio input consumption / backend teardown leak / stale rescue targeting);
  full fix tables and verification are in `AUDIT_FIX_HISTORY.md`.

## Not verified / limitations

- StreamBoost Pro toggles/cache are behind the locked entitlement seam on this branch; the Pro
  enablement path is covered by policy unit tests but **not exercised end-to-end on a device** until
  the billing branch is merged/installed as a real entitlement source (no bypass was added).
- Live-stream strategy is unit-tested for window/cache rules; no stable live HLS/DASH test stream
  was available on the bench device.
- Decoder/audio/subtitle rescue paths are policy-tested and wired; a real hardware decoder failure
  was not reproduced on the emulator, so those specific device failure scenarios are NOT VERIFIED
  on hardware. Network outage recovery and standard local/network playback were device-verified.
- `libass`/FFmpeg extensions were evaluated and intentionally not added (GPL/LGPL + native size +
  build complexity); no extra APK dependency was added. Preview APK: **26,147,970 bytes**, SHA-256
  `934c0b18419e2fa2b29e9fc1443d67b77c1ac9405ea9e64758bbe6ad1dcec395` (same size as the prior
  checkpoint; new Kotlin classes fit into existing dex padding).
- Physical-device thermal/Doze/battery drain measurements are not available; battery saver/metered/
  RAM/storage policies are unit-tested and read from real OS APIs on the test device.

## Next step

Owner review of the StreamBoost/Rescue checkpoint; then merge/wire the existing premium entitlement
bridge, run real Pro cache/entitlement device tests, and collect physical-device battery/network
benchmarks before choosing final buffer/cache limits or pricing.

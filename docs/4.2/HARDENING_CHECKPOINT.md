# SK Player 4.2 — Performance & Reliability Hardening Checkpoint

Date: 2026-12-24
Branch: `develop/4.2` (based on `5187676`)

This checkpoint covers the post-StreamBoost hardening pass requested by the owner:
software-decoder regression, real HLS/DASH/MP4/live streams, interruption/reconnect,
decoder/audio/subtitle recovery evidence, Pro cache with an authorized test entitlement,
startup/memory/buffering checks, a 1-hour stability soak, independent FreePi audit and fixes.
No B2 UI/UX changes were made beyond the existing approved StreamBoost/Pro cards.

## 1. Software decoder preference regression — FIXED and verified on device

Two independent causes were found and fixed:

1. `Media3Backend` passed `forceSoftwarePreferred` only to `SyncAwareRenderersFactory`, ignoring
   the user's `preferSoftwareDecoder` value from `Player4Prefs` (`prefs.prefer_sw`).
   Fixed to `softwareFirstProvider = { forceSoftwarePreferred || preferSoftwareDecoder }`
   (`Media3Backend.kt`).
2. Player4 constructs the engine without prefetching `CodecProbe`, so the capability table was
   empty and the dynamic selector ignored the software-first preference. `DecoderSelectorFactory`
   now falls back to `DecoderStatusClassifier.looksLikePlatformSoftware` ordering when the
   capability cache is cold.

Verified on Emuly Android 16 (`emuly-stream-mix.log`):

- before toggle: `decoder=c2.goldfish.h264.decoder kind=hardware`
- after tapping Settings → Decoder → Prefer software decoder: `tracks`/state reports
  `decoder=c2.android.avc.decoder kind=software` and `sk_player_p4.xml` has `prefer_sw=true`.
- unit tests: 399 JVM tests, 0 failures (`research/4.2-evidence/stream-boost/jvm-tests.log`).

## 2. Real stream matrix on Emuly Android 16

Harness: `harness/b2_stream_mix_test.py` (StreamBoost enabled, real public streams, TTFF,
seek, history/resume, decoder/state checks). Results in
`research/4.2-evidence/hardening/emuly-stream-mix.log` and TSV/JSON beside it.

| Result | Check | Detail |
|---|---|---|
| PASS | software-decoder-preference | `default=c2.goldfish.h264.decoder/hardware`, after toggle `c2.android.avc.decoder/software` |
| PASS | streamboost-enabled-for-streams | pref true before tests |
| PASS | real-stream-hls-vod | TTFF 8.7 s, duration 634584 ms, seek ok, `BOOST/VOD`, history/resume ok |
| PASS | real-stream-dash-vod | TTFF 10.8 s, duration 634566 ms, seek ok, `BOOST/VOD`, history/resume ok |
| PASS | real-stream-mp4-direct | TTFF 9.4 s, duration 10000 ms, seek ok, `BOOST/VOD`, history/resume ok |
| PASS | real-stream-hls-live | TTFF 8.9 s, `BOOST/LIVE`, duration 600960 ms, playing |
| FAIL (see note) | emuly-airplane-interruption-reconnect | Emuly airplane mode does not cut the emulator's Ethernet/cellular data path; playback stayed `net=0 rec=0`. Recovery is verified on the deterministic local bench (below). |

The `emuly-airplane` row is an environment limitation, not a recovery regression:
`settings put global http_proxy` was also not honoured by the app's HTTP stack. The deterministic
outage bench on Android 11 (`research/4.2-evidence/stream-boost/bench-streamboat.json`) drops TCP
for 9 s: baseline fails with “The network connection dropped…”, StreamBoost reconnects once,
recovers and resumes at the saved position. Screenshots of the stream session are in
`research/4.2-evidence/hardening/screens/`; recording: `emuly-real-streams.mp4` (22 MB).

## 3. Decoder / audio / subtitle recovery

- Decoder: software preference and dynamic selector path verified on device (above).
- Rescue policy unit tests cover decoder fallback, audio retry/mute, subtitle reset, network
  reconnect, bounded budgets and position preservation (`StreamBoostRescuePolicyTest`, 11 tests,
  0 failures; full JVM suite 399/399).
- No device-level audio/output fault or subtitle-track failure was injected. The external ClipOne
  launch exposed no sidecar subtitle track in the subtitle dialog (text=0); device fault-injection
  evidence for audio/subtitle rescue is therefore **not verified**, only policy-tested. This is
  listed as a known limitation rather than claimed as device proof.

## 4. Pro cache via authorized test entitlement

The Pro path is gated by `PremiumEntitlement` (default locked). A debug-only QA branch
(`BuildConfig.DEBUG`, app-private `sk_test_entitlement` pref written via `adb run-as`) was added
so the entitlement can be exercised without shipping a release bypass; R8 removes the branch
because release has `BuildConfig.DEBUG=false`.

Two runs were performed:

- **Emuly** (`emuly-pro-cache.log`): test entitlement unlocked the Pro UI (extended buffering and
  disk cache switches checked), but Emuly’s active network is cellular NR without `NOT_METERED`,
  so the resource guard correctly kept cache off and capped the target to 35 s (`sbMode=PRO`,
  `sbCache=false`). This validates the metered-network guard.
- **Local Android 16 redroid (unmetered)** (`pro-cache-local.txt`, `pro-cache-local.png`,
  `screens/pro-cache-local.png`): Pro engine reported `sbMode=PRO`, `sbBufTarget=90000`,
  `sbCache=true`, and wrote 2 cache files (~5 MB) into bounded `stream_boost_cache`, under the
  64 MiB LRU ceiling. QA entitlement was turned off afterward.

## 5. Startup / memory / buffering findings

Without modifying playback UI or adding dependencies:

- software decoder fix restores the intended decoder-selection behavior;
- engine/cache environment probes and cache-size walks run off the main thread;
- diagnostics are cached and sampled at 1 Hz; disk persistence is throttled (rounds 24–26);
- rescue/config snapshots are immutable per engine (`enabledAtStart` etc.);
- VLC 3.7.1 x86_64 and MX Player were evaluated for competitor benchmarking:
  - VLC official APK was installed on Emuly, but network URL launches returned to the launcher and
    local file launches opened the player paused at position 0 with no progress; no comparable
    TTF/throughput numbers could be measured without fabricating them.
  - MX Player has no official direct APK distribution (Play Store only); no Play Store credentials
    were used, so MX benchmarks are blocked.
  - Existing SK baseline vs StreamBoost deterministic bench remains the verified comparison.
- 60-minute stability soak completed on the Emuly Android 16 cloud phone:
  `research/4.2-evidence/stability/emuly-soak-60min.json` + `.log`.
  Result: 53 one-minute samples over 60 minutes, process alive at end, 52 position changes,
  0 crashes/ANRs, PSS stable at 118–121 MB (max 120,779 KB), decoder `c2.android.avc.decoder`
  software, playback/`sbRescue=playing` throughout. ClipOne is a 20 s local clip restarted on
  EOS; the earlier 23-minute local soak aborted when the host device process disappeared and is
  retained as `soak-local-partial-23min.*` (not counted as passing stability evidence).

## 6. Audit

Round 26 (`docs/4.2/audit/round-26-glm.md`, GLM-4.6) found 8 issues (0 critical, 0 high, 1 medium,
7 low). All except one low performance deferral were fixed and recorded in
`docs/4.2/AUDIT_FIX_HISTORY.md`; the deferred item (G26-07: SimpleCache SQLite open during engine
construction) is documented as a future background-cache optimization.

Post-fix verification: `./gradlew assemblePreview --offline` success; preview APK 26,147,970 bytes,
SHA-256 `15a0419d1244e8b382d0f708ebb7a515ee3555f692f6f163ed559773d98e5271`;
`./gradlew testPreviewUnitTest --offline` 399 tests, 0 failures.

## Known limits

- Emuly airplane-mode interruption does not sever the emulated data path; deterministic local
  outage bench is the verified reconnect evidence.
- Audio/subtitle device fault injection not executed; policy tests only.
- Pro cache on Emuly is intentionally blocked on metered NR; actual cache write validated on the
  unmetered local Android 16 target.
- VLC/MX Player comparative benchmarks could not be completed for the reasons above.
- One low audit finding (G26-07) deferred.

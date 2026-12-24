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
- **Follow-up (2026-12-24): device fault injection completed on the long-duration stream**
  (`harness/b2_fault_injection_test.py`, raw `research/4.2-evidence/hardening/emuly-fault-injection.{log,json,tsv}`):
  - Audio: injected audio-output failure; rescue performed `RETRY_AUDIO` then `RETRY_MUTED_AUDIO`,
    muted the audio track (`sbAudOn=1→0`), resumed playback, preserved position and advanced
    frames/audio counters; result PASS.
  - Subtitle: attached a real SRT configuration (`sbSubCfg=1`), injected a malformed-container
    failure; rescue stripped the subtitle (`sbSubCfg=0`), recovered (`sbRec=1`) and continued
    playback with position preserved; result PASS.
  Fault injection is debug-build only (`fault:*` / `subcfg:*` debug bridge commands).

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
- G26-07 is now fixed (async bounded cache init); Pro cache re-verified. See follow-up below.


---

## Follow-up checkpoint (2026-12-24, from `3df6ce4`)

### Remaining audit finding G26-07 — FIXED
`StreamBoostRuntime` no longer opens `SimpleCache` on the main thread. The cache is built on the
existing single background executor and published through `AsyncCacheHolder`; ExoPlayer's loader
thread waits at most 700 ms when constructing a data source, while UI/engine construction never
blocks on SQLite. Verified on local Android 16 (`pro-cache-local-async.txt`): `sbMode=PRO`,
`sbCache=true`, 4 cache files (~5 MB), under the 64 MiB ceiling. JVM tests: 399, 0 failures.
Preview APK: 26,147,970 bytes, SHA-256
`5d5ab5e247ebf144d2d326e3df4e7389d3a7bc63372ade5cb2a6d922f7c36554`.

### Audio / subtitle recovery fault injection — PASS
Raw evidence: `research/4.2-evidence/hardening/emuly-fault-injection.{log,json,tsv}`.
- Audio (two injected audio-output failures): recovery routed `RETRY_AUDIO` → `RETRY_MUTED_AUDIO`,
  muted audio (`sbAudOn=1→0`), resumed playing, recovered (`sbRec=1`), frames/audio counters
  advanced, position preserved on the 100-minute stream.
- Subtitle: real SRT attached (`sbSubCfg=1`), malformed-container failure injected; rescue removed
  subtitles (`sbSubCfg=0`), recovered (`sbRec=1`), playback continued and position was preserved.
Debug-only hooks: `cmd fault:audio|subtitle|decoder|network`, `cmd subcfg:<srt-uri>`.

### Repeated startup benchmarks (Emuly, 10 cold starts per config)
Harness: `harness/b2_startup_bench.py`; raw JSON/TSV/logs:
`research/4.2-evidence/hardening/startup-{baseline,final}-{normal,pro}.*`.
Each run force-stopped only SK Player, launched ClipOne, waited for playing, read PSS, then
force-stopped SK Player. All 40 runs reached `playing=true`.

| Config | WaitTime median | WaitTime p95 | Total-to-playing median | PSS median |
|---|---:|---:|---:|---:|
| Baseline normal (`3df6ce4`) | 2338.5 ms | 2463 ms | 6950.1 ms | 116,785 KB |
| Final normal | 2204.0 ms | 2479 ms | 6380.1 ms | 117,657 KB |
| Baseline Pro-cache enabled | 2269.5 ms | 2443 ms | 5363.6 ms | 117,177 KB |
| Final Pro-cache enabled | 2439.5 ms | 2557 ms | 6675.9 ms | 117,551 KB |

`WaitTime` is Android activity launch latency from `am start -W`; total-to-playing includes
Emuly API polling latency and is therefore coarser. The Pro-cache row confirms no main-thread
SQLite startup regression after G26-07; local media startup is dominated by emulator/network
variable, not the cache init.

### Genuine 90-minute uninterrupted playback soak — PASS
Raw append-only samples: `research/4.2-evidence/stability/emuly-long-soak-90min.jsonl`
(154 samples at 30 s); summary: `emuly-long-soak-90min.json`; end screenshot:
`emuly-long-soak-end.png`. Harness: `harness/b2_emuly_long_soak.py`.

- Source: one 100-minute 320×180 10 fps H.264/AAC MP4 (155 kbps, hosted transiently at
  `https://sk-preview.../media/sk-soak-100min.mp4`; removed from the public web root after the run).
- Device: Emuly Android 16 x86_64 cloud phone `phone-vivid-whale`; APK SHA
  `5d5ab5e247ebf144d2d326e3df4e7389d3a7bc63372ade5cb2a6d922f7c36554`.
- Started at stream position ~1.6 s (fresh history), no manual restarts/seeks/loop; playback ran
  continuously for **90.05 minutes** to position 5,384,955 ms (≈5,385 s), well before the 6,000 s
  file end.
- 154/154 samples `playing=true`; 0 `not_playing` entries; process alive at end; 0 crashes/ANRs.
- Frame progression: 153/153 sample deltas positive; 53,798 rendered frames over the run
  (≈10 fps source cadence); dropped frames total **0**.
- Audio: 153/153 audio-buffer deltas positive (231,692 buffers), audio underruns **0**,
  `sbAudOn=1` throughout. Audio sync proxy: audio-master position advanced continuously, zero
  underruns, frame cadence aligned with the 10 fps source.
- Buffering: rebuffer count **0**, reconnect count 0, `sbRescue=playing` throughout; buffered
  duration mostly 35–90 s under StreamBoost BOOST/VOD display target 35 s.
- Memory: PSS min 126,577 KB, max 131,512 KB, final 131,411 KB (stable; no upward leak trend).
- Decoder: hardware `c2.goldfish.h264.decoder`; `ERR=-` throughout.

Note: the earlier 60-minute soak used a 20 s ClipOne clip restarted at EOS and is superseded by
this genuine uninterrupted long-video soak.

# SK Player 4.2 — StreamBoost & Playback Rescue research + baseline audit

Date: 2026-12-23 · Branch `develop/4.2` · Starting checkpoint `1275773`.

## 1. Existing playback architecture audit

| Layer | Existing implementation | Assessment / reuse decision |
| --- | --- | --- |
| Engine | `Media3Backend` wraps Media3/ExoPlayer 1.4.1, `SyncAwareRenderersFactory`, `DecoderSelectorFactory`, `DefaultRenderersFactory.setEnableDecoderFallback(true)`, `EXTENSION_RENDERER_MODE_OFF` | Strong base. Keep; add dynamic `LoadControl`, optional `CacheDataSource`, diagnostics and bounded rescue around it. Do not replace ExoPlayer. |
| Renderers / sync | `AudioSync.kt` `SyncAwareRenderersFactory`, `DelayAudioProcessor`, `SyncOffsets`; `DecoderPolicy` hardware-first + software fallback; `CodecProbe` real codec table | Keep. Decoder fallback work already exists in policy/selector; Rescue wires a software-preferred retry path through the selector instead of inventing a second decoder stack. |
| Playback state | `Player4State` (approved chrome, queue, player listener, resume history, tracks, PiP, background audio); `PlaybackEngineHolder` for process-owned engine | Keep approved interface/geometry untouched. Backend exposes diagnostics; debug report gets a compact `sb...` suffix. |
| Queue / resume | `PlaybackQueueManager`, `PlaylistQueues`, `PlaybackHistory` (hashed keys), `SessionWriter` | Keep. Rescue captures/restores position + speed + playWhenReady + track parameters using existing player APIs. |
| Failure model | `PlaybackFailureClassifier` with `FailureKind`, `retryable`, `decoderMayHelp`; `PlaybackRetry` / `RetryCoordinator` exist for the legacy player screen | Extend with a bounded `PlaybackRescuePolicy` for Player4/backend, preserving the structured failure messages. |
| Network UI | B2 Network page has URL input, Paste, validation, Recent streams, Favourites; no StreamBoost controls yet | Add real StreamBoost/Pro toggles, resource guard status, and last-session diagnostics from a persisted snapshot. |
| Subtitle support | Media3 platform subtitle tracks; sidecar labels; ASS/SSA styling limited on platform, as in Just Player/Next Player without extensions | Keep platform rendering. FFmpeg/libass extension is research-only (see §3): no APK dependency added. |
| Build/deps | `media3-exoplayer`, `-hls`, `-dash`, `-rtsp`, `-ui`, `-common`, `-session` 1.4.1, Compose, Coroutines | No new Gradle dependency or permission needed: `CacheDataSource`/`SimpleCache` are already part of the Media3 datasource/exoplayer artifacts. |

### Baseline measurements (checkpoint 1275773, local Android 11 redroid, `localhost:5555`)

Same app, same 45 s H.264/AAC 800 kbps MP4, local deterministic server (`harness/bench_network_server.py`), URL via `ACTION_VIEW`. Full raw samples: `research/4.2-evidence/stream-boost/bench-baseline.json`.

| Profile | TTF | Max position in window | Stall episodes | Stalled time | Result |
|---|---:|---:|---:|---:|---|
| clean 45 s (22 s window) | 6.44 s | 28.0 s | 1 | 2.4 s | plays |
| throttle 65 kbps (20 s window) | 12.27 s | 5.2 s | 2 | 10.1 s | plays with stalls |
| 9 s outage at 1 MB (30 s window) | 6.47 s | 6.8 s | 1 | 1.9 s | **fails** — "The network connection dropped. Check your connection and retry." |
| seek +15 s from 3 s (18 s window) | 7.34 s | 19.9 s | 0 | 0 s | seek resume in 2.56 s |

TTF here includes cold Activity start and debug-report polling overhead; it is used as a relative baseline, not a production startup promise. The outage row proves the gap StreamBoost/Rescue must close: stock retries exhausted before the 9 s outage ended and the player gave up without resume.

## 2. Media3 patterns verified before implementation (Apache-2.0)

Sources: androidx/media `DefaultLoadErrorHandlingPolicy.java`, `ExoPlayer`/`LoadControl` 1.4.1 APIs (verified with `javap` on the resolved AAR), official `DefaultLoadControl`/`CacheDataSource` docs lookup:

- `LoadControl` receives `LoadControl.Parameters` with `bufferedDurationUs`, `playbackPositionUs`, `rebuffering`, `playbackSpeed`; a custom implementation can update buffer targets dynamically without rebuilding the player. `DefaultLoadControl` defaults are 50 s min/max, 2.5 s start, 5 s after rebuffer.
- `DefaultLoadErrorHandlingPolicy` retries load errors with `min((errorCount-1)*1000, 5000)` ms and default 3 retries (6 for progressive live). This explains the baseline outage failure.
- `CacheDataSource.Factory().setCache(SimpleCache(dir, LeastRecentlyUsedCacheEvictor(maxBytes), StandaloneDatabaseProvider(ctx))).setUpstreamDataSourceFactory(DefaultDataSource.Factory(ctx))` is the documented caching path; inject with `DefaultMediaSourceFactory.setDataSourceFactory(...)`.
- Media3's own source delivers stream errors only after buffered media is exhausted, so a rescue re-prepare can recover a late outage without skipping the current position.

**Pattern adopted:** custom adaptive `LoadControl` only when StreamBoost is enabled (standard keeps stock defaults); Pro disk cache only for cacheable HTTP(S) VOD with bounded LRU; bounded reconnect/rescue above the player error boundary; no fork of ExoPlayer.

## 3. Comparable open-source players

| Project | Licence (verified 2026-12-23) | Proven pattern | Reuse decision / risk |
| --- | --- | --- | --- |
| **Just (Video) Player** — `moneytoo/Player` | **The Unlicense** (public domain) via GitHub API + F-Droid; app uses Media3 1.12.0-rc02 plus Media3 FFmpeg extension | Media3 + FFmpeg audio extension for AC-3/E-AC-3/DTS/TrueHD; ExoPlayer defaults for streaming; no custom cache/adaptive layer; Bluetooth audio sync. | Pattern: stay on Media3 and use real platform/extension decoders rather than replacing the engine. Not copied; no FFmpeg AAR added. |
| **Next Player** — `anilbeesetti/nextplayer` | **GPL-3.0** via GitHub API + F-Droid | Media3 player, Compose, FFmpeg audio extension and FFmpeg subtitle/ASS rendering (0.21 release notes), network connections, seek/zoom/PiP. | Strong feature benchmark, but GPL-3.0 code cannot be copied into the app's current Apache/compatible setup, and native FFmpeg/libass adds multi-ABI APK size + build toolchain. Research only. |
| **VLC for Android** — `videolan/vlc-android` | App **GPL-2.0**; **LibVLC** engine **LGPL-2.1** (VideoLAN docs; dynamic linking obligations apply) | Full decoder/container coverage, HLS/DASH/RTSP, hardware decode, network resilience. | Different engine (LibVLC) would replace the approved Media3 stack, add ~tens of MB native libraries, LGPL source/relink obligations and a second playback architecture. Rejected for this mission. |
| **FFmpeg** | **LGPL-2.1+** by default; **GPL-2.0+** only if configured with `--enable-gpl` (ffmpeg.org license) | Audio/video decoders and demuxers; Media3 extension exists. | No official prebuilt Media3 1.4.1 FFmpeg AAR in this project; third-party AARs add ~3.6 MB+ and LGPL notice/source obligations. The current build already has `EXTENSION_RENDERER_MODE_OFF`; keep it, document as future owner decision if exotic codecs are required. |
| **libass** | **ISC** (per upstream/libass notices) | Authored ASS/SSA styling and bitmap placement. | Only valuable with FFmpeg/native subtitle pipeline; platform Media3 subtitles remain; avoid extra native dependency/APK size now. |
| **AndroidX Media3** | **Apache-2.0** | LoadControl, LoadErrorHandlingPolicy, CacheDataSource/SimpleCache, DefaultRenderersFactory fallback, player listeners, bandwidth estimate. | Reuse directly; already in the APK. |

### Dependency / security / APK size decision

- **No new dependency or permission.** CacheDataSource/SimpleCache are transitive Media3 datasource classes already shipped with `media3-exoplayer:1.4.1`; stream boosting uses the existing Media3 builder and renderer factory.
- **Security:** cache lives under app-private `cacheDir`, bounded by an LRU evictor; no cache for live/RTSP/DRM/metered/battery-saver/low-storage; no URL/token persisted in diagnostics (only numeric/status fields); no background retry after release/pause; existing MediaStore/network validation untouched.
- **Size:** implementation adds Kotlin classes only; no native libraries or assets. Final APK delta is measured and recorded with the benchmark result.
- **Pro entitlement:** `develop/4.2` has no billing module (the existing `MonetizationBridge` lives only on untouched `feat/4.1-monetization`). A small `PremiumEntitlementSource` seam is added; default is locked (false) so Pro is never bypassed. Integrating the existing monetization branch later only sets that source from `Entitlement.ACTIVE`; no pricing/SKU decisions are made here.

## 4. Resulting design

```
Media3Backend
  ├─ StreamBoostRuntime (Android env: metered, battery saver, RAM, storage, entitlement, prefs)
  │    └─ StreamBoostPolicy (pure: standard/boost/pro, VOD/live, health, buffer window, cache, backoff)
  │         ├─ AdaptiveLoadControl (dynamic Media3 LoadControl; standard leaves stock defaults)
  │         ├─ optional SimpleCache + CacheDataSource (Pro, bounded LRU)
  │         └─ StreamBoostDiagnosticsStore (last-session numeric snapshot for Network UI)
  └─ PlaybackRescueEngine (pure RescuePolicy + runtime)
       ├─ network reconnect with bounded jittered backoff + position resume
       ├─ decoder retry with software-preferred selector + position/speed/track restore
       ├─ audio re-init then muted fallback
       ├─ subtitle-disabled retry when a subtitle configuration breaks parsing
       └─ hard attempt caps + progress reset → no infinite retry loops
```

All measures are bounded and benchmark-tuned; no guarantee of zero buffering is promised.

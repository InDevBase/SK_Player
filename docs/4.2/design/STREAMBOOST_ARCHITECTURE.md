# SK StreamBoost — architecture and entitlement design

Status: **design + architecture proposal for owner review**. No native Android code was changed in this pass. No pricing, SKU, buffer limits, cache budgets or performance thresholds are finalised: they must follow benchmarks (see §8). No paid APIs or services are introduced.

Scope: Network Stream page + optional StreamBoost / StreamBoost Pro capabilities, preserving the approved playback interface and all existing playback behaviour.

## 1. Product contract

| Mode | Availability | Behaviour |
|---|---|---|
| **Standard streaming** (default) | Everyone, always | Efficient standard streaming using the existing Media3/ExoPlayer defaults. No artificial throttling, no reduced quality, no forced prefetch, no disk cache. Free streaming is never degraded to sell StreamBoost. |
| **StreamBoost** (optional toggle, default OFF) | Every user; no entitlement required | Smart adaptive buffering and automatic reconnect. Adapts the forward buffer to measured network health and resumes playback after transient failures with bounded, jittered backoff. Runs only while playback is active. |
| **StreamBoost Pro** (under Pro) | Only when the existing premium entitlement is **ACTIVE** | Adds **Extended buffering** (larger adaptive forward window for unstable connections) and **Disk caching** (bounded local cache used for reconnects and short seek-backs). Strictly bounded by RAM, storage, battery-saver and metered-network policy. |

Hard rules:
1. StreamBoost is optional. Standard mode remains the default and is never artificially slowed.
2. StreamBoost stops buffering, reconnect attempts and cache work when playback stops.
3. The approved playback interface (chrome geometry, tokens, behaviour, subtitles/audio/gesture/PiP/background features) is unchanged. StreamBoost state is surfaced on the Network page (and optionally in player failure/status surfaces that already exist), not by redesigning the player chrome.
4. No promise of zero buffering under all network conditions. Copy says StreamBoost improves resilience/reconnection; it cannot guarantee zero buffering on every network.
5. No pricing or buffer/cache limits are fixed by this document.

## 2. Integration with the existing premium entitlement architecture

The repository already contains a monetization architecture on `feat/4.1-monetization` (kept untouched by this design pass):
- `monetization/MonetizationBridge.kt` — the single UI contract exposing `StateFlow<MonetizationState>` with an `entitlement: Entitlement` and `offerAvailable`; implemented per build type (`debug` real billing/fake provider, `release` no-op so no SDK is linked).
- `monetization/EntitlementPolicy.kt` — pure evaluation of verified Play purchases + sealed cache into `Entitlement.UNKNOWN | NONE | PENDING | ACTIVE | REVOKED | ERROR`; only `ACTIVE` grants.
- `monetization/BillingGateway.kt` / `EntitlementCodec.kt` / `MonetizationConfig.kt` and `docs/monetization/ARCHITECTURE.md`.
- Existing product: `skplayer_ad_free_lifetime` (lifetime Ad-Free); release builds have monetization disabled until the owner configures real IDs.

**StreamBoost Pro integration approach (no new billing surface):**
- Add a pure capability resolver in the streaming layer (proposed `StreamBoostCapabilities`):
  - `proAvailable = (entitlement == Entitlement.ACTIVE)`
  - `smartToggleAvailable = true` for everyone
  - `extendedBufferAvailable = proAvailable && ProPrefs.extendedBufferEnabled`
  - `diskCacheAvailable = proAvailable && ProPrefs.diskCacheEnabled`
- The Network page and streaming backend observe the same `MonetizationBridge.state` snapshot; the UI never computes entitlement itself.
- Offline/Play-unreachable behaviour follows the existing policy: a sealed cached `ACTIVE` entitlement continues to unlock Pro; `UNKNOWN`, `NONE`, `PENDING`, `REVOKED`, `ERROR` never grant Pro. `PENDING` never grants.
- Release build with monetization disabled (`NoOpMonetizationBridge` → non-ACTIVE) keeps Pro locked; base playback, Network URL input and optional StreamBoost remain fully available. No hidden/unofficial bypass.
- **SKU decision is open:** this design treats Pro as a capability under the existing premium entitlement architecture. If the owner later wants a separate SKU, it must go through the existing `MonetizationBridge` / `BillingGateway` behind build-type seams; no pricing, product ID or purchase flow is decided here. `feat/4.1-monetization` and release/Play configuration stay untouched until approved.

## 3. Proposed pipeline

```
URL input (Network page) → validation (http/https/rtsp, UriSafety) → Media3 MediaItem/MediaSource
                                                           │
                                       ┌───────────────────┴───────────────────┐
                                       │ StreamBoostPolicy (pure, unit-tested) │
                                       │ inputs: mode, entitlement, playing,   │
                                       │ network type/metered, battery saver,  │
                                       │ RAM headroom, storage free, measured  │
                                       │ bandwidth/health, stream type/live    │
                                       └───────────────────┬───────────────────┘
                                                           │ outputs
                     ┌─────────────────────────────────────┼──────────────────────────────┐
                     │                                     │                              │
            LoadControl tuning                  ReconnectController                 CacheDataSource
        (standard defaults / adaptive       (failure detection, bounded         (Pro only; HTTP(S) streams)
         forward buffer windows)             jittered backoff, resume)                  │
                     └─────────────────────────────────────┴──────────────────────────────┘
                                                           │
                                              existing Media3Backend / Player4State
                                              (approved playback chrome unchanged)
```

- **Pure policy:** all decisions (`StreamBoostPolicy.decide(inputs)`) live in a pure Kotlin object so every rule is unit-testable without devices, following the existing `EntitlementPolicy` style.
- **Load control:** standard uses the current Media3 defaults. StreamBoost adjusts forward buffer targets adaptively from measured network health; StreamBoost Pro extends the adaptive forward window. Final window values are benchmark-defined (TBD), not constants in this document.
- **Reconnect:** a `ReconnectController` observes player errors/connectivity loss while playing, applies bounded exponential backoff with jitter (attempt count/delay caps TBD by benchmarks), preserves position, and stops immediately when playback stops or the user navigates away. No infinite retry loop.
- **Disk cache (Pro):** Media3 `CacheDataSource` / `SimpleCache` using an app-private cache directory keyed to the existing cache infrastructure. Only for cacheable HTTP(S) streams (live HLS/DASH and RTSP caveats in §6). Bounded by storage policy; LRU eviction; never placed in user media folders; cleared via existing clear-history/storage maintenance and app uninstall.
- **StreamBoost off / Pro locked:** pipeline resolves to stock Media3 defaults; no cache writes, no adaptive load control, no custom reconnect beyond existing player error handling.

## 4. Smart adaptive buffering (StreamBoost)

Inputs available without new libraries: player bandwidth estimate/network meter, buffered position, playback state, connectivity type, battery saver, screen state, live vs VOD, recent rebuffer events.

Policy shape (no numeric limits finalised):
- While playing on a healthy connection, keep a modest efficient forward buffer; do not over-fetch.
- When bandwidth drops or rebuffering is observed, increase the forward buffer within the mode's allowed range, and restore gradually when stable (avoid oscillation).
- When paused, stop aggressive forward buffering; stop all prefetch when playback stops.
- On metered networks or battery saver, temporarily cap/disable aggressive prefetch and (by default) disable Pro disk cache; never override user data/battery preferences silently.

## 5. Automatic reconnect (StreamBoost)

- Triggers on recoverable network errors/connectivity loss while playback is active.
- Uses bounded retries with exponential backoff + jitter; a visible user-facing status in existing surfaces where appropriate; user can stop/cancel immediately.
- Resumes from the last known position using the existing Media3 prepare/seek path; preserves subtitle/audio track selections when possible.
- Not applied to unrecoverable content errors (e.g., 404/410, unsupported format) beyond reporting through existing failure handling.
- Stops when playback stops/pauses or player is released (no background retry loops consuming battery/data).

## 6. Extended buffering and disk cache (StreamBoost Pro)

- **Extended buffering:** a larger adaptive forward buffer under Pro, for unstable connections. Still bounded and lifecycle-stopped; not a fixed file download.
- **Disk cache:** bounded cache for reconnects and short seek-backs on HTTP(S) VOD streams; never caches DRM-protected content beyond what the platform allows; cache writes disabled for live streams where caching is unsafe/ineffective; RTSP has no disk cache support (Media3 limitation) and falls back gracefully.
- **Storage guards:** configurable cache ceiling set after benchmarks; eviction LRU; respect low-storage thresholds and free-space reserve; clearable from app storage settings/maintenance; cache metadata never contains raw URLs with credentials in logs (reuse `UriSafety`/sanitisation rules).

## 7. Resource protection (battery, RAM, storage, mobile data)

- **Battery:** no wake locks beyond the existing playback/foreground service; no reconnect or prefetch while stopped; suspend aggressive features on battery saver.
- **RAM:** buffer windows capped with headroom checks; release cache/load-control objects when the player is released.
- **Storage:** cache strictly bounded and app-private; respect free-space reserve; eviction; no media writes.
- **Mobile data:** metered-network policy suppresses prefetch/cache by default for Pro as well; user sees status on Network page.
- **Lifecycle:** a single owner (`StreamBoostController`) attached to the playback session; `onPlaybackStopped` cancels jobs, clears buffer policy, disables cache writes and releases resources. Verified by unit tests and device battery tests later.

## 8. Benchmark-first plan (before any limits or pricing)

Benchmarks must run on real devices and networks before numbers are chosen; none are set now:
- **Networks:** Wi-Fi, 4G/5G, throttled/lossy/high-latency profiles, mid-stream drop/recover, airplane toggle; no network simulation claiming real-world guarantees.
- **Streams:** HLS VOD + live, DASH VOD + live, progressive MP4, RTSP (cache limitation), subtitle/audio-track streams.
- **Measurements:** time-to-first-frame, rebuffer count/ratio, reconnect success/time, bytes transferred, peak RAM/PSS, battery drain, cache hit ratio, disk usage, thermal/CPU on Android 11 and Android 16 test devices (and physical devices when available).
- **Acceptance gates and limits (buffer windows, retry caps, cache ceiling, data budget) to be agreed with the owner after seeing benchmark results.** Pricing and SKU decisions likewise remain open; nothing in the prototype or this document finalises them.

## 9. Known limitations / open questions

1. Adaptive buffering cannot eliminate buffering on every network; the UI copy explicitly avoids a zero-buffering promise.
2. Media3 disk caching is intended for HTTP(S) streams; live HLS/DASH and RTSP may be unsupported or unsafe to cache — policy must fail closed to standard streaming.
3. Prefetching live streams risks bandwidth waste; defaults should be conservative and benchmark-driven.
4. Entitlement mapping is designed against the existing `feat/4.1-monetization` architecture; the branch is untouched and no billing changes are authorized in this design pass.
5. Real-device battery/data benchmarks are pending; current prototype only demonstrates UI states and interactions (Free vs Premium entitlement preview, optional toggle).

## 10. Explicitly out of scope for this pass

- No Android native implementation, no build or Gradle changes, no `feat/4.1-monetization` or Play/Billing configuration changes.
- No fixed pricing, subscription terms, buffer limits, cache sizes or performance promises.
- No Google Play publication.

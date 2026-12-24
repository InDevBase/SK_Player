# GLM audit round 27
model: glm-5.3-flash
scope: app/src/main/java/com/skplayer/app/playback/{AudioSync.kt, Media3Backend.kt, StreamBoostRuntime.kt} (working tree, incl. the round's diff: onAudioSink wiring, debug A/V sync telemetry, decoder fault injection stop(), CacheRoutingDataSource rewrite)

API claims below marked "bytecode:" were verified against the gradle-cache jars actually on the
build classpath (media3-exoplayer-1.4.1 / media3-common-1.4.1, api+runtime jars), not from memory.

## Findings

### G27-01 | high | AudioSync.kt:50-56,73-81,209-210
- evidence: `appliedDelayMs` is only ever written in `DelayAudioProcessor.onFlush()` (line 77) and
  cleared only in `onReset()` (line 85, sink release). `DelayAudioProcessorChain.getMediaDuration`
  (line 209-210) subtracts `appliedDelayMs` from **every** position the sink reports. But in
  Media3 1.4.1 `DefaultAudioSink.configure` builds the processor pipeline only for
  `audio/raw` PCM; for compressed/passthrough formats it constructs an empty
  `AudioProcessingPipeline(ImmutableList.of())` (bytecode: configure branch at `ifeq 287` →
  `ImmutableList.of()`), so `onFlush()` never runs for a passthrough stream — while
  `getCurrentPositionUs` → `applyMediaPositionParameters` still calls
  `audioProcessorChain.getMediaDuration(...)` unconditionally (bytecode: DefaultAudioSink
  `applyMediaPositionParameters` offset 66-70, reached from `getCurrentPositionUs`).
  Result: after any PCM stream with offset X, a subsequent AC-3/E-AC3 passthrough stream (same
  engine, `appliedDelayMs` never reset except on sink release) gets X ms subtracted from its
  positions although no silence was inserted into it.
- repro: set audio offset to e.g. 300 ms; play an AAC (PCM) item; then play an AC-3/E-AC3 item on
  a device whose `AudioCapabilities` allow passthrough (common on TV/box devices; not visible on
  the emulator, which is why the soak never caught it). Observe reported position/subtitle timing
  on the second item.
- expected: the sink's media-time mapping must only compensate silence that was actually inserted
  into the current stream. A passthrough stream has no inserted silence, so its positions map 1:1.
- actual: the stale delay from the previous PCM stream is subtracted; the reported position runs
  `delayMs` behind media time, shifting A/V in the *opposite* direction of the user's offset.
- suggested fix: make the mapping conditional on the silence actually being in the active
  configuration — e.g. have `DelayAudioProcessor` record `configured`/`active` state and expose
  "silence applied for current sink configuration"; in
  `DelayAudioProcessorChain.getMediaDuration`, subtract only when the processor was flushed into
  the currently installed pipeline (reset the snapshot when the sink configures a non-PCM
  format). A cheap structural alternative: keep the chain's provider but have the processors
  factory reinstall a plain chain for non-PCM, or clamp the correction with a generation flag
  set in `onFlush`/cleared in a sink `Listener.onAudioSessionId`/configure path.
- verification requirement: instrumented test on a passthrough-capable device (or a
  Robolectric/shadow test driving `DefaultAudioSink.configure` with a non-raw Format after a PCM
  one): assert `player.currentPosition` on the passthrough item is not offset by the previous
  delay; plus a JVM test pinning `DelayAudioProcessorChain.getMediaDuration` behavior for the
  "processor not flushed" state.

### G27-02 | medium | AudioSync.kt:59-62
- evidence: `onConfigure` throws `UnhandledAudioFormatException` for every encoding except
  `ENCODING_PCM_16BIT`. In Media3 1.4.1 there is no graceful fallback: `DefaultAudioSink.configure`
  catches `UnhandledAudioFormatException` (exception table 214→226) and **rethrows it as
  `AudioSink.ConfigurationException`** (bytecode verified) — it does not retry at 16-bit. Today
  this is latent: `DefaultRenderersFactory.enableFloatOutput` defaults to false and
  `SyncAwareRenderersFactory` never enables it (bytecode: field defaults false; builder chain in
  Media3Backend.kt:130-140 sets only decoderFallback/extensionMode). But the moment float output
  is turned on (or a future base class enables it), every float-decode path fails playback hard
  with an audio-track error instead of degrading. Same line also means the delay is silently a
  no-op for passthrough/offload (no warning, no diag flag).
- repro: add `.setEnableFloatOutput(true)` to the sink builder (or enable it in
  `SyncAwareRenderersFactory.buildAudioSink`) and play content whose decoder outputs float PCM on
  a device that supports float output.
- expected: the processor chain either handles float (insert silence in the input encoding —
  frames/bytes math is encoding-independent via `bytesPerFrame`) or degrades to pass-through with
  clock mapping disabled for that stream, never killing playback.
- actual: `AudioSink.ConfigurationException` → ExoPlaybackException → playback failure for all
  content on that path; rescue retries (RETRY_AUDIO) cannot fix a format-intrinsic throw.
- suggested fix: in `onConfigure`, compute `bytesPerFrame` from `inputAudioFormat.pcmEncoding`
  (Util.getPcmFrameSize) instead of hard-coding `2 * channelCount`, and support
  ENCODING_PCM_FLOAT/24-bit; keep the throw only for genuinely unsupported (non-linear) encodings.
  Also expose a diagnostics bit when the delay is not applied for the active stream kind.
- verification requirement: JVM unit test configuring `DelayAudioProcessor` with
  `ENCODING_PCM_FLOAT` (silence bytes correct for 4-byte frames); device run with float output
  enabled playing an AAC file without playback failure.

### G27-03 | medium | Media3Backend.kt:159-186
- evidence: the debug A/V sync telemetry baselines `syncBaseDiffUs` exactly once per media id
  (`compareAndSet(Long.MIN_VALUE, diffUs)`, line 176) and never re-arms it. `diffUs` is
  `sink.getCurrentPositionUs(false) - presentationTimeUs` where the raw sink position excludes the
  current stream offset. Any seek flushes the sink and starts a new stream with a new offset, so
  `diffUs` shifts by (old offset − new offset) permanently for the rest of the stream. The only
  filter is `abs(driftMs) > 60_000` (line 180), so a seek whose PTS delta is ≤ 60 s passes and
  every subsequent sample is offset by the seek distance. The same base is also not reset by
  `setMedia` (see G27-04).
- repro: debug build, play a VOD item, seek to 45 s, then run `diagnosticsSummary()`:
  `sbSyncAvgMs`/`sbSyncLast` report ≈ −45000 (the seek distance), not clock drift, for every
  remaining sample of that stream.
- expected: drift should be measured against a baseline re-established at each stream
  discontinuity (or the sample discarded when the discontinuity is detected), so the statistic
  keeps measuring clock drift.
- actual: seek distance is baked into the baseline; `sbSyncAvgMs`/`sbSyncMaxMs` in the debug
  report and soak evidence become meaningless after the first seek.
- suggested fix: re-baseline on discontinuity — either reset `syncBaseDiffUs` in
  `AnalyticsListener.onPositionDiscontinuity`/`onSeekProcessed`, or treat a |driftMs| jump > some
  small bound (e.g. 500 ms between consecutive frames) as a re-baseline trigger instead of a data
  point; alternatively compare against the renderer position (which includes streamOffsetUs).
- verification requirement: JVM/instrumented test simulating a baseline shift (feed two
  discontinuous (audioUs, pts) pairs) asserting the reported drift returns to ≈ 0 after a seek;
  plus a soak run whose log shows sbSyncAvgMs returning to small values after seeks.

### G27-04 | low | Media3Backend.kt:393-400
- evidence: `setMedia` resets `decoderStatus`/`audioDecoderName` and bumps the generation, but —
  unlike `noteMediaId` (lines 376-385, which calls `resetSyncTelemetry()`) — never calls
  `resetSyncTelemetry()` for the sync counters, and the follow-up `onMediaItemTransition` cannot
  do it either because `noteMediaId` early-returns when the id already matches
  (`generationMediaId = request.uri` was set at line 397 before the transition fires).
- repro: play item A (samples accumulate), then `setMedia(item B)` on the same engine and read
  `diagnosticsSummary()`: `sbSyncN`/`sbSyncAvgMs`/`sbMeta` still contain item A's samples, and
  the stale base poisons B's drift per G27-03.
- expected: every media replacement starts a fresh telemetry window.
- actual: counters and baseline leak across media replacements.
- suggested fix: call `resetSyncTelemetry()` in `setMedia` (or move the reset into the
  generation-bump helper both paths share).
- verification requirement: JVM unit test on the backend (or a small seam) asserting
  `syncSamples == 0` after `setMedia` on a second item; spot-check `sbSyncN` in a two-video
  device run.

### G27-05 | low | StreamBoostRuntime.kt:289-313
- evidence: two smaller issues in the rewritten `CacheRoutingDataSource`. (a) `open()` builds a
  fresh `DefaultDataSource.Factory(appContext)` + `CacheDataSource` on **every** open instead of
  reusing one DataSource instance per `createDataSource()` call (Media3 DataSources are designed
  to be re-opened); for chunked/segmented VOD this reconstructs the upstream stack per segment
  and drops any per-factory configuration (timeouts/user agent) from the call site. (b) the
  `cacheGate` is `AtomicBoolean(false)` at construction and is only set inside
  `StreamBoostRuntime.update()` (line 462), which runs from the 1 Hz sampler / state callbacks;
  the first network `open()` after `prepare()` can therefore race the gate and bypass the cache
  even in the steady state where caching is allowed. (c) `read()` with `active == null` silently
  returns `C.RESULT_END_OF_INPUT` (line 310-313), which would mask a misuse bug as a clean EOS.
- repro: (a) enable Pro cache on an HLS/segmented VOD and count constructed DataSources per
  segment; (b) start playback immediately after engine construction with caching allowed and
  observe the first segment bypassing the cache; (c) call `read()` before `open()` in a unit test.
- expected: one upstream DataSource per routing DataSource (re-opened per segment); the gate's
  initial value derived from the construction-time plan (`currentPlan.cacheAllowed`) so the first
  open already reflects the policy; `read()` before `open()` should throw `IllegalStateException`
  per DataSource contract rather than fake EOS.
- actual: per-open rebuild, first-open gate race, silent EOS.
- suggested fix: construct the upstream/cache sources once in the constructor (cache obtained via
  `cacheHolder.peek()` at construction, falling back to `await` only on the first open), seed
  `cacheGate` from the initial plan when `cacheRequested`, and make pre-open `read()` throw.
- verification requirement: JVM test asserting one upstream source per routing source and gate
  initialization; a device log confirming the first segment after prepare is served through
  `CacheDataSource` when the gate allows it.

### G27-06 | low | StreamBoostRuntime.kt:238-243
- evidence: `AdaptiveLoadControl.shouldStartPlayback` compares raw media `bufferedMs` against
  `window.playbackBufferMs`/`afterRebufferMs` without scaling by `parameters.playbackSpeed`.
  Stock `DefaultLoadControl.shouldStartPlayback` scales the threshold through
  `Util.getPlayoutDurationForMediaDuration(required, parameters.playbackSpeed)` (bytecode
  verified in 1.4.1), so at 2x speed stock starts earlier (requires less buffered media time)
  while the active StreamBoost path does not. The class comment claims standard mode keeps "the
  exact stock buffer behavior" — that holds (it delegates), but the active Pro path diverges
  from stock semantics at speeds ≠ 1.
- repro: enable StreamBoost Pro, set speed 2.0, start a VOD: start-of-playback requires the full
  `playbackBufferMs` of media buffer whereas stock Media3 would require required/speed.
- expected: the active path mirrors stock's speed-scaled start threshold (or the divergence is
  documented as intentional).
- actual: stricter start threshold than stock at >1x, looser at <1x.
- suggested fix: scale `required` by `parameters.playbackSpeed` exactly as
  `DefaultLoadControl` does (use `Util.getPlayoutDurationForMediaDuration`), or document the
  deviation in the class KDoc.
- verification requirement: JVM unit test with synthetic `LoadControl.Parameters` at speed 1.0
  and 2.0 asserting the threshold matches stock's scaled value.

### G27-07 | low | Media3Backend.kt:631-635 (with 505-514, 596-609)
- evidence: when the queued rescue fires while the user has paused, `executeRescue` marks
  `lastOutcome = "cancelled"` and returns — but leaves `lastFailurePositionMs` (still ≥ 0),
  `noticeOnRecovery` (true, set at line 609) and `rescueTotalAttempts` (> 0, incremented at line
  596) armed. The recovery check in `sampleStreamState` (lines 505-514) then fires on the user's
  own later resume: once position passes failure point + 3 s, it counts `recoveriesTotal += 1`,
  sets `lastOutcome = "recovered"` and toasts "Playback recovered" although no rescue ran.
- repro: trigger a retryable error, pause within the rescue delay window (or before the retry
  executes), wait for the "cancelled" outcome, then resume and play 4 s → recovery toast +
  `sbRec` incremented with zero executed rescue actions.
- expected: a cancelled rescue clears its recovery bookkeeping (failure position, notice flag),
  so a user-initiated resume is not reported as an engine recovery.
- actual: false "recovered" attribution in diagnostics and a misleading toast.
- suggested fix: in the `!wasPlaying`/stale-key cancel paths, clear `lastFailurePositionMs`,
  `noticeOnRecovery` (and consider whether `rescueTotalAttempts` should stay for accounting) —
  or gate the recovery branch on `lastOutcome == "recovering"`.
- verification requirement: unit test driving handlePlaybackError → cancel (paused) → resume and
  asserting `recoveriesTotal == 0` and no notice; soak log check that `sbRec` only rises when a
  retry actually executed.

### G27-08 | low | AudioSync.kt:29-35,70-71
- evidence: the class KDoc claims the clock is fixed by "two explicit pieces": (1)
  `getDurationAfterProcessorApplied` declaring the longer output duration and (2)
  `getMediaDuration` subtracting the delay. In Media3 1.4.1 piece (1) is a no-op: a bytecode scan
  of the full media3-exoplayer-1.4.1 runtime jar shows `AudioProcessor.getDurationAfterProcessor
  Applied` is referenced only by processors themselves (TrimmingAudioProcessor, Sonic, …);
  `DefaultAudioSink` maps durations exclusively through `AudioProcessorChain.getMediaDuration`.
  The override at lines 70-71 is never invoked by the sink in this dependency version (the API
  is consumed by the sink only in later Media3 releases). The shipped behavior is still correct
  because piece (2) is wired, but the documentation overstates the mechanism and the override is
  dead code that will silently start mattering (or mask a bug) on a future Media3 bump.
- repro: not a runtime repro — set a breakpoint/log in `getDurationAfterProcessorApplied` with
  media3 1.4.1 on the classpath: it is never called during playback.
- expected: documentation matches what the pinned Media3 version actually consults; dead overrides
  are either removed or annotated as forward-compat.
- actual: doc presents a two-mechanism fix where one half is inert in 1.4.1.
- suggested fix: rewrite the KDoc to state that in 1.4.1 the mapping is carried solely by
  `DelayAudioProcessorChain.getMediaDuration` (verified against the 1.4.1 bytecode), and keep the
  override only with a comment that it activates on Media3 versions that consult it.
- verification requirement: doc-only change; verification is the bytecode citation plus a grep of
  the resolved media3 version in gradle deps recorded next to the doc.

No findings at critical severity. Dimensions 4 (gestures/accessibility) and the UI-recomposition
part of dimension 5 have no code in this round's three files — see limits.

## Not audited / limits
- No device or emulator run was performed in this round; runtime claims rest on code reading plus
  bytecode verification of the media3-exoplayer/common 1.4.1 jars from the project's gradle cache
  (/home/ubuntu/.gradle/caches/8.11.1/transforms/...). G27-01 and G27-02 in particular need a
  passthrough-capable device to reproduce; the emulator cannot show them.
- Gesture targets, content descriptions and semantics (dimension 4) live in
  app/src/main/java/com/skplayer/app/ui/**, which is outside this round's three in-scope files —
  not audited here.
- Performance: the 1 Hz `diagnosticsState` emission always carries a new `timestampMs`, so it
  emits every tick; the only consumer found reads `.value` once (B2App.kt:260), so no
  recomposition churn was demonstrable from these files alone. UI collectors were not audited.
- PlaybackRescuePolicy, StreamBoostPolicy, SkRenderersFactory/SubtitleSync, DecoderSelectorFactory
  and the Player4 UI were read only as context for the in-scope files; their internal correctness
  is out of scope for this round.
- The jvm-tests.log shows "399 tests, 0 failures/errors (2026-12-24 hardening)" but the suite was
  not re-executed in this audit; no test run evidence is claimed beyond that log line.
- AudioSync unit tests referenced by the KDoc were not opened/verified beyond what the in-scope
  files claim.

## End
AUDIT-DONE

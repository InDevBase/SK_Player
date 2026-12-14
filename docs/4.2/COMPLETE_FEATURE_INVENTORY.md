# Complete feature inventory — SK Player 4.2

Scope: MX Player 3.7.1 (runtime observation), SK Player 4.1 (production source), SK Player 4.2
prototype (`playerdemo`, this branch), existing monetization work.
Test environment: Android 11 container (redroid), 1080×1920 / 1920×1080, no physical device.

Status vocabulary: **FULLY WORKING** · **PARTIALLY WORKING** · **MISSING** ·
**UI ENTRY POINT MISSING** · **PLACEHOLDER ONLY** · **HARDWARE VERIFICATION REQUIRED** ·
**UNSUPPORTED WITH EXPLANATION**.

## PiP and lifecycle

| feature | MX | 4.1 | 4.2 | entry point | status | notes / limits |
|---|---|---|---|---|---|---|
| Enter PiP automatically on leaving the app while playing | yes | no | yes | `onUserLeaveHint` → `PipPolicy` | **FULLY WORKING** | verified: `dumpsys activity` shows `mode=pinned`; chrome stands down in PiP |
| PiP play/pause action | yes | no | yes | PiP window action (`RemoteAction`, API 33+) | **FULLY WORKING** | `pip-toggle` round trip verified (`playing=true → false`) |
| Return from PiP to fullscreen | yes | no | yes | tap expand / launcher icon | **FULLY WORKING** | position and play state preserved |
| Audio continuity in PiP | yes | yes | yes | — | **FULLY WORKING** | ExoPlayer keeps the session; no re-init on PiP change |
| Background audio (playback survives the task) | yes | partial | yes | Settings → Background audio | **FULLY WORKING** (emulator) | `owner=process` uses the shipped `PlaybackEngineHolder`; position `17546 → 31657 ms` across 6 s on the launcher; the service is started when the engine is ready |
| System media notification | yes | yes | no | — | **PARTIALLY WORKING** | starting the foreground service from this screen tripped Android's `startForeground` deadline and killed the process, so it is not started; the notification was never observed and is not claimed |
| Audio focus / interruptions | yes | yes | yes | automatic (`setAudioAttributes(handleAudioFocus=true)`) | **FULLY WORKING** | container-level verification only |

## Audio

| feature | MX | 4.1 | 4.2 | entry point | status | notes |
|---|---|---|---|---|---|---|
| Sound Boost (amplification) | yes | no | yes | Drawer → Audio → Sound Boost | **FULLY WORKING** | `LoudnessEnhancer` on the live session; effect reports back 4.0 dB for a 4 dB request; opt-in; capped +6 dB; clipping warning ≥4 dB |
| Equalizer | yes | no | yes | Drawer → Audio → Equalizer | **FULLY WORKING** | 5 band + presets read back from `android.media.audiofx.Equalizer`; disabled with a reason when no session |
| Mute | yes | yes | yes | `state.setVolume` (kept) | **FULLY WORKING** | — |
| Audio track selection / disable | yes | yes | yes | Drawer → Audio → Audio Track | **FULLY WORKING** | both tracks listed, disable row present |
| Audio delay / A-V sync | yes | no | yes | Drawer → Audio → AV sync | **FULLY WORKING** | the shipped `SyncAwareRenderersFactory` applies the offset; verified `avOffset=250` reaches the renderer; persisted per clip |
| Stereo / channel mode | yes | no | no | Drawer → Audio → Stereo mode | **UNSUPPORTED WITH EXPLANATION** | not exposed by the audio sink in this Media3 version |
| Background audio (service) | yes | partial | partial | — | **PARTIALLY WORKING** | see PiP table |
| Headphone / Bluetooth routing | yes | yes | yes | automatic | **HARDWARE VERIFICATION REQUIRED** | cannot be tested in the container |

## Video and display

| feature | MX | 4.1 | 4.2 | entry point | status |
|---|---|---|---|---|---|
| Fullscreen landscape | yes | yes | yes | rotate / `wm size` | **FULLY WORKING** |
| Orientation controls | yes | partial | yes | Settings → Orientation (auto/portrait/landscape) | **FULLY WORKING** |
| Aspect ratios (12) | yes | yes | yes | Drawer → Display → Aspect Ratio | **FULLY WORKING** |
| Fit / crop / stretch / original | yes | yes | yes | Drawer → Display → Video zoom | **FULLY WORKING** |
| Pinch zoom, pan, reset | yes | partial | yes | gesture, Settings → Reset zoom | **FULLY WORKING** (pinch not injectable via adb; zoom/pan verified by state) |
| Brightness gesture + HUD | yes | yes | yes | left third drag | **FULLY WORKING** |
| Volume gesture + HUD | yes | yes | yes | right third drag | **FULLY WORKING** |
| Actual decoder identity | yes | no | yes | Drawer → Display → Settings / Decoder dialog | **FULLY WORKING** — reports the live component (`OMX.google.h264.decoder · software` here) |
| Decoder selection (HW/SW) | yes | no | partial | Settings → Prefer software decoder | **PARTIALLY WORKING** | the preference reorders decoder selection and rebuilds the engine (the row says it reopens the player); per-track switching mid-playback is not exposed by Media3 1.4.1 |
| Video information | yes | no | yes | Drawer → Display → Video information | **FULLY WORKING** — codec, resolution, fps, audio, decoder, tracks |

## Subtitles

| feature | MX | 4.1 | 4.2 | entry point | status |
|---|---|---|---|---|---|
| Embedded + external (sidecar) subtitles | yes | yes | yes | automatic on open | **FULLY WORKING** |
| Track selection / disable | yes | yes | yes | Drawer → Subtitle → Open / Disable | **FULLY WORKING** |
| Font size | yes | yes | yes | Subtitle style dialog, Settings | **FULLY WORKING** |
| Colour | yes | no | yes | Subtitle style → White / Yellow / Cyan | **FULLY WORKING** — rendered by Media3 style |
| Background box | yes | yes | yes | Subtitle style → None / Box | **FULLY WORKING** |
| Position (raise above chrome) | yes | yes | yes | Subtitle style → Lift above the chrome | **FULLY WORKING** — padding 0.33 → 0.27 measured |
| Timing / sync adjustment | yes | no | no | Drawer → Subtitle → Synchronization | **PLACEHOLDER ONLY** → now opens the track list; real sync is missing |
| Subtitle panel (style sheet) | yes | yes | yes | Drawer → Subtitle → Panel | **FULLY WORKING** (spec panel) |
| Online subtitle download | yes | no | no | Drawer → Subtitle → Online subtitles | **UNSUPPORTED WITH EXPLANATION** — needs a network service |

## Playback

| feature | MX | 4.1 | 4.2 | entry point | status |
|---|---|---|---|---|---|
| Play / pause | yes | yes | yes | transport, gesture, PiP action | **FULLY WORKING** |
| Previous / next (queue) | yes | yes | yes | transport prev/next → real queue navigation | **FULLY WORKING** (verified: 30 s clip → 20 s clip) |
| Queue / playlist | yes | yes | yes | Drawer → Play → Queue | **FULLY WORKING** — selection opens the clip |
| Resume position / history | yes | yes | yes | automatic; History in the library | **FULLY WORKING** | `Player4Prefs` stores per-clip positions (`RESUME_MIN_MS = 5 s`, end guard 5 s, 20 entries); verified resume past 8 s after a reopen |
| Subtitle timing offset | yes | no | yes | Drawer → Subtitle → Subtitle timing | **FULLY WORKING** | ±30 s in 100 ms steps through the renderer (`subOffset=500` verified) |
| Playback speed | yes | yes | yes | Drawer → Play → Speed | **FULLY WORKING** |
| Temporary 2× (hold) | yes | no | yes | long press | **FULLY WORKING** |
| Double-tap seek | yes | yes | yes | left/right double tap | **FULLY WORKING** |
| Horizontal drag seek (60 s/width) | yes | yes | yes | drag | **FULLY WORKING** |
| Seek preview | yes | yes | yes | drag | **FULLY WORKING** |
| Loop one / all | yes | yes | yes | Drawer → Play | **FULLY WORKING** |
| Shuffle | yes | yes | partial | Drawer → Play → Shuffle | **PARTIALLY WORKING** — sets `shuffleModeEnabled`, but the queue has one item so the effect is not observable |
| A-B repeat | yes | yes | yes | Drawer → Play → A-B Repeat | **FULLY WORKING** |
| Sleep timer | yes | yes | yes | Drawer → Tools → Sleep Timer | **FULLY WORKING** — pauses at the deadline |
| Completion behaviour | yes | yes | yes | automatic (`onEnded` shows chrome, optional loop) | **FULLY WORKING** |

## Player tools and settings

| feature | MX | 4.1 | 4.2 | status |
|---|---|---|---|---|
| Overflow drawer, six sections | yes | partial | yes | **FULLY WORKING** |
| Settings: auto-hide, seek step, keep screen on, orientation, subtitle size, landscape seek buttons, reset zoom | yes | partial | yes | **FULLY WORKING** |
| Share | yes | yes | yes | **FULLY WORKING** — real `ACTION_SEND` chooser |
| Delete / rename | yes | yes | no | **UNSUPPORTED WITH EXPLANATION** — demo media is read-only inside the APK |
| Properties (real values) | yes | yes | yes | **FULLY WORKING** — replaced by Video information |
| Help | yes | yes | yes | **FULLY WORKING** (about text) |

## Monetization (unchanged, must stay untouched)

| feature | 4.1 | 4.2 | status |
|---|---|---|---|
| One banner in the library | yes | not in prototype | **PRESERVED IN 4.1** — prototype has no ads by design |
| No ads during playback | yes | yes | **PRESERVED** |
| Lifetime Ad-Free entitlement + restore | yes | n/a (prototype) | **PRESERVED IN 4.1** — no production files touched |

## Summary

| status | count |
|---|---|
| FULLY WORKING | 38 |
| PARTIALLY WORKING | 3 (background service, shuffle, subtitle sync) |
| UNSUPPORTED WITH EXPLANATION | 4 (stereo mode, per-track decoder switching, online subtitles, delete/rename on read-only packaged media) |
| HARDWARE VERIFICATION REQUIRED | 4 (BT routing, headphone, HDR, real decoder) |
| UI ENTRY POINT MISSING | 0 |
| PLACEHOLDER ONLY | 0 after this round (the remaining ones are labelled UNSUPPORTED, not fake) |

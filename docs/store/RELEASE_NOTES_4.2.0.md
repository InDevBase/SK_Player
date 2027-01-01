# SK Player 4.2.0 — Play Store Release Notes

## Play Console "What's New" (487 / 500 characters)

SK Player 4.2.0 brings our redesigned offline video player:
• Clean Light, Graphite Dark & AMOLED themes
• 3 Player Styles: Professional Power (Free default), plus Premium Modern & Cinematic Minimal (free preview available)
• Customizable player controls (Bottom or Center layout & button toggles)
• Precision frame-accurate seeking, smooth gestures & hold-to-2× speed
• Optional 200% speaker Volume Boost with headphone/Bluetooth safety guards
• StreamBoost adaptive network buffering & improved PiP

---

## Full Release Changelog (4.2.0 — `versionCode 29`)

### Playback & Engine
- **Frame-Accurate Seeking:** Video-keyframe-aware Matroska cue filtering eliminates paused seek overshoots on multi-track MKV files with subtitle cues.
- **Real-Time Timeline & Single-Session PiP:** Immediate playhead synchronization across control hide/reveal cycles, rotations, and Picture-in-Picture transitions; single active playback session policy prevents duplicate audio/player instances.
- **Refined Gestures:** Drift-free symmetric horizontal seeking, 3× slide-up fine scrubbing, improved hold-to-2× touch stability, brightness/volume vertical gestures, pinch-to-zoom, and double-tap ±10 s seeking.
- **Audio & Subtitles:** Reliable multilingual audio persistence (including Tamil ISO-639-2/T `tam`/`ta`), un-zoomed subtitle overlay positioned cleanly above controls across zoom levels and font scales, simplified Audio/Subtitle/Decoder dialogs, and truthful codec compatibility reporting for AC-3 / E-AC-3 tracks.
- **Safe Volume Boost (Optional, Off by Default):** Up to 200% UI amplification on built-in speakers with automatic fail-closed safety drop when wired headphones, USB audio, or Bluetooth devices connect.
- **Manual Orientation Persistence:** Preserves manually selected landscape orientation, speed, zoom, and lock across Hardware/Software decoder switches.

### Design, Library & Network
- **Redesigned UI:** Clean classic Light theme, balanced Graphite Dark mode, and optional pure-black AMOLED theme.
- **Three Player Styles:** Professional Power is free and default; Premium Modern and Cinematic Minimal are included with Lifetime Premium and can be previewed free from Settings → Appearance.
- **Player Customization:** Choose Bottom or Center playback controls and toggle individual buttons.
- **Auto-Refreshing Library:** Instant MediaStore updates when videos are added, renamed, or deleted.
- **Network & StreamBoost:** Direct HTTP/HTTPS/HLS/DASH/RTSP playback with security notices for unencrypted HTTP or credential-bearing links, plus opt-in StreamBoost adaptive buffering (and bounded Pro disk cache for Lifetime Premium).

### Known Codec Compatibility Note
- Audio formats such as **AC-3 (Dolby Digital)** and **E-AC-3 (Dolby Digital Plus)** are played using your Android device's built-in OEM decoders or supported audio passthrough. On devices without built-in Dolby decoders, SK Player clearly identifies the detected track and codec rather than hiding it.

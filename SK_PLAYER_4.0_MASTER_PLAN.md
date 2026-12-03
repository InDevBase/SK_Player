# SK PLAYER 4.0 — MASTER PLAN

## 1. Vision

A professional Android video player that feels immediately familiar to a
six-year MX Player user, plays almost anything a phone can decode, and keeps
SK Player's clean native Compose design.

- **Familiarity:** control placement, gesture zones and muscle memory follow the
  MX Player conventions users expect (documented in `PROFESSIONAL_UI_UX_SPEC.md`).
- **Compatibility:** Media3 first, with a *measured* codec-gap list and a
  justified fallback strategy (`ADR_PLAYBACK_ENGINE.md`).
- **Originality:** original SK Player branding, icons, palette and code. No MX
  Player assets, icons, strings or source are used.

## 2. Approved scope

| Area | Features |
|---|---|
| Interaction | MX-inspired control placement, brightness/volume gestures, precise bounded seeking, reliable double-tap seek, pinch zoom/pan, advanced lock, auto-hide policy |
| Decoding | hardware decode, software decode, automatic decoder fallback |
| Audio | audio sync, equalizer, background audio, MediaSession |
| Subtitles | subtitle sync, advanced styling (libass), embedded fonts |
| Media | seek-bar thumbnail previews, playlists, A-B repeat |
| Display | HDR where the device supports it |
| Quality | CPU/RAM/battery efficiency, native responsiveness |

## 3. Explicitly out of scope

NAS, SMB, FTP, SFTP, DLNA, Chromecast, cloud accounts, ads, subscriptions,
analytics, AI features. Existing HTTP/HTTPS/HLS/DASH/RTSP support is preserved.

## 4. Gate before implementation

4.0 **production release** may start only when the 3.5 stability release has:

- all 271 checklist items either PASS with evidence or BLOCKED for documented
  device reasons **and** a signed-off device test report;
- no open critical/high defect;
- performance baselines measured on at least three device classes;
- a resolution for the signing identity (BUG18) so upgrades work.

**Current status: gate NOT satisfied** (no device/emulator, no 3.4 signing key).
Nothing in this document authorises a production release.

### 4.1 Development authorisation (recorded 2026-12-02)

The user accepted the 3.5 UI (MX-2025 polish build `v3.5-mx-polish-rc3`) and
explicitly postponed further UI/UX polish, and authorised **isolated
next-generation development** on the branch `develop/4.0`:

- `main` and the released 3.5 artifacts stay frozen; the git tag
  `3.5-rc3-baseline` marks the accepted baseline (commit `2d60862`).
- 4.0 work happens only on `develop/4.0` and lands through pull requests; nothing
  is merged into `main` without review and a device-verified release gate.
- The 73 BLOCKED verification items, BUG18 signing and the missing dependency
  CVE scan remain **open**. This authorisation does not close them.
- The UI is frozen: the player layout, library, branding and brightness/volume
  gestures are not to be redesigned. MX Player 2025 remains the only reference
  for future visual work.

## 5. Phases

Sequencing updated for the user's stated priority: the **playback engine comes
first**, then professional features in dependency order. UI phases P1 and P6 stay
frozen/deferred as recorded in §4.1.

| Phase | Deliverable | Depends on | Acceptance | State |
|---|---|---|---|---|
| P0 | Device baseline + codec gap report | hardware | `DEVICE_CODEC_RESULTS.md` filled | BLOCKED (no device) |
| **P1e** | **Playback engine layer**: `PlaybackBackend`, `Media3Backend`, `DecoderPolicy`, capability probe, structured failures, safe fallback, state-preserving transition | nothing | pure policies unit tested; engine settings from documented Media3 behaviour; no fake decoder modes | **implemented on `develop/4.0`** |
| P1 | Interaction layer refactor | P0 | gesture regression suite green on device | deferred (UI frozen) |
| P2 | Subtitle engine v2 (libass, sync, styling) | P1e, licence review | ASS styling renders; 20 samples match | not started |
| P3 | Audio: equalizer, audio/subtitle sync, MediaSession/background | P1e | background playback verified on device | not started |
| P4 | Media: thumbnail previews, playlists, A-B repeat | P1e | p95 seek preview < 150 ms; queue survives rotation | not started |
| P5 | Decoder fallback hardening (only if P0 proves a gap) | P1e, P0 | fallback engages only for failing files; battery delta < 10 % | policy done, device check BLOCKED |
| P6 | HDR verification + tone mapping checks | P0 | HDR10/HLG verified per device | not started |
| P7 | Release hardening | all | full 13-layer audit, signed release, upgrade from 3.5 | blocked by BUG18 |

## 6. Acceptance criteria (top level)

1. Every approved feature has an automated test (JVM and/or instrumented) plus a
   recorded device test row.
2. No regression in the existing 170 JVM tests; the suite grows with each phase.
3. 320dp layout, font scale 200 %, TalkBack on the player controls, and PiP all
   verified on device.
4. Cold start ≤ 1.2 s, seek latency p95 ≤ 250 ms, no memory growth over 30 min.
5. APK growth from fallback engines justified by the codec-gap report.
6. Licence review signed for any new native dependency.

## 7. Rollback plan

- Each phase is a separate branch and release candidate.
- The 3.5 stability APK (`SK_PLAYER_3.5_STABILITY.zip`) is the rollback target.
- Native engines are isolated behind a feature flag so a disable-only update can
  restore the Media3-only path without re-architecting.
- Database/preference migrations are additive and versioned; no destructive
  migration without a backup step.

## 8. Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Device gap list forces a second engine | size, complexity, licence | gate on measured data; ADR before adoption |
| libass NDK build complexity | schedule | CMake recipe pinned, prebuilt only after licence review |
| LGPL compliance mistakes | legal | `LICENSE_COMPATIBILITY.md` checklist per release |
| Gesture regressions (muscle memory) | UX | dedicated gesture test suite + device walkthroughs |
| HDR complexity per vendor | quality | verify with real HDR clips; document unsupported devices |
| Memory on low-RAM devices | stability | memory budgets per phase; thumbnails capped |

## 9. Test strategy

- JVM unit tests for all policy (gesture, seek, history, sanitising, layout).
- Compose UI tests for control presence/duplication, 320dp fit, accessibility
  actions.
- Instrumented device matrix (`TEST_MATRIX.md`): formats, gestures, PiP,
  lifecycle, process death, TalkBack, font scale, split screen.
- Macrobenchmark for startup, jank, seek, and memory over 30 minutes.
- A/B measurement for any engine decision.

## 10. Deliverables of this planning cycle

`OPEN_SOURCE_REUSE_AUDIT.md`, `LICENSE_COMPATIBILITY.md`,
`PLAYBACK_ENGINE_COMPARISON.md`, `CODEC_COMPATIBILITY_MATRIX.md`,
`SK_PLAYER_4.0_ARCHITECTURE.md`, `SK_PLAYER_4.0_CHECKLIST.md`,
`ADR_PLAYBACK_ENGINE.md`, `PROFESSIONAL_UI_UX_SPEC.md`.

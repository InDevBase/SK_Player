# SK Player 4.1 — release notes (release candidate 1)

**Application** SK Player · **Package** `com.skplayer.app` · **Version** 4.1.0 · **versionCode 28**
**Developer** KARISHAN SIVAKUMAR · `sk@vizhi.me` · https://sk.vizhi.me
**Engine** Media3 (ExoPlayer) 1.4.1 · **minSdk** 26 · **targetSdk/compileSdk** 36

---

## What 4.1 adds over 3.5.1 (the version on Google Play, versionCode 26)

### Background playback (4.0 engine work)
- A real `MediaSessionService` owns the engine: playback continues when the screen goes off, the
  app is backgrounded, or another app comes to the front.
- The library shows a now-playing bar that controls the same engine the player uses.
- Explicit, identity-keyed ownership between the player screen and the service, so a paused screen
  and a running service can never both believe they own playback. Leaving the app pauses playback
  only when background audio is switched off.
- Media3 only: no bundled codecs, no GPL components, libass is built and tested in CI but **not**
  packaged.

### Library and queue
- Queue, subtitle style, audio timing, subtitle timing, equalizer and A-B repeat are reachable from
  Playback settings at every window size. Before 4.1 they lived in a transport overflow slot that
  the deck never created on narrow screens, so six features had no entry point at all.
- Sorting is one toolbar control with a bottom sheet (name, date, size, duration, ascending or
  descending) instead of a scatter of controls.
- "New" and "Continue watching" are computed from one preference snapshot off the UI thread. A
  5,000-video library no longer hashes every URI on the composition thread.
- Folder identity is stable (a folder keeps its hidden/visible state across renames).

### Download-folder access (owner-reported blocker, fixed in 4.1)
- The Download folder is reachable without MediaStore indexing: the app asks for the folder once,
  keeps a persisted grant, and falls back gracefully when the grant is revoked.
- Five distinct causes were found and fixed (see `ROOT_CAUSE_ANALYSIS.md`), each with a regression
  test.

### Playback correctness
- The queue's persisted index is written from the engine, not incremented twice per skip; a restart
  or a service reopen resumes the track that is actually playing.
- Removing the playing item hands playback to the replacement instead of leaving a stopped player.
- Subtitle timing offsets are applied to the rendered cues, not to the media clock.
- Aspect modes: Original Size really sizes the view to the video's intrinsic dp, Fit and Fill use
  the frame layout modes.

### Accessibility and polish (this release candidate)
- The time label describes itself ("Elapsed 0:12 of 3:00. Activate to show remaining") instead of
  announcing a bare clock.
- Choice pills and toggle buttons report `selected`, not only a colour or a state description.
- The now-playing bar's play/pause control has a 48 dp touch target and one informative description
  (it used to overwrite "Pause background audio" with a bare "Pause").
- No boxed state writes on the player's 500 ms ticker or gesture paths.

## Known limitations in 4.1.0

| Item | State |
|---|---|
| **Embedded subtitle rendering** | Detected and switchable (verified on a fixture with an embedded SubRip track). The caption pixels themselves are not asserted by the automated run because Media3 draws cues on a canvas; visual confirmation needs a device. |
| **Picture-in-picture** | Implemented; entering and leaving PiP is device-only verification. |
| **Equalizer** | Applies to the platform audio effect; audibility can only be judged on real hardware with real headphones. |
| **libass / ASS styling** | Built and tested in CI, deliberately **not** packaged in 4.1.0. |
| **Network streams** | HLS, DASH and RTSP sources are compiled in; only progressive HTTP playback is covered by the automated run. |
| **Tablets / Android 16 large screens** | The activity declares portrait; Android 16 ignores fixed orientation on ≥ 600 dp screens. The player sets orientation at runtime. Unverified without a tablet. |

## Upgrade notes

- **In-place upgrade from 3.5.1**: same application id, `versionCode 28 > 26`, so Play treats it as
  an update. Local data (settings, hidden folders, queue, resume positions) is preserved; no
  migration is performed or needed, because 4.1 reads the same session and preference formats and
  keeps a legacy fallback for resume keys.
- **Dev builds** use `com.skplayer.app.debug`, so a development APK installs **beside** the
  published app and can never replace it.
- **Signature**: the release candidate is signed with the **existing 3.5.1 upload key**
  (SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`).
  A sideloaded upload-key build will **not** install over the Play-installed app, because Play
  re-signs with the app signing key; that is expected and documented in the install checklist.

## Verification for this candidate

- Unit tests **335 / 335**, `lintDebug` **0 errors / 0 warnings / 0 issues**.
- `assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`, `bundleRelease` all successful.
- 16 KB ELF alignment verified on every ABI; native allow-list is 4 libraries, libass absent.
- Dependency advisories: 0 (OSV, 16 coordinates). Secret sweep clean. Licence audit clean.
- Emulator instrumentation: 46 manifest-backed screenshots, 0 missing steps, 0 unlisted images.
- 13-layer audit: two consecutive clean rounds on the delivered tree.
- **Not verified here**: anything that needs physical hardware - see
  `DEVICE_ACCEPTANCE_CHECKLIST.md`.

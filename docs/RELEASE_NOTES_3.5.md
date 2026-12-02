# SK PLAYER 3.5 — RELEASE NOTES

## SK Player 3.5 (versionCode 25)

Release date: 2026-12-01 (build date of the verified APK).
Package: `com.skplayer.app` (unchanged). minSdk 26, targetSdk 34.
Upgrade: **blocked** — the debug signature differs from the shipped 3.4 APK
(BUG18), so a clean install is required until the original key is supplied. Once
signed with the 3.4 key, the package name, the preference files and the one-time
migrations are unchanged, so no user data is lost.

## MX-2025 polish build (this revision)

170 unit tests, 0 failures; lint 0/0. Layout and interaction polish only — the
playback engine and the approved gesture/safe-area fixes are untouched.

- **Elapsed / remaining toggle.** Tap the left time to switch the clock, the way
  MX documents it; it stays where you left it for the session.
- **Bigger Play/Pause.** 64dp on phones, 72dp on wider screens, still with one
  and only one play control.
- **Modern track menus.** Audio and subtitle pickers are now bottom sheets with
  48dp rows, a leading icon, the active track in accent + check, and "Load
  subtitle file…" as a footer action.
- **Lighter overlays.** Control buttons are flat translucent fills instead of
  gradients; the top and bottom scrims are lighter while the darkest stop stays
  for legibility.
- **Unchanged:** the gesture work you approved (brightness/volume coalescing, HUD
  isolation) and the settings safe-area fix.

## Device-feedback build (previous revision)

170 unit tests, 0 failures; lint 0/0. Based on real use on a phone — see
`WORK_PROGRESS.md` Session 4 for the reasoning and what is *not* claimed.

**Gestures**

- Brightness and volume no longer push a system call on every pointer move: the
  window-brightness transaction and the audio-stream call happen only when the
  value really changed.
- The brightness/volume overlay repaints on its own, so a gesture no longer
  recomposes the whole player; it also updates only on a visible 1 % step and no
  longer animates a gradient while your finger is down.
- Side rails step aside during a gesture so they never fight the overlay.

**Layout (MX-familiar, original SK branding)**

- **Top:** back · filename · codec chip · audio tracks · subtitles · more options.
- **Left rail:** lock. **Right rail:** aspect ratio · orientation · fullscreen.
- **Bottom:** timeline with current/duration, then previous · rewind · play/pause ·
  forward · next — larger buttons (52/64dp on wider screens) with 48dp minimums.
- One Play/Pause only. Every rail action is also in the More menu, so a very
  short window loses nothing.

**Library**

- Settings sheet no longer runs under the status bar; cards are tighter.
- Header title/subtitle ellipsise instead of pushing the actions.
- Video titles are larger with room for two metadata lines.

## Round 6 — GitHub issues #1–#6 (previous revision)

170 unit tests (was 94), 0 failures; lint 0/0.

- **Large queues restore again (#1).** A folder with more than 500 videos used to
  lose the whole session. The record now stores a bounded window that always
  contains the video you were watching, and an older oversized record is still
  accepted.
- **"Start from the beginning" is respected (#2).** A restored position of 0 no
  longer falls back to an old resume point, and a session restored in the paused
  state stays paused.
- **A restore can no longer delete a newer session (#3).** If you open a video
  while the app is still checking the last session, that newer record survives.
- **Untrusted labels are sanitised (#5).** Display names supplied by other apps
  and track labels supplied by a stream are cleaned before they appear in the
  header or the audio/subtitle dialogs; long labels are truncated at 120
  characters.
- **Checkpoints are cheaper (#6).** Session serialisation moved off the UI thread
  (it runs on a writer thread with latest-write-wins coalescing), so a large
  queue no longer costs ~1,000 Base64 encodes on the main thread every 5 s.

## Release candidate (previous revision)

Fixes from the external review plus a fresh thirteen-layer audit. 134 unit tests
(was 94), 0 failures; lint 0/0.

**Credential protection (R10)**

- Diagnostic URLs now keep only scheme, host, port and path. The whole query
  string and fragment are removed, so no parameter name can be bypassed:
  percent-encoded introducers (`%3F`, `%23`), matrix parameters
  (`;jsessionid=…`), unknown vendor names (`hdnts`, `_sg`) and secret assignments
  inside the path (`/dl/token=…`) are all covered.
- Header values are redacted by shape, so an unknown vendor header
  (`X-Subsonic-Token: …`) is redacted too; bare JWTs and `Basic`/`Bearer`/`Digest`
  values are redacted anywhere in the text.
- Playback URLs are untouched — only diagnostics are sanitised.

**Playback session restoration (R11)**

- The chosen external subtitle, aspect mode, speed, paused/playing state, queue,
  queue index and position all come back after process death.
- The saved instance state now carries a compact 7-field summary instead of the
  whole queue (a 500-item queue no longer risks `TransactionTooLargeException`);
  the queue itself stays in the durable record and the two are merged on restore.
- Deleted files, revoked permission, unavailable storage and corrupted saved
  state produce a clear message and never a broken player.
- A restore that completes late can no longer replace a video you already opened.

**Other fixes found by the same audit**

- Going to the background while already in Picture-in-Picture no longer pauses
  playback.
- Pinch zoom, brightness and volume can no longer receive NaN/Infinite values
  from a zero-sized surface.
- The durable session record is excluded from cloud backup and device transfer,
  and "Clear playback history" now clears it too.
- A failed screenshot publish leaves no orphan MediaStore row; two screenshots in
  the same second no longer collide.
- A failed media-library query is reported as an error with Retry instead of an
  empty library.
- The permission screen is fully English again.

**Signing**

- The debug APK is signed with this build machine's debug key
  (`044a7cd3…90c2`). Debug keys are per machine: install with `adb install -r`
  after uninstalling any earlier build. The release APK remains **unsigned**
  (BUG18).

## Overnight stability build (previous revision)

Additional fixes after a fresh autonomous audit:

- Hidden-folder migration keeps unresolved names and merges stored keys; a
  partial scan can no longer erase hidden state (R01).
- Credential/secret redaction now covers `Authorization`/`Cookie` headers,
  `password=`/`api_key=` text, fragment tokens and scheme-less `user:pass@`;
  links with credentials show a warning (R02).
- Completed videos keep a durable watched record; they never resume into the
  credits (R03).
- The player listener reads the current media identity at event time (R04).
- The transport overflow suspends auto-hide and cannot vanish underneath the
  menu (R05).
- Double-tap validation is two-dimensional (R06).
- The exact local video and position are restored after process death (R07).
- A failed background library refresh shows a Retry snackbar (R08).
- The transport deck is sized from the width actually available (R09).
- Additionally: external-intent Back returns to the library, insecure-banner
  dismissal is per link, folder naming is O(n), history is bounded to 500
  records, pending MediaStore rows are ignored, and content-URI titles resolve
  to the real display name.

## Re-audit build (previous revision)

An independent review of the first 3.5 package found 18 defects. This build fixes
all of them:

- **Transport deck** — one Play/Pause at a time (BUG01); the deck is computed
  from the screen width so it fits 320dp with 48dp targets and an overflow for
  previous/next/PiP/aspect (BUG02, BUG08).
- **Gestures** — releasing a 2x long press no longer toggles the controls
  (BUG03); a double tap needs both taps close together and in the same third of
  the screen before it seeks (BUG04); all-active-gesture auto-hide suspension
  (BUG06).
- **Playback** — locking keeps zoom/pan (BUG05); 5 s resume checkpoints plus
  ON_PAUSE/ON_STOP/dispose saves (BUG09); finished videos restart instead of
  resuming into the credits (BUG11); ±10 s disabled for non-seekable media
  (BUG17).
- **Library** — hidden folders removed from Continue watching and its queue
  (BUG10); hidden-folder migration waits for a successful scan (BUG14); negative
  MediaStore bucket ids no longer merge folders (BUG15); cached-refresh failures
  are reported (BUG16).
- **Privacy** — URL credentials, query tokens, cloud signatures and bearer
  values are redacted everywhere (BUG12); insecure HTTP is flagged for external
  intents too (BUG13).
- **Accessibility** — the seek bar supports `setProgress` and 10 s step actions
  (BUG07).
- **Signing** — the 3.4 and 3.5 debug APKs use different keys; see "Known
  limitations" (BUG18).

## Highlights

### Player

- Horizontal swipe-to-seek now moves a predictable, bounded window (90 s)
  instead of a duration-dependent slice.
- The centre of the screen no longer changes playback speed by accident.
- Brightness gestures start from the real device brightness, even with
  auto-brightness on.
- Subtitles stay readable above the transport deck.
- Screenshots are clean (no controls or overlays) and are saved to
  `Pictures/SK Player Captures`.
- Locked screens no longer exit on Back; the unlock overlay hides itself.
- Explicit orientation control (Auto / Landscape / Portrait); portrait clips
  are no longer forced landscape.
- Sleep timer shows a live countdown and can be cancelled.
- Live streams show `LIVE` and disable seeking.
- Headphones unplugged pauses playback; backgrounding pauses playback unless in
  Picture-in-Picture.
- PiP failures are reported instead of silently ignored.

### Library

- Folders are identified by their stable MediaStore bucket id, so two folders
  with the same name stay separate.
- Hidden folders no longer appear in search; each one can be restored
  individually, or all at once.
- New "Continue watching" row, five sort orders, per-folder actions menu and a
  proper empty-folder state.
- The library follows MediaStore changes automatically and refreshes after
  returning from system settings.
- "Clear playback history" added to settings.

### Network

- One URL validator for pasted links and external intents; unsupported schemes
  are rejected with a specific message.
- Unencrypted HTTP links show a warning before playback.
- Connecting state can be cancelled; live streams are labelled.

### Privacy and security

- Playback history keys are SHA-256 hashes instead of raw URIs; legacy entries
  migrate automatically.
- Player errors no longer expose embedded credentials.
- Resume data and library preferences are excluded from cloud backup and
  device transfer.
- Cleartext traffic is limited to user-supplied links via a documented network
  security configuration.

### Accessibility and UI

- Primary touch targets raised to 48 dp (44 dp minimum), smallest control label
  raised to 9 sp.
- Contrast of selected controls raised from 2.3:1 to 7.6:1; seek bar and
  play/pause publish accessibility progress and state.
- Design tokens for spacing, radii, sizing and elevation.

## Known limitations

- Runtime verification on Android 8–15, media-format playback, PiP, TalkBack
  and performance profiling are **not** covered in this build environment (no
  device or emulator). See docs/FINAL_AUDIT_REPORT.md.
- The release APK in `artifacts/` is **unsigned**: no release keystore exists in
  this project. It cannot be installed as-is.
- **Signing mismatch (BUG18):** the shipped 3.4 debug APK is signed with
  `9f93d779…d3ed`, this 3.5 debug APK with `536bd0ae…9e71`. Installing 3.5 over
  an installed 3.4 build fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Use the
  original 3.4 key (or a user-authorized release key) for an in-place upgrade;
  no key was generated, replaced or overwritten.
- `targetSdk` stays at 34 because compileSdk 34 is the installed platform.
- R8/resource shrinking remains disabled (unchanged from 3.4).

## Artefacts

| File | Size | SHA-256 |
|---|---:|---|
| `artifacts/SK-Player-3.5-debug.apk` | 19,582,087 B | `4edaf69a8f137faf04efc4fddf9b5fc36a17b4c3d76205a0a4c5b6b859732fd0` |
| `artifacts/SK-Player-3.5-release-unsigned.apk` | 13,759,142 B | `b4c1dbbd0e860dbcc767bdbca442f1d1ccf244a177438d08c142cbab54f6a319` |
| `artifacts/SK-Player-3.5-androidTest.apk` | 1,061,289 B | `2c5c127b3ff114b227683c4650f954264071d02ccd866158635f4b628a98cdc1` |

Debug APK is signed with this build machine's Android debug key
(`CN=Android Debug`, SHA-256 `044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2`)
for physical-device testing only. Debug keys are generated per machine, so this
APK does not upgrade any earlier debug install.

## Verification summary

- 134 JVM unit tests, 0 failures; 2 Compose UI tests compiled.
- Lint: 0 errors, 0 warnings.
- `assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`: successful.
- 271 checklist items: 196 PASS, 74 BLOCKED (device-only or signing), 1 N/A.
- 66 of 67 audit findings fixed; 1 documented limitation (BUG18).

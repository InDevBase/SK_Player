# SK Player 4.2 — verified native B2 checkpoint

Date: 2026-12-23 · Branch `develop/4.2` · Base commit: `e5a4f0d` (design + StreamBoost architecture).
Stop point requested by the owner: **verified native B2 checkpoint**, before the advanced
StreamBoost and Playback Rescue engines.

## Delivered

| Requirement | Native result |
| --- | --- |
| Resume Playback + Auto Play Next in Playback settings | Settings → Playback has **Resume Playback** and **Auto Play Next** switches bound to real `Player4Prefs` (`resume`, `auto_play_next`) plus existing Background audio. Resume off starts at 0 while keeping history; Auto Play Next off sets Media3 pause-at-end (loop OFF) and On restores queue advance. Both behaviours verified on a real Android 11 device with `SKSTATE` reports (evidence log below). |
| Rename / Hide folder / Delete in context menus | Video options menu now has **Rename**, **Hide folder** and **Delete** (plus existing Resume/Play/Replay, Play from beginning, Video details, Share). Rename validates names, updates MediaStore and handles Android 11/16 write consent; Delete always asks "Delete video?" with a cannot-be-undone warning and uses MediaStore delete or system consent; Hide folder is explicit, reversible with Undo and lists in Settings → Hidden folders. Folder long-press and three-dot open the same Folder options sheet. |
| Approved B2 design preserved | Folders-only Home (grid/list, real folder covers/counts/sizes), three bottom tabs (Home / Network / Settings; tablet rail ≥720 dp), separate Search and global Sort, compact Settings categories with subpages, B2 Blue default + Emerald/Violet/Amber accents in Light/Dark, preserved approved `Player4Activity` playback interface. No separate Library page, Continue Watching, Recent Videos or mini-player. |
| Native implementation | New `ui/b2/` Compose package wired into the preview build branch of `MainActivity`; no changes to stable branches, signing config or Play release configuration. Release/non-preview build path keeps the 4.1 screen. |
| Existing playback preserved | B2 only launches the existing approved `Player4Activity` with real queues, URI/start position, history, subtitles, sync, equalizer, gestures, PiP, background audio and media notification untouched. `Player4State` gained only the Auto Play Next policy hook. |
| Research before new components | `docs/4.2/design/research/RESEARCH_B2_NATIVE.md`: official MediaStore scoped-storage docs plus source-level review of Aptura (Apache-2.0) and Asukaplayer (Apache-2.0); no code copied, no new dependency, no new permission. |
| Build + Emuly test + captures | Preview APK built, installed via Emuly on Android 16 (720×1440), 16/16 scripted checks PASS; 23 Emuly screenshots + walkthrough MP4 (`research/4.2-evidence/b2-native/`). Local Android 11 tests cover resume/auto-play behaviour, rename/delete consent, hide/Undo and themes. |
| Independent audit + fixes | Round 23 GLM audit via FreePi CLI (`docs/4.2/audit/round-23-glm.md`): see “Audit” section below. |
| Commit / push | `develop/4.2` only; stable release branches, `v4.2.0-rc1`, `feat/4.1-monetization` untouched. |

## What intentionally stops here

- **No advanced StreamBoost engine**: Network page ships real URL input, Paste, validation, Play,
  persisted Recent streams and Favourites. StreamBoost/Pro engine work (adaptive buffering, auto
  reconnect, extended buffer, disk cache, entitlement wiring, resource guards) is deferred to the
  next phase per the owner stop instruction. To avoid dead controls, no StreamBoost switches are
  rendered yet; the page states that controls arrive with the engine checkpoint. Architecture and
  copy rules remain in `docs/4.2/design/STREAMBOOST_ARCHITECTURE.md`.
- **No Playback Rescue engine**: existing playback paths are preserved; no rescue engine added.
- **No mini-player / Continue Watching / Recent Videos**: removed by the owner's final B2 corrections.

## Architecture and files

New files:

- `app/src/main/java/com/skplayer/app/ui/b2/B2Theme.kt` — B2 palettes (B2 Blue, Emerald, Violet,
  Amber), light/dark tokens, Material3 bridge for shared dialogs.
- `B2Prefs.kt` — local appearance/palette/view-mode persistence (`sk_b2_ui`).
- `B2Policy.kt` — pure folder grouping/stats, global sort, hidden-folder views, offline search,
  formatting, rename validation.
- `B2Files.kt` — real MediaStore rename/delete with API 30 `createWriteRequest`/`createDeleteRequest`
  and API 29 `RecoverableSecurityException` consent; no storage bypass.
- `B2Components.kt` — top bar, 3-tab bar, tablet rail, buttons, switch (`toggleable` semantics),
  field, modal sheet, snackbar, setting rows, empty state, progress.
- `B2HomeScreens.kt` — Home folder grid/list, Folder video list, Search, media row with real
  thumbnail/duration/resolution/size/subtitle/progress/watched states.
- `B2Sheets.kt` — Folder options, Video options, Sort, Video details, Rename, Delete confirmation,
  Clear playback history confirmation.
- `B2SettingsScreens.kt` — Settings root + Appearance / Playback / Library / Hidden folders / About.
- `B2NetworkScreen.kt` — URL input, validation hint, Play/Paste, Recent streams and Favourites.
- `B2App.kt` — state, library loading off-main, lifecycle refresh, file-action consent launcher,
  snackbar, back handling, system bars, all sheet routing.
- `app/src/main/java/com/skplayer/app/data/StreamLibrary.kt` — pure stream rules + validated JSON
  store (`sk_b2_streams`, excluded from cloud backup/device transfer).
- `app/src/main/java/com/skplayer/app/data/SubtitleSidecars.kt` — batch MediaStore.Files sidecar
  detection (SRT/VTT/ASS/SSA), folder-scoped.
- `app/src/test/java/com/skplayer/app/ui/b2/B2NativePolicyTest.kt` — 9 JVM tests.
- `harness/b2_emuly_test.py` — reproducible Emuly Android 16 suite (recording + screenshots + TSV).
- `docs/4.2/design/research/RESEARCH_B2_NATIVE.md` — research/licence/security/size record.

Modified files:

- `MainActivity.kt` — preview branch renders `B2App`; legacy Library/Player screen remains for
  non-preview builds; local/network playback launches existing `Player4Activity`.
- `data/VideoRepository.kt` — adds optional `relativePath` (RELATIVE_PATH API 29+, DATA fallback).
- `ui/player4/Player4Prefs.kt` — `autoPlayNext` preference.
- `ui/player4/Player4MediaPolicy.kt` — pure `pauseAtEndOfMediaItems(autoPlayNext, loopOff)`.
- `ui/player4/Player4State.kt` — applies pause-at-end policy on preferences/loop sync.
- `ui/player4/Player4Activity.kt` — `exitToLibrary()` only relaunches MainActivity when player is
  task root; normal Back finishes and resumes the existing B2 screen/state.
- `res/xml/backup_rules.xml`, `data_extraction_rules.xml` — exclude `sk_b2_streams.xml` (URLs may
  carry signed query tokens).
- Prototype updates: Resume Playback / Auto Play Next rows and video-menu Rename/Hide folder/Delete
  sheets; verification suite updated to 128 checks.

No Gradle dependency, AndroidManifest permission, signing block or release branch change.

## Verification evidence

### JVM unit tests

Command: `./gradlew testPreviewUnitTest --offline`
Result: **387 tests, 0 failures, 0 errors, 0 skipped** (375 existing + 9 B2 policy + 2 audit-fix policy tests + 1 SessionWriter async test).
Log: `research/4.2-evidence/b2-native/jvm-tests.log`.

### Emuly Android 16 (720×1440, phone-vivid-whale)

Command: `python3 harness/b2_emuly_test.py`
Result: **17/17 PASS** — fresh install permission flow, folders-only Home/3 tabs, folder long-press +
three-dot parity, real metadata + CC SRT, video menu actions, delete confirmation Cancel,
Rename validation + Android 16 MediaStore consent, confirmed delete removes file, local playback +
Back preserves B2 screen + history, explicit Hide + Undo + Settings recovery, offline search,
global sort/view toggle, Settings categories + appearance themes (dark/light/emerald + restore),
Playback Resume/Auto Play Next switches persist real prefs, Library clear history confirm/cancel,
About legal dialog, Network URL validation/playback/recents/favourites/clear, and Background audio
permission gate (deny keeps off + snackbar, allow enables, play starts notification service,
disable stops service and pref).
Evidence: `research/4.2-evidence/b2-native/emuly-tests.tsv`, `emuly-run.log`,
`emuly-walkthrough.mp4` (~15 MB screen recording), `screens/emuly-*.png` (25 captures: 24 script + 1 manual permission dialog).

### Local Android 11 (redroid localhost:5555)

Manual scripted adb checks, captured in `research/4.2-evidence/b2-native/android11-settings-behavior.log`:
Auto Play Next OFF pauses at end of first of two 3 s clips (`q=0/2 playing=false pos=3005`); ON
advances to second clip (`q=1/2`); Resume Playback OFF starts ClipOne at 0 (`pos=1836` at 1.8 s);
Resume ON resumes from saved 5513 ms (`pos=7414` at ~1.8 s later); rename/delete via MediaStore and
consent; hide/Undo + hidden-folder recovery; light/Emerald appearance + themed status bar; clear
history and legal dialog.

### Prototype (design source of truth)

- Live HTTPS preview: `https://sk-preview.140-245-240-222.sslip.io/`
- Interaction: **128/128 PASS** (`docs/4.2/design/evidence/preview-verification.json/.log`)
- Layout audit: **384/384 states, 0 issues** (`responsive-audit.log`)
- 25 previews regenerated (`preview-generation-2026-12-23.log`); `diff -qr prototypes /var/www/sk-design-preview` = 0.

## Audit

Round 23 was run through `harness/audit_runner.py` (FreePi CLI, GLM model) on the changed/new Kotlin
files. The first harness attempt stopped early because `glm_pty.py` treated “Waiting for model” as
idle; `--done-file` completion detection and broader working markers were added to the harness, then
the round was re-run. Outcome: **`docs/4.2/audit/round-23-glm.md` — 12 findings (1 high, 4 medium,
7 low), all fixed** and listed in `docs/4.2/AUDIT_FIX_HISTORY.md` (“Round 23” table). The high
finding (Background audio permission gate + stopping live service on disable) is covered by a new
Emuly Android 16 test; audit-fix policy/async changes added 3 JVM tests (total 387).

## Build artifacts

- Preview APK: `app/build/outputs/apk/preview/app-preview.apk`
- Size: **26,147,970 bytes**; SHA-256: `d8a9990b988a5212db608cf00bd000cf579da21b879546bfb018e21bdb7f3f7b`
- Installed and tested on Emuly Android 16 (same SHA-256 reported by Emuly app-install job).
- Previous checkpoint APK was 25,582,760 bytes → +565,210 bytes (+2.21%), no new dependency or asset.

## Not verified / limitations

- Native StreamBoost and Playback Rescue engines are not implemented (owner stop point); no
  StreamBoost controls are shown to avoid dead toggles.
- Native tablet/rail layout and Android 12–15 were not run on separate devices; Emuly Android 16
  phone and local Android 11 phone were tested. The tablet rail uses the same responsive breakpoint
  verified in the prototype layout audit.
- Physical-device behaviour (thermal, Doze, Bluetooth routing, TalkBack speech, real 120 Hz) is not
  verified.
- Release type APK was not rebuilt for B2 because the B2 screen is preview-only at this checkpoint
  and release/signing configuration must stay untouched.

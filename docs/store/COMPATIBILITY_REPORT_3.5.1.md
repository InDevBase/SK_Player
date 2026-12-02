# ANDROID COMPATIBILITY MIGRATION REPORT — 3.5 → 3.5.1

## Toolchain change (executed, verified by a clean build)
| Item | Before | After |
|---|---|---|
| Android Gradle Plugin | 8.6.1 | **8.9.2** |
| Gradle | 8.7 | **8.11.1** |
| compileSdk | 34 | **36** |
| targetSdk | 34 | **36** |
| minSdk | 26 | 26 (unchanged) |
| Kotlin / Compose plugin | 2.0.20 | 2.0.20 (unchanged) |
| versionCode / versionName | 25 / 3.5 | **26 / 3.5.1** |

Evidence: `verification/playstore-build.log` — `BUILD SUCCESSFUL`, 170 unit tests 0
failures, lint 0 errors, debug APK + release APK + release AAB produced.

Dependencies were **not** bulk-upgraded: Media3, Compose and AndroidX versions are the
ones the 3.5 baseline was verified against. Only the build toolchain moved, because
`targetSdk 36` is a policy requirement and AGP 8.9+ is required to compile against API 36.

## Android 15 / 16 behaviour changes — review and state

| Change | Impact on SK Player | State |
|---|---|---|
| **Edge-to-edge enforced** (target 35+) | The app already draws behind the system bars and applies `WindowInsets` in its sheets and rails. With edge-to-edge now mandatory, inset handling is the only layout mechanism — it exists in `ui/PlayerScreen.kt`, `ui/LibraryScreen.kt`, `ui/LevelGate.kt`. | **Code-reviewed; device verification REQUIRED** (cannot be proven without a screen) |
| **Deprecated `windowOptOutEdgeToEdgeEnforcement`** | Not used — the app does not opt out. | OK |
| **Orientation / resizability on large screens** (Android 16 ignores fixed orientation on ≥ 600 dp screens) | The manifest declares `screenOrientation="portrait"` for the activity; Android 16 will ignore it on large screens. The player already sets orientation at runtime. | **Documented behaviour change; must be checked on a tablet** |
| **Predictive back / back navigation** | The app handles back through `BackHandler`/activity finish; no manifest opt-out is declared, so predictive back applies. | Code-reviewed; device verification required |
| **Picture-in-picture** | Implemented with `enterPictureInPictureMode` and PiP params in `MainActivity`. Android 15/16 unchanged for non-media-session apps. | Code-reviewed; device verification required |
| **Media permissions** (`READ_MEDIA_VISUAL_USER_SELECTED`) | Partial-access flow is handled and returns the granted subset. | Code-reviewed; device verification required |
| **Scoped storage / external media intents** | Library reads through MediaStore only; no raw file paths; `ACTION_VIEW`/`ACTION_SEND` intake validates the URI scheme. | OK |
| **16 KB page size** | **No native libraries ship** in 3.5.1 (Media3 and Compose are Java/Kotlin only; `libass` is not packaged). Nothing to align, so the requirement is satisfied by construction. `check_elf_alignment` would find no `.so` files. | **N/A — verified by absence** |
| **Native library compatibility** | Same as above: zero bundled `.so` files. | N/A |
| **Playback lifecycle / FGS** | 3.5.1 uses no foreground service; playback runs in the activity. Background audio is a 4.0 feature and is excluded. | OK |
| **Notification permission** | Not requested (no notifications in 3.5.1). | OK |

## Known warnings after the migration
Lint reports **0 errors and 22 warnings** (deprecations such as `MediaStore.Video.Thumbnails.MINI_KIND`).
These are informational; each is a deprecated-but-functional API, not a policy or crash risk.
They are recorded here rather than silently suppressed.

## Not verified (no device/emulator here)
Edge-to-edge rendering on a real screen, tablet behaviour, PiP enter/exit, predictive back
animation, permission denial UX, and every item in `DEVICE_ACCEPTANCE_CHECKLIST.md`.

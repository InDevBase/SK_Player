# GOOGLE PLAY — PERMISSIONS DECLARATION (3.5.1)

Source of truth: the **merged** release manifest produced by the build
(`app/build/intermediates/merged_manifest/release/AndroidManifest.xml`), not this
document. Everything below is justified by code that exists in the repository.

| Permission | Declared in | Why the app needs it | Used by (code) | Removable? |
|---|---|---|---|---|
| `android.permission.INTERNET` | manifest | Core feature: the app plays user-supplied HTTP/HTTPS/HLS/DASH/RTSP stream URLs (Network stream screen). | `StreamLinks.kt`, `ui/NetworkStreamScreen.kt`, Media3 data sources | No — removing it breaks a documented feature |
| `android.permission.ACCESS_NETWORK_STATE` | manifest | Distinguishes "no network" from "bad stream" and avoids pointless retries. No telemetry is collected. | `StreamLinks.kt`, error mapping | No |
| `android.permission.WAKE_LOCK` | manifest | Keeps the CPU awake while a video plays (Media3 `setWakeMode(WAKE_MODE_LOCAL)`), so playback does not stall with the screen off. Released when playback stops/releases. | `playback/Media3Backend.kt` | No |
| `android.permission.READ_MEDIA_VIDEO` | manifest | **Core feature**: the library lists the device's video files (folders, search, continue watching, playback). Requested at runtime, only after the user taps "Allow". | `data/VideoRepository.kt` (MediaStore queries), `ui/LibraryScreen.kt` permission flow | Only if the app switched to the system Photo Picker for *every* file, which cannot support folder browsing or continue-watching across the whole library |
| `android.permission.READ_MEDIA_VISUAL_USER_SELECTED` | manifest | Android 14+ "Select photos and videos" partial access: the user may grant access to a few videos instead of the whole library. The app handles the partial case and shows only what was granted. | `ui/LibraryScreen.kt` (`READ_MEDIA_VISUAL_USER_SELECTED` handling), `data/VideoRepository.kt` | No — removing it turns partial access into a permanently empty library on Android 14+ |
| `android.permission.READ_EXTERNAL_STORAGE` (`maxSdkVersion=32`) | manifest | Legacy read access for Android 8–12L, where `READ_MEDIA_VIDEO` does not exist. Capped at API 32 so it is never requested on 13+. | `data/VideoRepository.kt` | No — without it, libraries are unreadable on Android 8–12L |

## Permissions deliberately **not** requested

| Permission | Decision |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` | **Not requested.** The app browses video files through MediaStore, not arbitrary file paths. No approved core-functionality justification exists, so `READ_MEDIA_VIDEO` + partial access is the correct model. |
| `READ_MEDIA_IMAGES` / `READ_MEDIA_AUDIO` | Not requested — the app does not read images or audio files. |
| `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE*` | Not in 3.5.1. Background audio is a 4.0 experimental feature and is **not** part of this release. |
| `SYSTEM_ALERT_WINDOW`, `QUERY_ALL_PACKAGES`, `ACCESS_MEDIA_LOCATION` | Not requested and not needed. |
| Any analytics/crash SDK permission | None; the app contains no analytics or crash-reporting SDK. |

## Google Play declaration text (Video/media permissions)

> SK Player is a local video player. `READ_MEDIA_VIDEO` (and, on Android 8–12L,
> `READ_EXTERNAL_STORAGE`) is used only to list the video files already on the user's
> device so they can be played, searched and resumed. Files are read on-device only;
> nothing is uploaded, indexed remotely or shared with third parties. On Android 14+
> the app supports the "Select photos and videos" partial-access flow and works with
> whatever the user grants.

## Runtime behaviour when a permission is denied

- Denial keeps the app running: the library shows an empty state with an explanation
  and a "Grant access" action; picking a single file via the system file picker still
  works, and the network-stream screen is unaffected.
- Permanent denial ("Don't ask again") leads to the same empty state plus a link to
  the system settings page for the app.
- No code path assumes a granted permission; every MediaStore query is wrapped and
  degrades to an empty list.

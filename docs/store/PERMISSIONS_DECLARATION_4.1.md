# GOOGLE PLAY — PERMISSIONS DECLARATION (4.1.0)

Delta from the 3.5.1 declaration (`release/3.5.1-playstore:docs/store/PERMISSIONS_DECLARATION.md`).
Source of truth is always the **merged** release manifest produced by the build, not this document.

## What changed in 4.1

4.1 ships the background-playback engine, so the app now declares **three additional permissions**
and requests one of them at runtime. Nothing else changed: no storage scope was widened, no new
data is collected, and no analytics or crash-reporting SDK was added.

| Permission | Type | Why 4.1 needs it | Code |
|---|---|---|---|
| `android.permission.FOREGROUND_SERVICE` | normal | Playback continues when the app is not on screen; the service must be a foreground service to survive. | `service/PlaybackService.kt` |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` | normal | Android 14+ requires the FGS *type* permission that matches `android:foregroundServiceType="mediaPlayback"`. | `service/PlaybackService.kt`, `AndroidManifest.xml` |
| `android.permission.POST_NOTIFICATIONS` | **runtime** (API 33+) | A foreground playback service without a visible notification is an uncontrollable service. The app asks only when the user turns on background audio, explains why, and keeps working (with an in-app warning) if the answer is no. | `service/Notifications.kt`, `ui/PlayerScreen.kt` |

Everything already declared in 3.5.1 stays and keeps its justification:
`INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `READ_MEDIA_VIDEO`,
`READ_MEDIA_VISUAL_USER_SELECTED`, `READ_EXTERNAL_STORAGE` (`maxSdkVersion=32`).

## Play Console declarations this release needs

| Play Console item | Value for 4.1 |
|---|---|
| **Data safety** | Unchanged from 3.5.1: no data collected, no data shared. The media library is read on-device only. |
| **Foreground service** | Declare the `mediaPlayback` type. The app never uses `location`, `camera`, `microphone`, `dataSync` or `connectedDevice` service types. |
| **Permissions declaration form (video/media)** | Unchanged: same storage justification as 3.5.1. |
| **Ads** | No ads, no ad SDK, no `AD_ID` permission. |
| **News/target audience/health** | Unchanged. |

## Permission denial behaviour in 4.1

- **Media access denied**: library shows an empty state with an explanation and a "Grant access"
  action; single-file playback through the system picker still works; the network-stream screen is
  unaffected.
- **Notification permission denied (API 33+)**: background audio can still be started, but the app
  tells the user that its controls will not be visible and offers to open the settings page. This is
  a deliberate, honest limitation rather than a silent failure.
- **Nothing else is requested at runtime.** A 4.1 first launch shows no permission dialog until the
  user asks for something that needs one.

# GOOGLE PLAY LISTING PACKAGE — SK Player 3.5.1

Every claim below maps to a feature that exists in `release/3.5.1-playstore`.

## Identity
| Field | Value |
|---|---|
| App name | **SK Player** |
| Package / application ID | `com.skplayer.app` |
| Version name / code | `3.5.1` / `26` |
| Category | **Video Players & Editors** (primary), no secondary |
| Price | Free — no in-app purchases, no subscriptions, no ads |
| Account required | No |
| Content rating | Everyone / PEGI 3 (see questionnaire guidance) |

## Short description (≤ 80 characters)
`Free, ad-free video player for your device. Fast, private, no account.`  — 70 chars

Alternative: `Play your videos offline with gesture controls. No ads, no tracking.` — 73 chars

## Full description (≤ 4000 characters)
```
SK Player is a free, ad-free video player. It opens the videos already on your phone or
tablet and plays them full screen with the controls where your thumb expects them.

NO ADS. NO ACCOUNT. NO TRACKING.
There is no sign-in, no advertising and no analytics. The app has no server: your videos
and your viewing habits never leave your device.

BUILT FOR ONE-HANDED USE
• Double-tap left or right to skip back or forward 10 seconds
• Swipe up or down on either side to change brightness or volume
• Pinch to zoom, drag to pan
• Tap the time to switch between elapsed and remaining
• Play/pause in the centre, skip buttons at the edges

YOUR LIBRARY, ORGANISED
• Automatic scan of the videos on your device
• Browse by folder, search by name, sort by date, size, name or duration
• Continue watching picks up exactly where you stopped
• History you can clear at any time

PLAYBACK THAT ACTUALLY WORKS
• Hardware decoding with automatic fallback when a codec is not supported
• Container and codec support depends on your device's decoders — the app tells you
  clearly when a file cannot be played instead of failing silently
• Subtitle files you already have (SRT, VTT, ASS/SSA as text) with size, colour and
  position you can adjust
• Audio track selection, playback speed from 0.25× to 2×, A-B repeat, screen lock
• Resume from the last position, orientation lock, picture-in-picture

PRIVACY BY DESIGN
• Asks for video access only when it needs it, and supports Android's "selected videos"
  partial access
• No advertising ID, no crash reporting, no third-party SDKs that phone home
• Your history and settings stay in the app's private storage and are excluded from
  cloud backup

WHAT SK PLAYER DOES NOT DO
• No streaming subscriptions, no recommendations, no social features
• No file management beyond playing video files
• No support for DRM-protected content you have not licensed

SK Player is free and open source. If a video does not play, the reason is almost always
the device's codec support rather than the app; the error screen names the actual cause.
```

## Release notes — "What's new" (≤ 500 characters)
```
3.5.1 — first public release.
• Built for Android 16 (target SDK 36) with verified Android 15 and 16 compatibility.
• Edge-to-edge layout, system bar and inset handling.
• Permission handling for Android 14+ "selected videos" partial access.
• Stability fixes to playback lifecycle, resume and library scanning.
• No ads, no account, no tracking.
```

## Graphic assets
| Asset | Requirement | Status |
|---|---|---|
| App icon 512 × 512 | required | **TODO — must be generated from the existing `UiUx/SK_Player_UI_Icon_Logo_Kit` source, not fabricated** |
| Feature graphic 1024 × 500 | required | **TODO — must be composed from real UI screenshots** |
| Phone screenshots (2–8) | required | **TODO — must be captured from a real device/emulator run of this build; no mock-ups** |
| 7-inch / 10-inch tablet screenshots | optional but recommended | **TODO** |
| Promo video | optional | not planned |

> Fabricated screenshots or a placeholder icon are not acceptable. Capture the real
> library, player, gesture overlay and settings screens from the 3.5.1 build.

## Store settings answers
- **Ads:** No ads of any kind.
- **App access:** All functionality is available without credentials; no login is required, so "All functionality is available without special access" applies.
- **Target audience:** 13+ / general. Not designed for children; no child-directed content, no ads, no data collection.
- **Content rating questionnaire:** category "Utility / Media player"; answer "No" to violence, sexuality, language, controlled substances, gambling, user interaction, location sharing, purchases and user-generated content. Expect Everyone / PEGI 3.
- **Data safety:** see `DATA_SAFETY.md` in this folder.
- **Photo and video permissions declaration:** see `PERMISSIONS_DECLARATION.md`.
- **Government apps / news / health:** no.
- **Financial features:** none.
- **Developer contact (owner must fill):** email `[OWNER EMAIL]`, website `[OWNER URL]`, phone optional.

## Localisation
Source strings are English only. No localised listings are prepared; adding them later
requires real translations, not machine output presented as human translation.

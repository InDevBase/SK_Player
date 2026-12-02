# GOOGLE PLAY LISTING PACKAGE — SK Player 3.5.1

Every claim below maps to a feature that exists in `release/3.5.1-playstore`.

## Identity
| Field | Value |
|---|---|
| App name | **SK Player** |
| Developer name | **KARISHAN SIVAKUMAR** |
| Support email | **sk@vizhi.me** |
| Website | **https://sk.vizhi.me** |
| Privacy policy URL | **https://sk.vizhi.me/privacy** |
| Package / application ID | `com.skplayer.app` |
| Version name / code | `3.5.1` / `26` |
| Category | **Video Players & Editors** (primary), no secondary |
| Price | Free — no in-app purchases, no subscriptions, no ads |
| Account required | No |
| Content rating | Everyone / PEGI 3 (see questionnaire guidance) |

## Short description (≤ 80 characters)
`Free video player for your own files. No account, no sign-in, no tracking.` — 72 chars

Alternative: `Play videos on your device with one-hand gesture controls. Free.` — 69 chars

> Do **not** use "ad-free" / "no ads ever" as a permanent store promise: a future release
> will add advertising plus a one-time "Remove Ads" purchase. Version 3.5.1 genuinely
> ships without ads, so the *release notes* may say "no ads in this version" — the store
> description must not promise it forever.

## Full description (≤ 4000 characters)
```
SK Player plays the videos you already have on your phone or tablet, full screen, with the
controls where your thumb expects them. No account, no sign-in, nothing to configure.

ONE-HANDED CONTROLS
• Double-tap left or right to skip back or forward
• Swipe up or down on either side to change brightness or volume
• Pinch to zoom and drag to pan
• Tap the time to switch between elapsed and remaining
• Play and pause in the centre, skip buttons at the edges
• Lock the controls so a stray tap cannot interrupt playback

YOUR LIBRARY, ORGANISED
• Automatic scan of the videos already on your device
• Browse by folder, search by name, sort by date, size, name or duration
• Continue watching picks up where you stopped
• History you can clear at any time

PLAYBACK
• Hardware decoding with automatic fallback when a codec is not supported
• Playback speed control, resume from the last position, picture-in-picture
• External subtitle files you already have, plus an audio-track picker
• Screen orientation lock, aspect-ratio modes and zoom
• Plays local files and the stream links you paste yourself (HTTP/HTTPS/HLS/DASH/RTSP,
  as far as your device's decoders allow)

HONEST ABOUT LIMITS
• Codec and container support depends on your device's hardware and software decoders.
  When a file cannot be played, the app tells you why instead of failing silently.
• No DRM-protected content you have not licensed.
• No file management, no cloud, no casting, no recommendations.

PRIVACY
• No account and no sign-in
• No analytics and no crash reporting in this version
• No advertising in this version
• Your history and settings stay in the app's private storage and are excluded from
  cloud backup

NEXT VERSIONS
A later update will add optional advertising with a single one-time purchase to remove
it. When that ships, this listing and the in-app privacy policy will say exactly what
changes. This version does not contain advertising or purchases.
```
## Release notes — "What's new" (≤ 500 characters)
```
3.5.1 — first public release.
• Built for Android 16 (target SDK 36).
• Edge-to-edge layout and system-bar inset handling.
• Android 14+ "selected videos" partial access.
• Stability fixes to playback lifecycle, resume and library scanning.
• No account, no analytics, no advertising in this version.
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
- **Ads:** No ads in version 3.5.1 (declaration must be updated to "contains ads" in the release that adds them, together with the AdMob/consent declarations).
- **App access:** All functionality is available without credentials; no login is required, so "All functionality is available without special access" applies.
- **Target audience:** 13+ / general. Not designed for children; no child-directed content, no ads, no data collection.
- **Content rating questionnaire:** category "Utility / Media player"; answer "No" to violence, sexuality, language, controlled substances, gambling, user interaction, location sharing, purchases and user-generated content. Expect Everyone / PEGI 3.
- **Data safety:** see `DATA_SAFETY.md` in this folder.
- **Photo and video permissions declaration:** see `PERMISSIONS_DECLARATION.md`.
- **Government apps / news / health:** no.
- **Financial features:** none.
- **Developer contact:** email `sk@vizhi.me`, website `https://sk.vizhi.me` (both are live/locked).

## Localisation
Source strings are English only. No localised listings are prepared; adding them later
requires real translations, not machine output presented as human translation.

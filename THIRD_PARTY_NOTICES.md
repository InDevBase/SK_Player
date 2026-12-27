# SK PLAYER — THIRD-PARTY NOTICES

This file lists the third-party components in the shipped build and their
licences, as required by their attribution terms. It reflects `app/build.gradle.kts`
at the commit that ships it. The authoritative analysis (obligations, scope
boundaries, rejected candidates) is `docs/LICENSE_COMPATIBILITY.md`.

## Shipped components

| Component | Version | Licence | Obligation |
|---|---|---|---|
| androidx.core:core-ktx | 1.13.1 | Apache-2.0 | include notice |
| androidx.activity:activity-compose | 1.9.2 | Apache-2.0 | include notice |
| androidx.lifecycle:lifecycle-runtime-compose | 2.8.6 | Apache-2.0 | include notice |
| androidx.compose BOM (ui, material3, material-icons-extended, ui-tooling-preview) | 2024.09.03 | Apache-2.0 | include notice |
| androidx.media3 (exoplayer, exoplayer-hls, exoplayer-dash, exoplayer-rtsp, ui, common) | 1.4.1 | Apache-2.0 | include notice |
| androidx.media3:media3-session | 1.4.1 | Apache-2.0 | include notice |
| Kotlin standard library | 2.0.20 | Apache-2.0 | include notice |
| kotlinx-coroutines-android | 1.8.1 | Apache-2.0 | include notice |

## Test-only (not shipped in the APK)

| Component | Version | Licence |
|---|---|---|
| junit:junit | 4.13.2 | EPL-1.0 |
| androidx.test.ext:junit, androidx.compose.ui:ui-test-junit4 | 1.2.1 / 1.6.2 | Apache-2.0 |

## Apache License 2.0

The Apache-2.0 components above are used under the Apache License, Version 2.0
(https://www.apache.org/licenses/LICENSE-2.0). Their copyright notices are
retained in the build's merged manifest/resources as produced by the Android
Gradle Plugin; the licence text is distributed with each artifact.

## Boundaries this project keeps

- **No GPL/AGPL component is shipped.** No libmpv, no VLC, no FFmpeg GPL build.
- **No Media3 extension decoder is packaged** (no `media3-decoder-ffmpeg`,
  no `media3-decoder-av1`), so no additional native licence obligation exists.
- **No copied assets.** No MX Player, VLC, mpv or Just Player icon, string, artwork
  or source file is present; interaction familiarity is not a licence issue,
  assets are.

## Project licence — open decision

The application's own licence has **not** been chosen by the project owner, and
this file does not choose one on their behalf: `docs/LICENSE_COMPATIBILITY.md`
records relicensing as an explicit product decision. No `LICENSE` file is added
until that decision is made, so nothing here can be mistaken for a grant.

### Google Play Billing Library 8.3.0

The 4.2 app uses `com.android.billingclient:billing:8.3.0` from Google LLC for lifetime Premium. See the [Google Play Billing Library terms](https://developer.android.com/google/play/billing/terms). Robolectric is used only in optional host tests.

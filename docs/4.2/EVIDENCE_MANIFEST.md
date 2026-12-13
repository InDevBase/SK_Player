# Evidence manifest — SK Player 4.2 landscape round

Commit for this manifest: `552fefb` on `develop/4.2` (release built from it:
`v4.2.0-preview.1`). Every row was verified after saving; failures are stated, not hidden.

Capture environment for **all** screenshots and videos:

| item | value |
|---|---|
| device | Android 11 arm64 container (redroid 11.0.0-latest), 1080 × 1920 physical, 420 dpi |
| landscape mode | logical `wm size 1920x1080`, rotation 0 (no sensor in the container) |
| portrait mode | native 1080 × 1920 |
| system bars | hidden (immersive) during playback; bands pad by the measured 126 px nav / 63 px status insets |
| media | `demo_multitrack.mkv` — 30 s, 640 × 360, H.264 + 2 AAC tracks (eng/tam) + sidecar SRT `subs/demo_multitrack.srt`; identical file for both players |
| MX reference | MX Player 3.7.1, `com.mxtech.videoplayer.ad`, versionCode 2001003591, runtime inspection only |
| SK build | `artifacts/4.2/sk-player-4.2-playback-demo-debug.apk`, commit `552fefb` |
| tooling | adb, `uiautomator dump`, `dumpsys activity top -a`, `screencap`, `screenrecord`, ffmpeg 6.1.1 |

## 1. Permanent release assets (GitHub prerelease, public URLs)

Release: https://github.com/InDevBase/SK_Player/releases/tag/v4.2.0-preview.1

| file | asset URL | size (B) | SHA-256 | verification |
|---|---|---|---|---|
| `sk-player-4.2-playback-demo-debug.apk` | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.1/sk-player-4.2-playback-demo-debug.apk | 24,587,272 | `c11344d153dedeaff83f623aef51ae8d442f9a35beb3d14983a9a147abae3e09` | downloaded over HTTPS: HTTP 200, size exact, hash identical |
| `mx-landscape-demo.mp4` | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.1/mx-landscape-demo.mp4 | 8,689,224 | `7f76145a2f39c908654f279976ee7ba466d39df4eeab2432b6e855aad435d7c6` | downloaded: HTTP 200, size exact, hash identical, h264 1280×720, 16 s |
| `sk-landscape-demo.mp4` | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.1/sk-landscape-demo.mp4 | 5,774,711 | `557aa989613d38e32c5022a1b51f00d1108d40168ba8fe0be60e396335752bcf` | downloaded: HTTP 200, size exact, hash identical, h264 1280×720, 15.9 s |
| `side-by-side-landscape.mp4` | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.1/side-by-side-landscape.mp4 | 1,521,996 | `ad246a7f477283b78daa3a85caaf76ca3007c5d5e31898b8b3cc7bafdd342003` | downloaded: HTTP 200, size exact, hash identical, h264 960×1080 (MX above, SK below), 16.1 s |

Both demonstrations use the same file and the same 16-second state sequence: chrome up →
overflow drawer → aspect dialog → audio-track dialog → seek → lock → unlock. The MX run was
driven with `input swipe` presses plus `uiautomator` text taps; the SK run used the debug
bridge so the states are exact.

## 2. Reports and PDFs committed to the repository

| file | commit | size (B) | SHA-256 |
|---|---|---|---|
| `docs/4.2/MX_VS_SK_4.2_COMPARISON.pdf` (portrait + landscape, 13 pairs) | `cce30e4` | 8,246,475 | `bf94d516618ed06a90360651ce8c6066e74cba5f130d6a6e26a84d39a265e195` |
| `docs/4.2/MX_VS_SK_LANDSCAPE_4.2.pdf` (landscape only, MX above / SK below) | `9d04d8a` | 10,167,134 | `a8631fae69f5862e27eff664d57932069c8ceca41f5231418d6320b264c0362a` |
| `docs/4.2/MX_VS_SK_LANDSCAPE_REFINEMENT.pdf` (MX / before / after, 13 pages) | `9050ca1` | 15,239,839 | `7def1cdbd43ea768dfa285c4d112a407b21c30b2b6ccc1273213c783de376291` |
| `docs/4.2/mx-vs-sk-landscape-refinement-compact.pdf` (same report, 1500 px JPEG) | `552fefb` | 2,404,198 | `b684c2ccc2ffecc52477964b037eae8d41ead747c19d0177ad4bcccde690bc40` |

Each PDF was parsed after writing: `%PDF` header, page count, embedded image count, and a
trailing `%%EOF`. The refinement PDFs show the `9050ca1` build in their “after” column; the
two refinements added in `552fefb` (subtitle line 723 px, six-row drawer 63–819 px) are in
`research/4.2-evidence/land/sk3/` and in the audit JSON.

## 3. Screenshot evidence (committed)

| folder | commit | contents | count |
|---|---|---|---|
| `research/4.2-evidence/land/mx/` | `9d04d8a` | MX Player landscape states, 1920 × 1080 | 17 PNG |
| `research/4.2-evidence/land/sk/` | `9d04d8a` | SK landscape, earlier build (before) | 15 PNG |
| `research/4.2-evidence/land/sk2/` | `9050ca1` | SK landscape, refinement round | 19 PNG |
| `research/4.2-evidence/land/sk3/` | `552fefb` | SK landscape, current build (subtitle 723, drawer 63–819) | 19 PNG |
| `research/4.2-evidence/apk/` | `552fefb` | SK portrait states, 1080 × 1920 | 44 PNG |
| `research/4.2-evidence/arch/` | `2d6a23c` | MX hierarchy captures (portrait, landscape, dialogs) | 63 PNG |

Each capture folder also holds the uiautomator XML/parsed text, the `dumpsys` dump where
relevant, and a `meta`/manifest entry.

## 4. Specifications, audits and test reports

| artefact | path | commit |
|---|---|---|
| Playback UI spec | `docs/4.2/PLAYBACK_UI_SPEC.md` | `2d6a23c` |
| Playback architecture | `docs/4.2/MX_PLAYBACK_ARCHITECTURE.md`, `docs/4.2/PLAYBACK_ARCHITECTURE_SPEC.md` | `2d6a23c` |
| Gesture spec | `docs/4.2/GESTURE_SPEC.md` | `7700b8d` |
| Media library spec | `docs/4.2/MEDIA_LIBRARY_SPEC.md` | `890f3be` |
| Design system | `docs/4.2/DESIGN_SYSTEM.md` | `9050ca1` |
| Landscape refinement record | `docs/4.2/LANDSCAPE_REFINEMENT.md` | `9050ca1` |
| Remaining differences | `docs/4.2/REMAINING_DIFFERENCES.md` | `9050ca1` |
| Geometry audits | `research/4.2-evidence/apk/audit-portrait.json`, `audit-landscape.json` | `552fefb` |
| Touch test table | `research/4.2-evidence/apk/hit-tests.tsv` | `552fefb` |
| Regression log | `docs/4.2/LANDSCAPE_REFINEMENT_TESTLOG.txt` | `9050ca1` |
| Skill usage | `docs/4.2/SKILL_USAGE_REPORT.md` | `552fefb`+ |
| Design review | `docs/4.2/FINAL_DESIGN_REVIEW.md` | `552fefb`+ |
| Final verification | `docs/4.2/FINAL_VERIFICATION_REPORT.md` | `552fefb`+ |

## 5. Verification status summary

| check | status |
|---|---|
| Release assets exist, download completely, hash matches | **verified** (4 / 4) |
| PDFs parse, expected page and image counts, end with `%%EOF` | **verified** (4 / 4) |
| Touches: 12 / 12 pass, including library re-entry | **verified** |
| Geometry: portrait 29 / 29, landscape 13 / 13 | **verified** |
| Regression suite: 25 suites, 335 tests, 0 failures | **verified** |
| Production code untouched (`git diff develop/4.1 -- app/`) | **verified**, 0 files |
| Physical-device behaviour (sensor rotation, TalkBack, PiP, HDR, Doze) | **not verified** — no hardware |
| Vision-based appearance judgement | **not verified** — `look_at_image` returns HTTP 403 |

---

# Release `v4.2.0-preview.2` (audit corrections)

Commit: `52fd074` on `develop/4.2`. Capture environment unchanged (Android 11 container,
1920 × 1080 logical landscape, 420 dpi, `demo_multitrack.mkv`, software decoder).

| asset | URL | size (B) | SHA-256 | verification |
|---|---|---|---|---|
| debug APK | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/sk-player-4.2-playback-demo-debug.apk | 24,594,590 | `5147730eb35d2537a1fc843a050f388be041cc7d03af9af024d38b106b16b6c8` | downloaded: HTTP 200, size exact, hash identical |
| SK landscape demo | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/sk-landscape-demo.mp4 | 4,203,784 | `19ed15fab04f815af768dc090b8c0ddf86b26ba6d4fece53434c703a91dd079e` | downloaded: HTTP 200, size exact, hash identical |
| MX vs SK comparison | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/mx-vs-sk-comparison.mp4 | 1,420,526 | `b2a40727a82de1d5233114b3340f51e724bb06bf70a627a0b2ad90c1cbc6ddc7` | downloaded: HTTP 200, size exact, hash identical, 960×1080 stacked |
| before/after screenshots | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/before-after-screenshots.zip | 10,425,681 | `fabae56660eec83e2631b0ad4299021fa09b8338add786780942e6513fb6f8b2` | downloaded: HTTP 200, size exact, hash identical; 38 PNG + README |
| comparison PDF | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/MX_VS_SK_LANDSCAPE_FINAL.pdf | 15,246,502 | `74afd56b18ce7d5bb3e3393a3ce9282007f1428c1bc21fba67de7115ba9b0c39` | downloaded: HTTP 200, hash identical; 13 pages, 39 images, `%%EOF` |
| skill usage report | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/SKILL_USAGE_REPORT.md | 8,254 | `9cc213f9b916c03a1e2b526e110023ba85e7d337b6c84677d04480b68b1fb377` | downloaded: HTTP 200, hash identical |
| performance report | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/PERFORMANCE_REPORT.md | 3,532 | `2af5fd16d5f19cf39492ccbc2a0c61de2e2e9d8f6915c2b1916e63c55c999838` | downloaded: HTTP 200, hash identical |
| final verification report | https://github.com/InDevBase/SK_Player/releases/download/v4.2.0-preview.2/FINAL_VERIFICATION_REPORT.md | 4,781 | `502bc51babdef17bfb96d96c84af97ae1c7f7934eb7045a99bd2d34f9aa948a0` | downloaded: HTTP 200, hash identical |

Repository evidence for this release: `research/4.2-evidence/land/sk4/` (19 landscape states),
`research/4.2-evidence/apk/` (44 portrait states), `research/4.2-evidence/apk/audit-landscape.json`
(14/14), `audit-portrait.json` (29/29), `hit-tests.tsv` (12/12),
`playerdemo/build/test-results/` (13 JVM tests).

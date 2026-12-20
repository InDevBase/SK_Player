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

## preview.3 — feature round (commit `1657a00`)

Release: https://github.com/InDevBase/SK_Player/releases/tag/v4.2.0-preview.3
All assets re-downloaded after upload; sizes and hashes below are from the download, not the build.

| asset | bytes | SHA-256 (first 16) | note |
|---|---|---|---|
| `sk-player-4.2-feature-preview3.apk` | 26,996,622 | `fe68ad16eaed7796` | debug APK, `com.skplayer.demo42`, installable |
| `sk-landscape-walkthrough.mp4` | 7,242,226 | `c848a8711f803c59` | 24 s: chrome → drawer → Sound Boost → equalizer → subtitle style → video info → PiP |
| `pip-demo.mp4` | 2,300,385 | `20e219cd64048ecb` | PiP entry, pause/play action, return to fullscreen |
| `mx-vs-sk-comparison.mp4` | 1,420,526 | `b2a40727a82de1d5` | unchanged from preview.2: chrome geometry did not change in this round |
| `feature-menus-screenshots.zip` | 3,142,490 | `de1e22e6e27873dd` | 10 screenshots + 4 evidence notes (`F01`…`F10`) |
| `test-logs.zip` | 1,934 | `8f7bcae6de6625ab` | prototype XML, hit-test TSV, gate summary |
| `MX_VS_SK_LANDSCAPE_FINAL.pdf` | 15,246,502 | `74afd56b18ce7d5b` | unchanged from preview.2 (same chrome geometry) |
| `COMPLETE_FEATURE_INVENTORY.md` | 8,649 | `2b7593fa22e8c5ca` | 52 feature rows with status |
| `FEATURE_PARITY_MATRIX_V2.md` | 4,838 | `f3dc8a36e631ceb1` | F/P/M/U/H counts + ranked gaps |
| `FINAL_VERIFICATION_REPORT.md` | 5,225 | `9d29b911a6cd6997` | gates, open items, hardware blockers |
| `GLM_AUDIT_FINDINGS.md` | 5,956 | `6ca249e991cb9b7d` | reviewer availability stated honestly + G-01…G-10 |
| `AUDIT_FIX_HISTORY.md` | 2,688 | `9ef3c091a6275ef3` | defect → root cause → fix → verification |
| `DEEPSEEK_DEVELOPMENT_REPORT.md` | 3,350 | `21cbefadd30d0e35` | dev model report |
| `PERFORMANCE_REPORT.md` | 5,367 | `1a15776d5e678a1f` | PiP/boost measurements with method caveats |
| `SKILL_USAGE_REPORT.md` | 10,485 | `b3f96655c54d0099` | round 3: skill → change, and why others were not used |

Verification method: `gh release download v4.2.0-preview.3` into an empty directory, then
`sha256sum *`. The APK hash equals the local build hash
(`fe68ad16eaed77963e915951dee03af8718c0ad9279b4b08838ccc1b476b38e0`).

---

# Evidence manifest — integrated round (preview.4)

Commit for this manifest: `9794bdb` on `develop/4.2` (release `v4.2.0-preview.4`).
Build: `app-preview.apk`, application id `com.skplayer.app.preview`.

## Release assets and their SHA-256

| file | size (B) | SHA-256 |
|---|---|---|
| `sk-player-4.2-preview.4.apk` | 25,794,480 | `ff9634831373e164ada81dea3cd86ad93664068ab87161c8ba55f4f4216f4513` |
| `sk-4.2-integrated-walkthrough.mp4` | 3,579,110 | `649319aaee9cc277c02a67ffb2baf0ed66bf53d9f21fe4142b86e176f035e523` |
| `mx-vs-sk-integrated-4.2.pdf` | 14,433,041 | `673f95cc345e1e71ee5a0670a5008a6549a6936edcb55deb60b6f107fc72903d` |
| `sk-4.2-preview.4-screenshots.zip` (17 PNGs, P01–P17) | 4,985,038 | `fd4162c1bcb715bde2ffd69042709dc33380821235d3d13478462b0349671919` |
| `round-4-glm.md`, `round-5-glm.md`, `round-6-glm.md`, `round-7-glm.md`, `round-8-glm.md`, `round-9-glm.md` | — | shipped as the audit reports themselves |

Every uploaded asset is re-downloaded and hashed again after publishing; the verification result
is recorded in the release notes body and in this file's last section.

## What each piece shows

| artefact | content | how it was produced |
|---|---|---|
| APK | integrated player on the production engine, isolated id | `./gradlew :app:assemblePreview` with `-Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2` |
| walkthrough video | landscape: chrome, drawer (root + audio), Sound Boost, equalizer, subtitle style, video info, settings, volume/brightness HUDs, lock, PiP round trip | `harness/p4_walkthrough.sh` on the installed APK (adb `screenrecord`) |
| comparison PDF | MX 3.7.1 / preview.3 prototype / integrated preview.4 stacked per state | `harness/make_integration_pdf.py` |
| screenshots P01–P17 | portrait chrome, toolbar actions, drawer, dialogs, PiP, HUDs, library return | `harness/p4_capture.sh` with named-node taps |
| audit reports | five independent rounds (4,5,6,7,8,9) with findings and verification requirements | `harness/audit_runner.py` + `harness/glm_pty.py` |

## Capture environment (all artefacts)

| item | value |
|---|---|
| device | Android 11 arm64 container (redroid), 1080×1920, 420 dpi |
| landscape | logical `wm size 1920x1080` (no sensor in the container) |
| media | `demo42/demo_multitrack.mkv` (30 s), `demo_16x9.mp4` (45 s), `demo_4x3.mp4` |
| tooling | adb, uiautomator dump, dumpsys, screencap, screenrecord, ffmpeg |

## Limits stated with the evidence

No physical device: rotation is a size override, and thermal/Doze/HDR/Bluetooth/TalkBack/
double-tap/notification behaviour is **blocked**, not passed. Screenshots are measured states
(bounds + pixel checks), not visually judged images.

## Release verification (after upload)

Release: https://github.com/InDevBase/SK_Player/releases/tag/v4.2.0-preview.4

| asset | HTTP | size (B) | SHA-256 after download | matches build |
|---|---|---|---|---|
| `sk-player-4.2-preview.4.apk` | 200 | 25,794,480 | `ff9634831373e164ada81dea3cd86ad93664068ab87161c8ba55f4f4216f4513` | yes |
| `sk-4.2-integrated-walkthrough.mp4` | 200 | 3,579,110 | `649319aaee9cc277c02a67ffb2baf0ed66bf53d9f21fe4142b86e176f035e523` | yes |
| `mx-vs-sk-integrated-4.2.pdf` | 200 | 14,433,041 | `673f95cc345e1e71ee5a0670a5008a6549a6936edcb55deb60b6f107fc72903d` | yes |
| `sk-4.2-preview.4-screenshots.zip` | 200 | 4,985,038 | `fd4162c1bcb715bde2ffd69042709dc33380821235d3d13478462b0349671919` | yes |
| `sk-4.2-audit-reports.zip` | 200 | 87,100 | `30e22f775654fb441f6b7eaf1031960106d99747bbcf91dfff9c36ad3a28a0a5` | yes |

---

# preview.5 — release assets

Release: https://github.com/InDevBase/SK_Player/releases/tag/v4.2.0-preview.5
Tag `v4.2.0-preview.5` → commit `7bcb9ea` on `develop/4.2`.

| asset | bytes | sha256 |
|---|---|---|
| `sk-player-4.2-preview.5.apk` | 25,824,063 | `7c46d2998d23f04bbeab2b97e30fe6193394ae809d4449c77bd27c78adcb5a52` |
| `sk-4.2-preview5-walkthrough.mp4` | 2,325,763 | `58aa22aac2f1221644849ea09e2ae0b3b2e92a01bc28396004bf684b68d5a8d9` |
| `sk-4.2-preview.5-screenshots.zip` (28 PNGs) | 6,775,246 | `9b3db6b3213d56ddfb2081a5201e7b992e209fdf70a545ccc86442a23d9f4cde` |
| `sk-4.2-audit-reports.zip` (22 documents) | 162,257 | `952f984c18774948aac782ac704a2c0fd66bf5d1e0b7877f78fc1fe1536f24d7` |

## Post-upload verification (re-downloaded from the public URL)

| asset | HTTP | size matches | sha256 matches | extra |
|---|---|---|---|---|
| APK | 200 | yes | yes | `adb install` of the downloaded file: **Success** |
| walkthrough | 200 | yes | yes | 36.1 s, 1280×720 |
| screenshots | 200 | yes | yes | 17 player + 11 real-media PNGs |
| audit reports | 200 | yes | yes | rounds 1, 4–18 + matrix/history |

## Round-18 audit statement

`docs/4.2/audit/round-18-glm.md`, model header `Particle-1 (Particle AI), free-pi coding agent`:
**0 critical, 0 high**, 6 medium, 2 low. The loop's stop rule (a round with no critical and no
high) is therefore met for preview.5. Rounds 11–18 produced 2 critical and 9 high findings; all of
them were fixed and re-checked, with the fixes listed in `AUDIT_FIX_HISTORY.md`.

---

# RC1 — release assets (preview.6 / release candidate 1)

Release: https://github.com/InDevBase/SK_Player/releases/tag/v4.2.0-rc1
Tag `v4.2.0-rc1` → commit `00735de` on `develop/4.2` (code commit `6318248` + verification docs).
Generated from the preview variant; package `com.skplayer.app.preview`, versionName
`4.1.0-preview`, versionCode 28. **Pre-release / GitHub only — not on Google Play.**

| asset | bytes | sha256 |
|---|---|---|
| `sk-player-4.2-rc.1.apk` | 25,837,396 | `00b9bcbf14425829ca95ed0cbdcff341b8ac8c65cc6abbecf867650abc1e3103` |
| `sk-4.2-rc1-walkthrough.mp4` (75.1 s) | 6,093,310 | `fb3e58cb57903c0fa11c2acca32e2822a50b4ac67fb1dfab80d69b77751db90a` |
| `sk-4.2-rc1-picker-demo.mp4` (34.9 s) | 2,818,302 | `64df0cd3c0d70b8dc39e552d7ff7e9022130aadd916d29e26137f617c9e597de` |
| `sk-4.2-rc1-screenshots.zip` (67 PNG: 39 preview.6 + 17 recaptured preview.4 + 11 real-media) | 13,781,877 | `35fa0172769bf85ac8683c9ea15dd2aa76edf444cd940d937ec3e2bf65bb1547` |
| `mx-vs-sk-integrated-4.2.pdf` (14 states, MX vs prototype vs integrated) | 14,433,041 | `856ce899f20cdd03c34ecdc0900bda53fd2625f873d04ebc6e0a7b564f16cc49` |
| `sk-4.2-rc1-audit-reports.zip` (docs + audit reports/logs) | 248,427 | `ddf48f0e00079de70cef580917a3e6986d2e327bac5bac00e3a714e06b67ab33` |
| `sk-4.2-rc1-test-evidence.zip` (TSVs, logs, crash scan, unit-test XML) | 41,733 | `55906694ccd1131bdd577e296a20d535c6f50b77d46c0796982573df3a86b1df` |
| `SHA256SUMS.txt` | 771 | (lists the hashes above) |

## Post-upload verification (re-downloaded from the public URL)

| asset | HTTP | size matches | sha256 matches | extra |
|---|---|---|---|---|
| APK | 200 | yes (25,837,396) | yes | `adb install -r` of the downloaded file: **Success**; versionName `4.1.0-preview`, versionCode 28 |
| walkthrough | 200 | yes (6,093,310) | yes | 75.1 s, 1280×720 H.264, re-recorded on the final build |
| picker demo | 200 | yes (2,818,302) | yes | 34.9 s, real DocumentsUI selection → 4.2 player |
| screenshots | 200 | yes (13,781,877) | yes | 67 PNGs, no duplicate hashes |
| comparison PDF | 200 | yes (14,433,041) | yes | 14 states |
| audit reports | 200 | yes (248,427) | yes | all round reports + 19/20 fixes + E6 findings + round 22 capacity note |
| test evidence | 200 | yes (41,733) | yes | TSVs/logs including 65-min and final 30-min runs, 300-file stress, lifecycle stress, unit-test XML |
| SHA256SUMS.txt | 200 | yes (771) | n/a | `sha256sum -c` of the downloaded hashes: all OK |

## Known limitations recorded at RC1

* GLM audit round 22 on the final code could not run (model capacity unavailable; two attempts
  recorded in `audit/round-22-pty.log` and `state.json`); rounds 19/20 findings were fixed and an
  independent emulator pass found/fixed E6-01..E6-07 (including the critical dialog crash).
* No physical device / no Android 12+ device — see `FEATURE_MATRIX_RC1.md` for NOT VERIFIED items.
* Large-library scroll jank (61.36 % on the software container) is a recorded follow-up.

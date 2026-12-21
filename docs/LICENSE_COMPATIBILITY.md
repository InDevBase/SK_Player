# SK PLAYER — LICENSE COMPATIBILITY

Scope: the licences of everything in the 3.5 build and every candidate for
4.0. Goal: no reciprocal obligation may be introduced into the shipped
application without an explicit, recorded decision.

## 1. Current shipping set (3.5.2)

| Component | Version | Licence | Obligation |
|---|---|---|---|
| androidx.core:core-ktx | 1.20.0 | Apache-2.0 | attribution/NOTICE |
| androidx.activity:activity-compose | 1.13.1 | Apache-2.0 | attribution |
| androidx.lifecycle:lifecycle-runtime-compose | 2.11.1 | Apache-2.0 | attribution |
| androidx.compose (BOM 2026.12.00: ui, material3, material-icons-extended, ui-tooling-preview) | 1.13.1 / 1.5.0 / 1.7.8 | Apache-2.0 | attribution |
| androidx.media3 (exoplayer, hls, dash, rtsp, ui, common) | 1.11.2 | Apache-2.0 | attribution |
| kotlin-stdlib | 2.2.20 | Apache-2.0 | attribution |
| kotlinx-coroutines-android | 1.11.0 | Apache-2.0 | attribution |
| junit:junit (test only) | 4.13.2 | EPL-1.0 | test scope only, not shipped |
| androidx.test ext:junit / runner (androidTest only) | 1.3.0 / 1.7.0 | Apache-2.0 | test scope only |
| compose ui-test (androidTest only, BOM 2026.12.00) | 1.13.1 | Apache-2.0 | test scope only |

Result: the application APK contains **Apache-2.0 code only** (plus platform
APIs). No copyleft or reciprocal licence is present in the shipped artefact.
The 3.5.2 dependency modernisation only changed versions of Apache-2.0
components already in the shipping set; it added no new runtime dependency.

## 2. Candidate licences

| Candidate | Licence | Compatible with Apache-2.0 distribution? | Obligation if adopted |
|---|---|---|---|
| Media3 | Apache-2.0 | yes | NOTICE/attribution |
| Just Player | Unlicense | yes | none (public-domain dedication) |
| libass | ISC | yes | keep copyright notice |
| FreeType | FTL or GPLv2+ (choose FTL) | yes (FTL) | FTL notice; GPL option rejected |
| HarfBuzz | MIT (old) / "Old MIT" | yes | notice |
| FriBidi | LGPL-2.1-or-later | yes **only** with dynamic linking or relinkable objects | LGPL compliance work |
| libmpv (LGPL build) | LGPL-2.1+ | yes with dynamic linking | LGPL compliance work, source offer |
| libmpv (GPL build) | GPLv2+ | **no — would make SK Player GPL** | full source disclosure |
| VLC Android app | GPL-2.0 | **no** | full source disclosure |
| libVLC core AAR | LGPL-2.1+ | yes with dynamic linking | LGPL compliance work |
| FFmpeg (LGPL build) | LGPL-2.1+ | yes with dynamic linking or relinkable objects | LGPL compliance work |
| FFmpeg (GPL build, e.g. x264) | GPLv2+ | **no** | full source disclosure |
| FFmpegKit | LGPL-3.0 (retired) | yes in principle | rejected: unmaintained |

## 3. Rules for SK Player

1. The core application stays **Apache-2.0-only**.
2. Any LGPL native component (libmpv-LGPL, libVLC, FFmpeg-LGPL, FriBidi) must be
   shipped as a **dynamically linked shared library** inside the APK with the
   licence text, the exact version, and a written offer/pointer to the
   corresponding source, so users can relink.
3. **No GPL/AGPL component** may enter the shipped APK unless the whole
   application relicensing is explicitly approved by the user. This is a product
   decision, not a build flag.
4. Subtitle *rendering* may use libass (ISC) without touching the rule above.
5. Every new dependency PR must add a row to §1 with version, licence and
   obligation, and a `NOTICE` update.
6. Branding: no MX Player, VLC, mpv, Just Player names, icons or artwork are
   copied. Interaction familiarity is not a licence issue; assets are.

## 4. Native build checklist for LGPL components (if ever adopted)

- [ ] Build recipe pinned in-repo (NDK version, CMake flags, submodule SHAs).
- [ ] `--disable-gpl` / `--enable-lgpl` equivalents verified in the build log.
- [ ] `.so` files for `arm64-v8a` (mandatory), `armeabi-v7a`, `x86_64` (emulator).
- [ ] 16 KB page size alignment for Android 15+ (`-Wl,-z,max-page-size=16384`).
- [ ] Licence files + source URL/version embedded in the APK assets.
- [ ] SBOM entry added; CVE scan scheduled.
- [ ] Written offer to provide source retained with release records.

## 5. Current compliance status

- 3.5: compliant. Apache-2.0 attribution is present via the dependency licences;
  the release checklist in `docs/FINAL_AUDIT_REPORT.md` records this.
- 4.0: **no new licence obligations are approved yet.** The libass (ISC) plan is
  compatible; the mpv/VLC evaluations remain blocked on the device-evidence gate
  and, for GPL builds, on user authorisation.

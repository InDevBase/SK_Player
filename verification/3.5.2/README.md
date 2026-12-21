# SK Player 3.5.2 verification evidence

Baseline: `release/3.5.1-playstore` (`b9f21a2`, app sources identical to tag `v3.5.1-signed-rc`).
Release branch/worktree: `release/3.5.2-maintenance` / `/home/ubuntu/SK-3.5.2`.

Contents:

- `DEVICE_AUDIT_REPORT.md` — full playback audit on Android 11 and Android 16 (baseline defects + final signed R8 build regression).
- `device-audit-android11.json`, `device-audit-android16.json` — raw per-case results from the final signed build.
- `recheck-android11.json`, `recheck-android16-completed.json` — deterministic rechecks of the four timing-sensitive raw-run assertions (all pass).
- `upgrade-results.json`, `upgrade-check.log` — in-place 3.5.1 (26) → 3.5.2 (27) upgrade on both devices.
- `instrumentation.log` — `NetworkStreamScreenTest` on both devices (2/2 each).
- `build-debug-regression.log` — clean unit tests + lint + debug + androidTest build.
- `build-debug-final-source.log` — final-source unit tests + lint + debug + androidTest rerun (176/176, 0 lint errors).
- `build-release-r8.log` — signed R8 release APK + AAB build.
- `media-fixtures.sha256.txt` — locally generated real media fixtures (ffmpeg 6.1.1), not downloaded media.
- `evidence/before/` — screenshots from the 3.5.1 release APK reproducers.
- `evidence/after/` — screenshots from the final 3.5.2 signed build (Android 11 + Android 16).

The signed artifacts and checksums are in `artifacts/3.5.2/`. Nothing was uploaded to Google Play.

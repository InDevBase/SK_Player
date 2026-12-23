# B2 native implementation — open-source and platform research

Date: 2026-12-23 · Branch `develop/4.2` · Scope: native B2 checkpoint only (no StreamBoost engine yet).

## Method and limits

Research was done before writing the B2 Compose screens and MediaStore actions. Platform behaviour
was checked against the official Android developer documentation; open-source Android players were
compared by reading their repository metadata, licence files and the real source files relevant to
folder identity, MediaStore rename/delete and folder routing. No third-party source code was copied
into SK Player, so no new attribution entry is required. README feature lists were treated as claims,
not evidence: every candidate below was inspected at source level for the pattern actually reused.
The GitHub API and raw files were read on 2026-12-23; commit SHAs were not pinned because nothing is
vendored.

## Official platform references

| Source | What was verified | Decision |
| --- | --- | --- |
| Android Developers — *Access media files from shared storage* (developer.android.google.cn/training/data-storage/shared/media) | MediaStore is the supported way to read and modify shared video rows; scoped storage applies from Android 10. | Keep the existing `VideoRepository` MediaStore scan and add only `RELATIVE_PATH` for subtitle sidecar matching. |
| Android Developers — `MediaStore` API reference (`createWriteRequest`, `createDeleteRequest`, API 30+) and `RecoverableSecurityException` (API 29) | A non-owner file write/delete must ask the user through a system consent `PendingIntent`; `startIntentSenderForResult` delivers `RESULT_OK`; API 26–28 cannot silently change another app's media. | Implemented in `ui/b2/B2Files.kt`: direct update/delete first, then API 30 `createWriteRequest` / `createDeleteRequest`, API 29 `RecoverableSecurityException`, otherwise a clear failure message. No `MANAGE_EXTERNAL_STORAGE`, no `requestLegacyExternalStorage`, no SAF bypass. |
| Android Developers — scoped-storage best practices (developer.android.com/training/data-storage/use-cases) | Media mutation should use `ContentResolver` and system confirmation rather than raw file paths. | All B2 rename/delete/share actions use `ContentResolver` / `content://` URIs; share grants only read permission for the one item. |

## Open-source candidates inspected

### TejuBoricha/Aptura — Apache-2.0

- Verified: GitHub API reports `license.spdx_id = Apache-2.0`; default branch `main`, last push 2026-12-18; 388 Kotlin files.
- Real files read:
  - `app/src/main/java/org/aptura/player/core/media/MediaDeleter.kt` — a sealed `DeleteOutcome`
    (`Deleted` / `NeedsConsent(intentSender)` / `Failed`), direct MediaStore delete first, API 30
    `createDeleteRequest`, API 29 `RecoverableSecurityException`, explicit failure for API 26–28.
  - `app/src/main/java/org/aptura/player/data/scanner/MediaFolderKey.kt` — stable folder identity from
    `VOLUME_NAME` + `RELATIVE_PATH` on Android 10+, file path fallback below, bucket name last;
    explains the same-name folder collision problem.
- Security and size: Apache-2.0, no code copied; the project brings Room/FFmpeg-related surface that
  SK Player does not need. Its delete-consent state machine validated our `B2FileResult` shape and
  confirmed that a silent `rows == 0` must be followed by consent rather than a fake success.
- Decision: reuse the consent pattern (re-implemented in Kotlin against our existing policy) and do
  **not** add any Aptura dependency. SK Player already had a stronger folder identity for its model
  (`FolderIdentity` uses MediaStore `BUCKET_ID` with name fallback), so that stays unchanged.

### qianmokano/Asukaplayer — Apache-2.0

- Verified: GitHub API reports `license.spdx_id = Apache-2.0`; default branch `main`, last push
  2026-10-24; 263 Kotlin files; `LICENSE` contains the full Apache License 2.0 text.
- Real file read: `app/src/main/java/com/asuka/player/app/LibraryRoutes.kt` — folder routes carry a
  numeric folder id (`folder/{folderId}`), with home/settings as separate top-level routes.
- Security and size: Apache-2.0; its README describes Room, DataStore, paging and an indexed library.
  Those would add several dependencies and a second source of truth next to SK Player's existing
  `VideoRepository`, `PlaybackHistory` and SharedPreferences stores.
- Decision: keep the existing SK Player stores and a lightweight in-memory folder key (`FolderIdentity`)
  instead of introducing Room/DataStore/Navigation Compose. No dependency or source copied.

### nijatva/nijatva-video-player — Apache-2.0 (README survey only)

- Search result reported Apache-2.0; 1 Kotlin file set, Compose + Media3 folder library with rename
  and delete in the library UI. It was not used as a code source; the closer source-level comparison
  was Aptura and Asukaplayer. Recorded here for completeness, not as an implementation basis.

## Security review of the new B2 code

- **No new permissions**: `AndroidManifest.xml` and `app/build.gradle.kts` are unchanged in this
  checkpoint. Media actions rely on existing MediaStore permissions and system consent.
- **No storage bypass**: rename/delete never call raw `File` APIs on MediaStore paths; the system
  dialog is mandatory when the app is not the owner (verified on Android 11 and Android 16).
- **Clipboard**: read only when the user taps Paste (`readClipboardLink`), no background polling.
- **Network URLs**: validated through the existing `StreamLinks.validate` (http/https/rtsp only);
  persisted titles/hosts are sanitised with `UriSafety`, never showing query tokens in rows or
  snackbars. Raw URLs are required locally to replay recents/favourites, so `sk_b2_streams.xml` is
  excluded from Android cloud backup and device-to-device transfer in `backup_rules.xml` and
  `data_extraction_rules.xml`.
- **Share**: `ACTION_SEND` carries one `content://` URI with `FLAG_GRANT_READ_URI_PERMISSION`; no
  broad URI grant.
- **Subtitle sidecars**: read-only MediaStore.Files query with a fixed projection and extension
  filter; provider failure degrades to an empty index.
- **Hidden folders**: existing key-based store; hiding is explicit and reversible, no file is moved,
  encrypted or deleted.

## APK size impact

No Gradle dependency or asset was added. The preview debug APK grew from **25,582,760 bytes**
(previous checkpoint, `app-preview.apk`) to **26,147,970 bytes** at the final verified Emuly
install (`+565,210 bytes`, `+2.21%`), all from the new Kotlin/Compose B2 screens, policy objects and
tests compiled into the preview build; the release build type does not route to B2 yet. Exact final
size and SHA-256 are recorded in `docs/4.2/NATIVE_B2_CHECKPOINT.md`.

## Rejected options

- Adding Room / DataStore / Navigation Compose / Coil: unnecessary for this checkpoint; existing
  repository, preferences and `VideoThumbnail` already work, and new dependencies would increase
  APK size and duplicate existing stores.
- Using `DocumentsContract` / SAF for all library edits: would complicate MediaStore identity and
  permission handling; direct MediaStore + system consent covers the supported API range.
- Copying Aptura's `MediaDeleter` or `MediaFolderKey` code: unnecessary; our own pure policy and
  `B2Files` are smaller, tested and integrate with `Player4MediaPolicy` and `FolderIdentity`.

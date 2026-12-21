# SK PLAYER 3.5 — SECURITY AUDIT

Scope: manifest exposure, storage permissions, content URIs, playback-history
privacy, network configuration, error/log hygiene, build artefacts and
dependencies. All findings re-checked against the final sources.

## 1. Findings

| ID | Sev | Finding | Resolution | Status |
|---|---|---|---|---|
| S-01 | High | Playback history stored the raw URI as the preference key (`pos_<uri>`), leaking host names, query strings and inline `user:password@` credentials to anyone reading the prefs file | `HistoryKeys` stores `h_<sha256[0..31]>`; `PlaybackHistory` migrates legacy keys and deletes them on first read | FIXED |
| S-02 | Medium | Player error text was shown verbatim, including URIs with credentials | `UriSafety.sanitize` strips `user:password@`; network errors show a generic message plus a sanitised detail line | FIXED |
| S-03 | Medium | `android:usesCleartextTraffic="true"` at application level with no justification | Replaced by `network_security_config.xml` (system CAs only, documented rationale) and a per-link HTTP warning in the UI | FIXED |
| S-04 | Medium | Resume/history data would be included in cloud backup | `backup_rules.xml` and `data_extraction_rules.xml` exclude `sk_positions` and `skplayer_library` from cloud backup and device transfer | FIXED |
| S-05 | High | External `ACTION_VIEW` intents were accepted with only MIME/scheme heuristics | `StreamLinks.acceptsExternal` validates scheme, MIME and URL structure for every entry point; unit tested | FIXED |
| S-06 | Low | Unsupported schemes (`ftp`, `magnet`, `javascript`, `data`) hinted at features the app cannot play | Rejected with specific messages before any player work | FIXED |
| S-07 | Low | No user-facing way to delete resume data | Settings → "Clear playback history" with confirmation (`PlaybackHistory.clearAll`) | FIXED |
| S-08 | Critical | Query tokens, `X-Amz-*` signatures and bearer values could reach the UI or an error message (BUG12) | `UriSafety.sanitizeUrl` masks credentials, sensitive query values and cloud signatures; `sanitize` also redacts `Bearer` values; clipboard cards show the masked URL | FIXED |
| S-09 | Critical | Hidden-folder migration could run before a media scan and persist an empty hidden set (BUG14) | `HiddenFoldersStore.planMigration` refuses to migrate until real folders are known | FIXED |
| S-10 | Medium | Cleartext warning only existed on the paste screen (BUG13) | `insecureLink` reaches the player for external intents and shows an in-player banner | FIXED |
| S-11 | Critical | Error/UI text could still contain `Authorization:` headers, `Cookie:` values, `password=` assignments, fragment tokens or scheme-less `user:pass@` (R02) | `UriSafety.sanitize` adds header and assignment rules; `sanitizeUrl` redacts fragments and scheme-less credentials; stream titles and clipboard cards are sanitised; links carrying credentials show a warning before playback | FIXED |
| S-12 | High | A partial media scan could clear hidden-folder state (R01) | `HiddenFoldersStore.planMigration` keeps unresolved names, merges stored keys and clears legacy only when everything is resolved | FIXED |
| S-13 | Medium | Resume history was unbounded | `HistoryRetention` keeps the newest 500 records and prunes during the IO scan | FIXED |
| S-14 | High | The durable playback session (`sk_session`) stores a raw video URI but was **not** excluded from cloud backup or device transfer (R11 added the store) | `backup_rules.xml` and `data_extraction_rules.xml` exclude `sk_session.xml` | FIXED |
| S-15 | Medium | A screenshot whose `IS_PENDING` publish failed left an invisible orphan row in MediaStore; same-second captures collided on one file name | Publish result checked, row deleted on failure; millisecond file names | FIXED |
| S-16 | Medium | A screenshot banner and a pending double-tap survived a video switch | Cleared in the media-change reset | FIXED |
| S-17 | High | A cold-start restore completing late could replace a video the user had already opened | The restore is dropped when a route is already open | FIXED |
| S-18 | Medium | "Clear playback history" left the durable session record (position + raw URI) behind | The action clears `SessionStore` too | FIXED |
| S-20 | Medium | Two untrusted UI labels bypassed the sanitiser: another app's `DISPLAY_NAME` (content/file URIs) and a stream's `Format.label` | `UriSafety.safeLabel()` sanitises, bounds and falls back for both surfaces | FIXED |
| S-19 | Critical | Diagnostic sanitising could be bypassed with encoded query introducers, matrix parameters, path assignments, scheme-less links, unknown vendor headers and bare JWTs (R10) | `UriSafety` keeps only scheme/host/port/path for diagnostics and redacts by shape, not by name list | FIXED |

## 2. Manifest and component exposure (P3-051 … P3-054)

| Component | Exported | Justification |
|---|---|---|
| `MainActivity` | `true` | Launcher entry plus `ACTION_VIEW` filters for `content`/`file`/`http(s)` video, HLS/DASH MIME types and `rtsp`. All externals pass `StreamLinks.acceptsExternal`. |
| `androidx.core.content.FileProvider` | `false` | `grantUriPermissions=true`; paths limited to `external-files-path` `Pictures/SK Player Captures/`. |

- No service, receiver or other provider is declared.
- No `WRITE_EXTERNAL_STORAGE`, no location, contacts, camera or microphone.
- `READ_EXTERNAL_STORAGE` is capped at `maxSdkVersion="32"`; Android 13+ uses
  `READ_MEDIA_VIDEO`, Android 14+ also requests
  `READ_MEDIA_VISUAL_USER_SELECTED` (partial access).
- Content URIs are opened only after a user pick (`OpenDocument`) or a system
  grant; persisted read permission is taken for picked files.

## 3. Network configuration (P3-056, P3-044)

- `network_security_config.xml`: `cleartextTrafficPermitted="true"` for the base
  config because the app plays **user-supplied** stream URLs; trust anchors are
  the system store only (no custom or user CAs).
- The app itself makes no HTTP requests: no backend, no analytics, no ads, no
  update checks.
- Every cleartext link is flagged in the UI before playback.
- URL validation rejects schemes other than `http`, `https`, `rtsp`, rejects
  missing hosts, invalid ports and whitespace.

## 4. Data at rest (P3-046 … P3-050)

| Data | Store | Key | Backup |
|---|---|---|---|
| Resume positions | `sk_positions` prefs | `h_<sha256>`, `ht_<sha256>` | excluded |
| Hidden folders | `skplayer_library` prefs | `id:<BUCKET_ID>` | excluded |
| Sort order / aspect / orientation | `sk_player_settings`, `skplayer_library` | enum names | excluded |
| Durable playback session | `sk_session` prefs | `session_v2` (encoded queue + position + speed + settings) | **excluded** (S-14) |
| Screenshots | `Pictures/SK Player Captures` | generated filename | not backed up by the app |

- Hidden folders are **not** encryption: the settings text states this
  explicitly and that files remain on the device (P3-055).
- No secret, API key, token or keystore exists in the sources or the APK
  (scan for password/api-key/secret/Bearer returned only a documentation line).

## 5. Logging and error hygiene (P3-045)

- No `Log.d`/`println` of URIs, positions or user file names exists in the
  sources.
- Player errors are sanitised before display; the technical line is truncated
  and only shown for network streams.
- Share intents carry only the file URI with a temporary read grant.

## 6. Dependencies and licences (P4-087, P4-088)

### Signing identity (BUG18)

| Artefact | Certificate SHA-256 |
|---|---|
| shipped `SK-Player-3.4-debug.apk` | `9f93d779600a595f5f674f453a8bd217f7a76321b44e1d86934f770f960cd3ed` |
| previous 3.5 debug APK (`artifacts/` of the stability snapshot) | `536bd0ae8c4929073c2cd02ba8ce12709a6fb37ca5c36f138c68bcb48cad9e71` |
| release-candidate debug APK (`artifacts/SK-Player-3.5-debug.apk`, this environment's debug keystore) | `044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2` |

All three identities differ. The Android **debug** keystore is generated per
machine, so every build environment produces a different debug certificate: the
release candidate is therefore not an upgrade path for any previously installed
debug build either. Installing 3.5 over an installed 3.4 (or over the earlier 3.5
debug) build fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`; only a release
keystore, or the original 3.4 key, creates an upgrade path. No signing key was created,
regenerated, overwritten or exported by this work; resolving this needs the
original 3.4 key (or a user-authorized release key), which are not available in
this environment.

Runtime classpath (3.5.2 modernisation audit):

| Group | Version | Licence |
|---|---|---|
| androidx.core:core-ktx | 1.20.0 | Apache-2.0 |
| androidx.activity:activity-compose | 1.13.1 | Apache-2.0 |
| androidx.lifecycle:lifecycle-runtime-compose | 2.11.1 | Apache-2.0 |
| androidx.compose (BOM 2026.12.00) ui, material3, material-icons-extended, ui-tooling-preview | 1.13.1 / 1.5.0 / 1.7.8 | Apache-2.0 |
| androidx.media3 exoplayer, -hls, -dash, -rtsp, -ui, -common | 1.11.2 | Apache-2.0 |
| org.jetbrains.kotlin:kotlin-stdlib | 2.2.20 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-android | 1.11.0 | Apache-2.0 |
| junit:junit (test only) | 4.13.2 | EPL-1.0 |

- No dependency with a copyleft runtime obligation.
- **P4-087 BLOCKED**: no OWASP Dependency-Check/`gradle dependencyCheckAnalyze`
  plugin is installed and no advisory database is reachable from this sandbox.
  Manual review: the runtime set is limited to AndroidX/Media3/Kotlin, all
  currently pinned, with no third-party network, JSON, image or crypto library.
  Run `dependencyCheckAnalyze` or `osv-scanner` in CI before public release.

## 7. Residual risks

| Risk | Severity | Mitigation / status |
|---|---|---|
| User plays a malicious or hostile media stream (decoder attack surface) | Medium | Inherited from the platform decoder and Media3; unchanged from 3.4; cannot be mitigated in-app |
| Cleartext HTTP allowed for user links (link visible on the network) | Low | Warning per link, HTTPS recommended; required for user-supplied streams |
| No dependency CVE scan in this environment | Medium | BLOCKED, documented (P4-087) |
| Saved-instance-state carries the video URI for session restore (R07) | Low | Only in the OS-managed Bundle, never written to logs or shared; the URI is the user's own media |
| Debug APK is debug-signed and debuggable | N/A | Only for physical-device testing; not a release artefact |
| Hidden folders are not private storage | Low | Stated in the UI (P3-055) |
| 3.5 debug APK is signed with a different key than the shipped 3.4 APK (BUG18) | Medium (install/upgrade) | No key was generated or replaced. In-place upgrade requires the original 3.4 key or a user-authorized release key; otherwise a clean install is needed. Documented in TEST_MATRIX §4 |

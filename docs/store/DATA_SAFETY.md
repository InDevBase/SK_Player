# DATA SAFETY DECLARATION WORKSHEET — SK Player 3.5.1

Answers are derived from the source tree, not assumed. Evidence references are file paths
in the release branch.

## Section 1 — Data collection and sharing

| Question | Answer | Evidence |
|---|---|---|
| Does the app collect or share any of the required user data types? | **No** | No analytics, crash, ads, attribution or networking SDK is linked; no HTTP client posts app data. The only network code opens URLs the user typed (`StreamLinks.kt`, `ui/NetworkStreamScreen.kt`, Media3 data sources). |
| Is all user data encrypted in transit? | N/A — no data is transmitted | — |
| Do you provide a way for users to request data deletion? | N/A — the developer holds no data; app data is removed by clearing app data / uninstalling | `data/SessionStore.kt` |
| Does the app use the Android Advertising ID? | **No** | `AD_ID` permission is absent from the merged manifest |
| Do you have a privacy policy URL? | Yes — `docs/store/PRIVACY_POLICY.html` (must be hosted over HTTPS before submission) | — |

## Section 2 — Data types (all "not collected")
Location: no · Personal info: no · Financial info: no · Health & fitness: no ·
Messages: no · Photos and videos: **no** (video *files* are read locally to play them;
nothing is collected or uploaded) · Audio: no · Files and docs: no · Calendar: no ·
Contacts: no · App activity (in-app search history, installed apps, other actions): no ·
Web browsing: no · App info and performance (crash logs, diagnostics): no ·
Device or other IDs: no.

> Note for reviewers: reading local video files with `READ_MEDIA_VIDEO` is an on-device
> access, not data collection. Google defines "collection" as transmission off the device.

## Section 3 — Security practices
| Question | Answer |
|---|---|
| Data encrypted in transit | Not applicable (no transmission) |
| Data encrypted at rest | App-private storage, protected by Android's sandbox; excluded from cloud backup (`res/xml/backup_rules.xml`, `data_extraction_rules.xml`) |
| Users can request deletion | Not applicable (no server-side data) |
| Independent security review | Not performed; a source-level security audit is published in `docs/SECURITY_AUDIT.md` |
| Families policy | Not a child-directed app |

## Section 4 — Data flows that exist and must be described honestly
1. **User-initiated stream playback** — when the user enters a URL, the device connects
   directly to that host. Google's Data Safety form does not treat this as developer
   collection, but the privacy policy states it plainly.
2. **No other outbound traffic.** There are no update checks, no licence checks, no
   remote config, no image loading from the internet.

## Section 4b — Planned advertising update (do not file yet)
The next release is planned to add AdMob advertising plus a one-time "Remove Ads" purchase.
When that is built, the form **must** change to: *contains ads: yes*; data collected/shared
by the AdMob SDK (advertising ID, approximate location if enabled, app-set ID, diagnostics),
purpose "Advertising or marketing"; Play Billing purchase history for the entitlement.
Version **3.5.1 must not** be filed with those answers, and must not be filed as
"no data collected" while the store listing promises something different.

## Section 5 — What must not be claimed
- Do **not** tick "no data collected" while also claiming analytics in marketing copy.
- Do **not** claim "end-to-end encrypted" or "zero permissions": the app does request
  `READ_MEDIA_VIDEO`, `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK` and (≤ API 32)
  `READ_EXTERNAL_STORAGE`.

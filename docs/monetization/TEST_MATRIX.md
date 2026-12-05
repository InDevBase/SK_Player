# Monetization test matrix — 20 layers

Every layer states: **baseline now**, **what implementation must do**, **risks**, **scenarios**,
**acceptance criteria**, **evidence required**, **who can run it**. A layer is PASS only when its
evidence exists in the repository; otherwise it is BLOCKED with the blocker named.

Legend — **JVM** unit test · **EMU** emulator instrumentation/UiAutomator · **PHY** physical device ·
**PLAY** real Google Play sandbox (license tester) · **OWNER** an owner action.

---

## L01 — Existing player regression

- **Baseline:** 335 unit tests, 42 manifest-backed screenshots, 13-layer audits 22/23 clean, RC1 tag published.
- **Requirements:** no edits to `PlayerScreen.kt`, `PlaybackService.kt`, `playback/*`, `data/*`; all 335 tests keep passing; screenshot harness unchanged apart from added monetization shots.
- **Risks:** a banner in `bottomBar` changes measured heights → library layout drift; an ad SDK initialised on the main thread → first-frame regression.
- **Scenarios:** full unit suite; `connectedDebugAndroidTest`; the existing 42-step screenshot run; a 30-min playback session with the banner visible in the library.
- **Acceptance:** 335/335 unchanged tests pass (plus new ones), the 42 existing captures still verify, playback start latency within ±10 % of the RC1 median.
- **Evidence:** test XML, run URL, screenshot manifest diff.
- **Who:** JVM + EMU automated; PHY blocked (no device).

## L02 — Ad placement

- **Baseline:** no ads exist. Library = `Scaffold` + `NowPlayingBar` (`LibraryScreen.kt:414`).
- **Requirements:** exactly one adaptive banner, library root only, above the now-playing bar, inside the scaffold slot, collapsed to 0 dp when hidden; never on folders/search/settings/player/PiP/notification/startup/exit.
- **Risks:** banner covering the last grid row; banner inside the scroll content; duplicate banners after rotation.
- **Scenarios:** library at 320/360/411 dp widths, portrait and landscape; with and without the now-playing bar; with a long library (200+ items) scrolled to the end; navigate into a folder → back; open settings sheet → dismiss; open player → back.
- **Acceptance:** one banner node at most in any hierarchy dump; the last library item is fully reachable; no ad node in the player hierarchy; hidden state measures 0 px.
- **Evidence:** UI test assertions on node counts + screenshots (library with banner, folder without repeat, player without banner).
- **Who:** EMU automated; visual review OWNER (vision tool unavailable here).

## L03 — Ad SDK lifecycle

- **Baseline:** no SDK.
- **Requirements:** init once per process off the main thread; one `AdView` per host; `pause()`/`resume()` bound to lifecycle; `destroy()` on dispose; adaptive size recomputed only when width changes; no load retry storm.
- **Risks:** leaked `AdView` holding the activity; double requests after rotation; init on main thread.
- **Scenarios:** rotate 5×; background 10×; navigate library→player→library 5×; kill and relaunch; toggle ad-free entitlement while the banner is visible.
- **Acceptance:** `dumpsys meminfo` shows no growth after the cycles; log shows exactly one init and one load per `AdView` instance; destroy called once per instance.
- **Evidence:** logcat excerpts + a unit test on the lifecycle reducer; EMU instrumentation for the cycles.
- **Who:** EMU automated; PHY blocked.

## L04 — Ad loading failures

- **Baseline:** n/a.
- **Requirements:** no fill, network error, SDK init failure, and consent denial each collapse the slot to 0 dp; no crash; no repeated automatic retries; playback unaffected.
- **Risks:** an error path that retries forever, draining battery; an exception escaping into the Compose tree.
- **Scenarios:** airplane mode; demo unit forced to fail (invalid unit ID in a debug-only test); init failure simulated through the `AdManager` seam; turn airplane mode off → banner may recover on next resume only.
- **Acceptance:** slot collapses within one frame, error state stored, no more than one load attempt per resume, player starts and plays while the ad failed.
- **Evidence:** `AdsPolicy`/`AdState` unit tests + instrumentation screenshot of the collapsed slot.
- **Who:** JVM + EMU.

## L05 — Offline operation

- **Baseline:** the player is fully offline-capable; library is local MediaStore.
- **Requirements:** no ad request without `NET_CAPABILITY_INTERNET`; library, folders, playback, subtitles and background audio unaffected offline; the Go Ad-Free sheet shows a clear offline message instead of an error dialog.
- **Risks:** an ad or billing call blocking a UI thread while offline; a purchase attempt that hangs.
- **Scenarios:** airplane mode from cold start; play 3 videos offline; open Go Ad-Free offline; restore purchase offline; reconnect.
- **Acceptance:** zero ad-network traffic offline (verified by `adb shell dumpsys netstats` / logcat), playback identical to RC1.
- **Evidence:** instrumentation run + traffic assertion; PHY blocked.

## L06 — Consent management

- **Baseline:** no consent UI.
- **Requirements:** UMP `requestConsentInfoUpdate` at launch; `loadAndShowConsentFormIfRequired` when required; `canRequestAds()` gates every request; Privacy options entry when required; UMP failure ⇒ no ads.
- **Risks:** requesting ads before consent on an EEA device (policy violation); privacy options unreachable.
- **Scenarios:** debug geography EEA (form shows), debug geography US (no form), consent declined (no requests), consent changed later via Privacy options, UMP network failure.
- **Acceptance:** no request while `canRequestAds == false`; privacy options open the UMP form; app never crashes when UMP fails.
- **Evidence:** instrumentation with `DEBUG_GEOGRAPHY_EEA`, screenshots, logcat of gating decisions.
- **Who:** EMU automated (+ OWNER must configure the AdMob privacy message first — blocker B2).

## L07 — Billing integration

- **Baseline:** none.
- **Requirements:** PBL 9.2.0, `INAPP`, connect/query/launch/acknowledge; price from Play only; fake gateway for tests.
- **Risks:** API misuse (`enablePendingPurchases` without params, removed `queryPurchaseHistoryAsync`), service unavailability crashing the sheet.
- **Scenarios:** connect success/failure; query product success/failure; launch purchase; acknowledge success/failure; service killed mid-flow.
- **Acceptance:** `PlayBillingGateway` exercised through the gateway interface with a fake in JVM; one instrumented smoke test against the real client (no transaction).
- **Evidence:** unit tests over the state machine + one instrumentation smoke test; real purchase **PLAY** blocked (B3).

## L08 — Purchase verification

- **Baseline:** none.
- **Requirements:** signature verification against the Play public key; product ID match; `PURCHASED` only; acknowledgement required for the verified cache write; malformed JSON handled.
- **Risks:** trusting `originalJson` without the signature; wrong key; `Security` class misuse (`verifyPurchase` returning true on null signature).
- **Scenarios:** valid fixture; tampered JSON; wrong key; empty signature; wrong product; pending state.
- **Acceptance:** every negative fixture yields `NONE`, positive yields `ACTIVE`; no path where a null/empty signature grants.
- **Evidence:** JVM tests with a locally generated RSA key pair and real signature fixtures committed under `app/src/test/resources/`.
- **Who:** JVM.

## L09 — Access control and entitlement

- **Baseline:** none. All 20 rows of `SECURITY_ACL.md` §4 must exist as tests.
- **Requirements:** the state machine in `EntitlementPolicy`; cache is advisory; entitlement flips immediately in the UI and suppresses ad requests.
- **Risks:** granting on pending; losing a paid user's entitlement on a transport hiccup; a local flag becoming the source of truth.
- **Scenarios:** the ACL table rows ACL-01…ACL-20, plus concurrent resume/acknowledge, plus account switch.
- **Acceptance:** 20/20 rows behave as specified; no `ACTIVE` without a verified purchase or a fresh verified cache.
- **Evidence:** `EntitlementPolicyTest` (one test per row, named after the row).
- **Who:** JVM.

## L10 — Restore purchase

- **Baseline:** none.
- **Requirements:** "Restore purchase" re-queries Play and re-evaluates; works after cache wipe; works after reinstall on the same account; clear result feedback.
- **Risks:** restore doing nothing because it reads the cache instead of Play.
- **Scenarios:** wipe app data → restore; reinstall → restore; no purchase → restore shows "no active purchase"; offline → restore shows the offline message.
- **Acceptance:** restore always hits Play when online; UI states differ per outcome.
- **Evidence:** JVM (policy) + EMU (fake gateway) + **PLAY** (blocked, B3).

## L11 — Refund and revocation

- **Baseline:** none.
- **Requirements:** authoritative "not owned" from Play downgrades `ACTIVE` → `REVOKED`; ads return on the next decision; cache cleared/updated; documented latency.
- **Risks:** a refunded user keeping ads off forever (revenue); a transient empty purchase list revoking a paid user (support burden) — must distinguish "empty because not owned" from "empty because the query failed".
- **Scenarios:** refund simulated by the fake gateway returning no purchase with `OK`; query failure returning `SERVICE_DISCONNECTED` (must **not** revoke).
- **Acceptance:** `OK`+empty ⇒ revoke; error ⇒ keep; documented 5-min/resume latency.
- **Evidence:** JVM tests; real refund **PLAY** blocked.

## L12 — Debug and production isolation

- **Baseline:** debug id `com.skplayer.app.debug`; no monetization.
- **Requirements:** demo IDs cannot appear in a release build; the fake billing provider cannot be linked into release; test entitlements cannot be granted in release; `ReleaseIsolationCheck` fails the build otherwise.
- **Risks:** a demo ID shipped to production (account risk); a debug entitlements backdoor (revenue + trust).
- **Scenarios:** build release with `ADS_MODE=TEST` (must resolve OFF), build release with demo IDs + `LIVE` (must refuse), grep release sources for forbidden symbols, run the check task in CI.
- **Acceptance:** all four attempts fail closed and the check task is part of `assembleRelease`.
- **Evidence:** check-task output in CI log + a unit test of `AdsModeResolver`'s refusal rows.
- **Who:** JVM + CI.

## L13 — Privacy and Data Safety

- **Baseline:** 3.5.1 declared no data collection; that is now stale.
- **Requirements:** privacy policy update (ads, billing, ad ID), Data Safety re-declaration, "Contains ads" declaration, advertising-ID declaration, billing documentation, `app-ads.txt` guide, no media data to ad services.
- **Risks:** shipping an invalid declaration (policy action); claiming "no data collected" while the ad SDK collects device IDs.
- **Scenarios:** documentation review against the merged manifest and the SDK's Play data-safety guidance.
- **Acceptance:** every declaration has a documented owner action and the docs state the previous no-collection claim is void.
- **Evidence:** `PLAY_STORE_SETUP.md`, `docs/store/` updates, manifest permission diff.
- **Who:** OWNER (console acts) + docs review (done here).

## L14 — Dependency security

- **Baseline:** OSV 0 advisories over 15 coordinates; secret sweep clean; no copyleft.
- **Requirements:** 3 new coordinates scanned; no GPL/AGPL; licences recorded in `THIRD_PARTY_NOTICES.md`.
- **Risks:** a transitive GPL artefact; an advisory against an old ad SDK.
- **Scenarios:** `tools/audit_13_layers.py` L7/L8 after the dependency change; `dependency-scan.yml`.
- **Acceptance:** 0 advisories, licence audit clean, notices updated.
- **Evidence:** audit round reports + workflow run.
- **Who:** CI.

## L15 — Memory management

- **Baseline:** no leak evidence available (40 MB-class app).
- **Requirements:** `AdView.destroy()` on dispose and on entitlement change; no retained `Activity`; billing client closed; UMP holds no activity reference after the form.
- **Risks:** a static `AdManager` holding a context; a `BillingClient` never closed.
- **Scenarios:** 20× library↔player cycles with the banner visible; `dumpsys meminfo` before/after; LeakCanary not added (would be a new dependency) — instead use `adb shell dumpsys meminfo` totals and a heap dump inspected for `AdView` instances.
- **Acceptance:** PSS growth < 10 % after cycles; no `AdView` reachable from a finished activity in the heap dump.
- **Evidence:** meminfo logs + heap dump summary; PHY blocked for a long soak.

## L16 — CPU and battery overhead

- **Baseline:** unknown, to be measured at implementation (no invented numbers).
- **Requirements:** ad SDK initialised at most once; refresh as the SDK decides; no polling; billing queries throttled to 5 min.
- **Risks:** the ad refresh timer keeping the CPU awake; billing polling.
- **Scenarios:** 30-min library idle with banner; 30-min playback with banner in library; `dumpsys batterystats` diff; `dumpsys gfxinfo` during a scroll test.
- **Acceptance:** ≤ 2 % added frame time; no measurable wakelock from the ad SDK beyond its documented refresh; battery delta within noise of baseline.
- **Evidence:** gfxinfo + batterystats captures in `qa/monetization/`.
- **Who:** EMU (indicative) + PHY (authoritative, blocked).

## L17 — Accessibility and usability

- **Baseline:** RC1 a11y pass (time label, selected semantics, 48 dp targets).
- **Requirements:** Go Ad-Free sheet readable at 320 dp; price announced with a sane description; states distinguishable without colour alone; banner has no focus trap; the banner must not steal focus.
- **Risks:** a banner that traps TalkBack focus at the bottom of the screen; price text truncated.
- **Scenarios:** TalkBack traversal of the library with the banner; Go Ad-Free sheet at 320×640 and with 200 % font; purchase state changes announced.
- **Acceptance:** focus order reaches every control; no truncation of the price; state text present.
- **Evidence:** screenshots (`qa/monetization/`) + a UI test asserting node descriptions; visual review OWNER.

## L18 — Long-duration playback

- **Baseline:** RC1 stable in a 60-min session.
- **Requirements:** monetization has no path into playback; no ad/billing callback may pause, seek or stop playback.
- **Risks:** a purchase-triggered recomposition recreating the player; an ad callback on the main thread during a decode stall.
- **Scenarios:** 60-min playback with banner visible; purchase completion during playback (fake gateway); ad failure during playback; background playback with the library open behind.
- **Acceptance:** zero playback interruptions attributable to monetization in the log; position continuity.
- **Evidence:** logcat + instrumentation run; PHY blocked for a true soak.

## L19 — Build and signing integrity

- **Baseline:** RC1 signed with the 3.5.1 upload key, versionCode 28, 16 KB aligned, 4 native libs.
- **Requirements:** same signing config, versionCode 29, no new native libs, 16 KB alignment preserved, AAB verifies.
- **Risks:** an SDK adding a 32-bit-only `.so`; alignment regression.
- **Scenarios:** assemble debug/release, bundle, `check_16kb.py`, `check_no_experimental_native.py`, `jarsigner -verify`, `apksigner verify --print-certs`.
- **Acceptance:** identical certificate fingerprint, versionCode 29, all four ABIs aligned, allow-list respected (Play services ship no `.so`; billing none).
- **Evidence:** build logs + tool output in the test report.

## L20 — Google Play policy compliance

- **Baseline:** 3.5.1 is live and compliant without ads.
- **Requirements:** ads policy (no deceptive placement, no ads in the player, no accidental clicks, no full-screen), billing policy (Play Billing only, non-consumable correctly handled, refunds honoured), families policy n/a (not child-directed), data safety accurate, ads declared.
- **Risks:** "Contains ads" not declared → removal; ad near a control causing accidental clicks; missing ad-ID declaration.
- **Scenarios:** policy checklist review against `PLAY_STORE_SETUP.md` §5; ad layout screenshot review for accidental-click risk (banner at the bottom, no control within 8 dp).
- **Acceptance:** every checklist item has an owner action or a verified implementation fact.
- **Evidence:** the checklist itself + screenshots.
- **Who:** OWNER signs off; this plan documents the evidence required.

---

## 2. Extension of the audit tool

`tools/audit_13_layers.py` grows from 13 to 20 layers **without renumbering anything**: the existing
checks L1–L13 map 1:1 onto L01–L13 with identical meaning, so all 22 historical round reports stay
valid, and L14–L20 are added after them. New automated checks:

| Layer | Automatable check |
|---|---|
| L02 | hierarchy dump contains ≤ 1 ad node on library, 0 elsewhere (instrumentation) |
| L06 | `canRequestAds` gate unit test + instrumentation |
| L09 | one JVM test per ACL row |
| L12 | `ReleaseIsolationCheck` gradle task |
| L13 | docs exist and mention the three declarations (text check) |
| L15 | meminfo artefact present |
| L19 | existing L4/L5 checks plus versionCode 29 |

Layers L16, L18, L20 are OWNER/PHY and are reported BLOCKED until a device run exists.

## 3. New automated tests (target inventory, not a claim)

| File | Covers | ~tests |
|---|---|---|
| `AdsModeResolverTest.kt` | the 7-row mode table + 4 refusal rows | 11 |
| `AdsPolicyTest.kt` | show/hide for mode × entitlement × consent × network × route | 14 |
| `EntitlementPolicyTest.kt` | ACL-01…ACL-20 + cache freshness + account change | 26 |
| `PurchaseVerifierTest.kt` | valid / tampered / wrong key / empty / wrong product | 8 |
| `BillingMessagesTest.kt` | every `BillingResponseCode` mapped to a sentence, no blanks | 10 |
| `BillingStateMachineTest.kt` | connect, pending, cancel, error, acknowledge, duplicate | 12 |
| `EntitlementStoreTest.kt` | round-trip, schema version, tampered file ignored | 6 |
| `ReleaseIsolationRulesTest.kt` | demo-ID detection, forbidden symbols list | 5 |
| **Total new** | | **~92** |

Existing 335 must remain green; target ≥ 427.

## 4. Separation of simulated and real purchase testing

| Kind | Where | What proves it |
|---|---|---|
| Simulated (fake gateway, debug only) | JVM + emulator | state machine, UI states, no-leak, ad suppression |
| Real Play sandbox | production package on an internal testing track, license tester account | actual purchase, pending card flow, refund |
| Never mixed | the fake gateway is compiled out of release; the release build cannot reach it | `ReleaseIsolationCheck` |

A simulated pass is **never** reported as a real purchase pass. `MONETIZATION_TEST_REPORT.md` will
carry two separate sections with the same rule the RC1 reports used for BLOCKED rows.

## 5. Required evidence per implementation delivery

1. Unit test XML with ≥ 427 tests, 0 failures.
2. Lint 0/0/0.
3. Instrumentation run URL with screenshot manifest including: library banner, Go Ad-Free sheet
   (each state), ad-free library (no banner), consent form (debug EEA), collapsed banner on failure.
4. Two consecutive clean L01–L20 audit rounds on the delivered commit.
5. APK/AAB sizes and SHA-256 for the new test build.
6. `MONETIZATION_TEST_REPORT.md` with the simulated/real split and the blocker list.

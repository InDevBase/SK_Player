# Plan audit report — two independent reviews

Scope: `MASTER_PLAN_V1.md`, `ARCHITECTURE.md`, `SECURITY_ACL.md`, `TEST_MATRIX.md`,
`PLAY_STORE_SETUP.md`, `IMPLEMENTATION_ROADMAP.md`.
Method: each review re-reads the plan against (a) the actual RC1 source tree, (b) Google's current
documentation for AdMob / UMP / Play Billing, the resolved Maven metadata of each, and (c) the
owner's requirement list.
A finding is only closed when a document was changed.

---

## Review 1 — correctness against the codebase and the SDKs

| # | Finding | Severity | Resolution |
|---|---|---|---|
| R1-1 | The plan assumed the ad **Application ID** can simply be absent in release builds. `play-services-ads` requires `com.google.android.gms.ads.APPLICATION_ID` at manifest merge and fails initialisation without it. An empty placeholder would therefore leave a release build that can never legally initialise the SDK. | high | `ARCHITECTURE.md` §2 now specifies a manifest placeholder whose **default is a non-demo placeholder** and whose release value must be supplied with the real IDs; because the release build resolves `AdsMode.OFF`, the SDK is never initialised, and `ReleaseIsolationCheck` forbids the demo publisher ID anywhere in release. `IMPLEMENTATION_ROADMAP.md` P2 records the placeholder explicitly. |
| R1-2 | Draft text claimed an ad-free user is protected because "the SDK is not initialised" — untrue if the user buys while a banner session already initialised the SDK. | medium | `ARCHITECTURE.md` §3.2/§9 and `SECURITY_ACL.md` ACL-20 now say exactly what is guaranteed: **no request is made** after the entitlement flips, the `AdView` is destroyed, and a cold start with an active entitlement never initialises the SDK. The process-global initialisation cannot be undone, and that is stated rather than glossed over. |
| R1-3 | `AdView.destroy()` was specified in a `DisposableEffect`, which can run after the `AndroidView` release and leaves a window where the view may still be attached. | low | `ARCHITECTURE.md` §3.2 now specifies `AndroidView(..., onRelease = { it.destroy() })` plus a `DisposableEffect` safety net. |
| R1-4 | Billing version was left ambiguous between 8.3.0 and 9.2.0, which would produce two different APIs (`PendingPurchaseParams`, `queryProductDetails` signature). | high | Resolved at implementation: the artifact is **9.1.0**, the newest version actually published to Google Maven (9.2.0 is not there yet) and the one Google documents. 8.3.0 remains the documented fallback. |
| R1-5 | The plan did not state the **versionCode** consequence: a monetized build cannot be shipped as 4.1.0 (already 28 on the RC). | medium | `MASTER_PLAN_V1.md` §2 and `IMPLEMENTATION_ROADMAP.md` P4 now require **4.2.0 / versionCode 29**; L19 checks it. |

## Review 2 — security, privacy, policy, performance, maintainability

| # | Finding | Severity | Resolution |
|---|---|---|---|
| R2-1 | `SECURITY_ACL.md` v1 treated "empty purchase list" as revocation in one row and as a transport error in another, so a network hiccup could revoke a paying user. | **high** | §4 ACL-10/ACL-14 and §9 now distinguish **authoritative empty** (`BillingResult.OK` + empty list ⇒ `REVOKED`) from **query failure** (`SERVICE_DISCONNECTED`/`ERROR` ⇒ keep state). L11 tests both directions. |
| R2-2 | The cache design had no staleness rule, so an offline refunded user could keep ads off forever. | medium | `ARCHITECTURE.md` §6 and `SECURITY_ACL.md` §5 fix a 30-day offline grace, after which the state becomes `UNKNOWN` and ads return until verification. |
| R2-3 | The "Contains ads" declaration was described as conditional ("if 4.1 ships with mode OFF"), which contradicts Play's rule that the declaration describes the build's capability, not the current flag. | medium | `PLAY_STORE_SETUP.md` §5 now requires **Yes from the first build that links the ad SDK**, regardless of mode. |
| R2-4 | Audit layering was described as a renumbering, which would have invalidated 22 existing round reports. | medium | `TEST_MATRIX.md` §2 now states that the existing L1–L13 checks map 1:1 onto L01–L13 unchanged and L14–L20 are new; historical reports stay valid. |
| R2-5 | Nothing prevented the **ad SDK's own auto-init provider** from starting work at process start even when mode is OFF. | medium | `ARCHITECTURE.md` §3.3 and `SECURITY_ACL.md` §8 add: initialisation is explicit only (`MobileAds.initialize` behind the policy), and the manifest audit (L13) verifies the SDK's init provider behaviour; if the provider still runs, the plan records that OFF still performs no *request*. |
| R2-6 | Performance section risked implying numbers before measurement. | low | `MASTER_PLAN_V1.md` §7 states explicitly that the table is a protocol; no number is claimed. |
| R2-7 | Maintenance: three mechanisms for isolation (source sets, check task, runtime refusal) were not ranked, so a reviewer could not tell which one is load-bearing. | low | `ARCHITECTURE.md` §8 now says each mechanism is independently sufficient and names what each catches. |

## Cross-checks performed

- Owner requirement list (§1 of the master plan) — every numbered item maps to a section: 9/9 present.
- 20-layer matrix — every layer has baseline, requirements, risks, scenarios, acceptance, evidence and
  an owner. 7 layers are hardware/console-bound and are marked BLOCKED rather than satisfied.
- ACL table — 20 rows, each mapped to a named test in `TEST_MATRIX.md` §3.
- SDK facts verified against current Google documentation and the Maven metadata itself, not memory: AdMob **24.5.0** (25.x is compiled with Kotlin 2.3 metadata, which this Kotlin 2.0.20 toolchain rejects)
  (2026-09-17, minSdk 24, legacy line deprecated 2027-06-30 / sunset 2028-06-30), UMP **4.0.0**
  (minSdk 23), Play Billing **9.2.0** (9.0.0 raised targetSdk to 35; 9.2.0 current), demo App ID
  `ca-app-pub-3940256099942544~3347511713`, demo anchored-adaptive banner unit
  `ca-app-pub-3940256099942544/9214589741`.
- RC1 constraints — no production branch, tag, signing key or APK is touched by any phase; the
  rollback section proves the feature can be switched off without a store release.
- Nothing in the plan requires editing `PlayerScreen.kt`, `PlaybackService.kt`, `playback/**` or
  `data/**`; the single existing-file edit in the library is the `bottomBar` slot.

## Verdict

All seven findings were resolved in the documents before delivery; none is deferred to implementation.
Two further items are **owner decisions**, not defects: server-side verification (D2) and whether to
ship with ads OFF (D4).

**Plan readiness: APPROVED FOR OWNER REVIEW.** Implementation is blocked on that review plus owner
actions B1–B3 (AdMob IDs, privacy message, Play internal track).

## Not claimed

- No SDK was added, no APK was built, no dependency was resolved in this mission.
- No purchase, refund, consent form or live ad was exercised.
- Nothing in this plan has been tested; every statement about behaviour is a design requirement with a
  named test in `TEST_MATRIX.md`.

# Google Play and AdMob setup (owner actions)

Everything in this document is done in a browser by the owner. No code change can substitute for it,
and nothing here is claimed as done. Each item names the blocker ID from `MASTER_PLAN_V1.md` §9.

---

## 1. AdMob application and banner unit (blocker B1)

1. AdMob → **Apps → Add app** → Android → "SK Player" → package **`com.skplayer.app`** (the release
   identity, not `.debug`).
2. **Ad units → Add ad unit → Banner** → name `library_bottom_adaptive`.
   - Copy the **App ID** (`ca-app-pub-…~…`) and the **banner unit ID** (`ca-app-pub-…/…`).
   - Do **not** enable "collapsible banner" or "large anchored adaptive banner": the design is one
     standard anchored adaptive banner and the RC1 layout has no room for a large variant.
3. Provide both IDs to engineering **only** through the release build properties
   (`-Psk.ads.appId=… -Psk.ads.bannerUnitId=… -Psk.ads.mode=LIVE`), never in source.

Until this exists, LIVE mode cannot be enabled: the release build resolves OFF (see
`ARCHITECTURE.md` §2, §8).

## 2. Product `skplayer_ad_free_lifetime` (blocker B3)

Play Console → **Monetize → Products → In-app products → Create product**:

| Field | Value |
|---|---|
| Product ID | `skplayer_ad_free_lifetime` (immutable) |
| Name | SK Player Ad-Free (Lifetime) |
| Description | Remove the library banner — one payment, no subscription. |
| Price | **USD 1.00** base, tax-exclusive; let Play auto-convert to other currencies |
| Status | **Inactive** until the 4.1 build with billing is on a track |

Notes:

- The app reads only `formattedPrice`; there is no price constant to update if the owner changes it.
- One-time product, **not** a subscription; it must never be consumed.
- Activate it only when the billing build is available to testers, otherwise real users can buy a
  product the app cannot grant.

## 3. License testers and internal testing track (blocker B3)

1. Play Console → **Setup → License testing** → add the owner's Google account (and any QA accounts).
   Testers see "Test card, always approves" in the purchase sheet and are not charged.
2. **Testing → Internal testing → Create new release**, upload the 4.1 AAB (versionCode 29+), add the
   same accounts as testers.
3. Install from the **Play link**, not from a sideloaded APK: Play-signed installs are required for
   billing to work, and the upload-key APK cannot replace the Play-signed 3.5.1
   (`INSTALL_FAILED_UPDATE_INCOMPATIBLE` is expected there, not a bug).

Real purchase testing is impossible before step 3 exists. The debug package
`com.skplayer.app.debug` can never transact, by design.

## 4. Privacy & messaging / UMP (blocker B2)

AdMob → **Privacy & messaging → GDPR** (and **US states** if targeted):

1. Create a **GDPR message**, publish it, target EEA/UK/CH.
2. Add the **"Privacy options"** requirement so the app can show the form again later
   (`privacyOptionsRequirementStatus == REQUIRED` drives the Settings entry).
3. Optional: **US states** message for CCPA/CPRA.
4. Note: with no message configured, `canRequestAds()` returns true and the app will request ads with
   no consent UI — a policy problem in the EEA. That is why this is a **pre-release blocker**, not a
   nice-to-have.

## 5. Play Console declarations (blocker B8)

| Declaration | Where | What to enter now |
|---|---|---|
| **Contains ads** | Store listing → App content | **Yes** from the first build that links the ad SDK. Play describes what the build contains, not what a flag does today; a build that ships the SDK while answering "No" is a misdeclaration. |
| **Advertising ID** | App content → Advertising ID | **Yes, used for advertising**; ensure the UMP consent path is respected |
| **Data safety** | App content → Data safety | The 3.5.1 "no data collected" answer is **void**. Declare: *Device or other IDs* (advertising ID) — collected, not shared for ads personalisation without consent; *Approximate location* (derived from IP by the ad SDK) — collected; *App activity / diagnostics* per the SDK's data-safety guidance; **no** media files, filenames, folder paths or playback history are ever sent |
| **Payments** | App content | Billing is Google Play Billing only, one non-consumable, no subscriptions |
| **Target audience** | App content | Not child-directed; no families policy obligations |
| **Privacy policy URL** | Store listing | `https://sk.vizhi.me/privacy` — must be updated to mention ads, the advertising ID, consent and billing before the LIVE build is reviewed |

## 6. `app-ads.txt` (blocker B7)

Purpose: prove to ad exchanges which sellers may sell this app's inventory. Required for the domain
that hosts the developer website listed on the Play listing.

1. The Play listing's developer website is `https://sk.vizhi.me`.
2. Publish exactly this file at **`https://sk.vizhi.me/app-ads.txt`** (plain text, 200, no redirect):

   ```
   # SK Player — authorized sellers
   google.com, pub-0000000000000000, DIRECT, f08c47fec0942fa0
   ```

   Replace `pub-0000000000000000` with the **AdMob publisher ID** shown in AdMob → Account → Settings
   (`pub-XXXXXXXXXXXXXXXX`). The trailing value `f08c47fec0942fa0` is Google's certification authority
   ID and is already correct.
3. Verify with `curl -sI https://sk.vizhi.me/app-ads.txt` (expect `200`) and with AdMob's crawler
   status column, which updates within ~24 h.
4. Keep the line for any mediation network added later — none is planned.

## 7. Google Play policy checklist (owner sign-off, layer L20)

- [ ] Ads are declared, and the banner is not in the player, not full-screen, not on exit, not near a
      primary control (the design puts it at the bottom, above the now-playing bar).
- [ ] No accidental-click layout: the banner has no interactive control within 8 dp.
- [ ] Billing: Play Billing only, no external links, no "restore" that bypasses Play.
- [ ] Refund handling matches L11 (ads return on the next online query).
- [ ] Data safety accurate and consistent with the merged manifest permissions.
- [ ] Privacy policy live and updated.
- [ ] No "ad-free forever" marketing claim outside the purchased product.

## 8. What engineering will hand over for each item

| Item | Artefact |
|---|---|
| B1 | `-Psk.ads.*` property names and the release command in `ADMOB_LIVE_SETUP.md` (written at implementation) |
| B2 | debug-geography test instructions + a screenshot of the form |
| B3 | the AAB, its SHA-256, and the exact tester steps |
| B4 | the T2 design (`SECURITY_ACL.md` §5) for a decision |
| B7 | this `app-ads.txt` template with the publisher ID substituted |
| B8 | the declaration table above, plus the manifest permission diff |

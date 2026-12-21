# GOOGLE PLAY PUBLISHING CHECKLIST — SK Player 3.5.2 (com.skplayer.app)

Identity (locked): app **SK Player** · developer **KARISHAN SIVAKUMAR** ·
`sk@vizhi.me` · `https://sk.vizhi.me` · privacy `https://sk.vizhi.me/privacy`.

## A. Before uploading
- [ ] Signed AAB (`artifacts/3.5.2/SK-Player-3.5.2-release.aab`) verified with `tools/verify_release.sh`, `bundletool validate`, and the 3.5.2 compliance audit evidence (`verification/3.5.2/COMPLIANCE_MODERNIZATION_AUDIT.md`).
- [ ] Upload key backed up twice offline; password in a password manager (`~/.sk-keys/` is a working copy, not a backup).
- [ ] Play App Signing enrolled (this is the first release, so Google holds the app-signing key).
- [ ] `versionCode 27` is higher than anything uploaded before — confirm in Play Console → Release history.
- [ ] Website deployed and reachable: `/`, `/privacy`, `/terms`, `/support`, `/app-ads.txt`.

## B. Store listing
- [ ] App name, short description (≤80 chars), full description from `docs/store/LISTING.md`.
- [ ] App icon 512×512, feature graphic 1024×500, ≥2 phone screenshots **captured from the signed build**.
- [ ] Category: Video Players & Editors. Tags: video player, offline player.
- [ ] Contact details: `sk@vizhi.me`, `https://sk.vizhi.me`.
- [ ] Release notes (≤500 chars) from `LISTING.md`.

## C. Policy declarations
- [ ] Privacy policy URL `https://sk.vizhi.me/privacy`.
- [ ] **Data safety**: no data collected/shared (see `DATA_SAFETY.md`); re-check that no ads SDK is present in this build.
- [ ] **Photo and video permissions**: `READ_MEDIA_VIDEO` + `READ_MEDIA_VISUAL_USER_SELECTED` justification from `PERMISSIONS_DECLARATION.md`; `READ_EXTERNAL_STORAGE` capped at API 32.
- [ ] **Ads**: "No ads" for 3.5.2.
- [ ] **Content rating questionnaire**: utility/media player, all sensitive answers "No".
- [ ] **Target audience**: 13+/general; not child-directed.
- [ ] **App access**: all functionality available without credentials.
- [ ] **Government apps / financial features / health**: No.
- [ ] **Data deletion URL**: not required (no accounts, no server-side data).

## D. Track rollout
1. **Internal testing** — upload the AAB, add the owner's account, install from the Play link on a real device, walk `DEVICE_ACCEPTANCE_CHECKLIST.md`.
2. **Closed testing** — 12 testers for 14 days if the account requires the newer-app rule; fix what the testers find.
3. **Production** — staged rollout 5 % → 20 % → 50 % → 100 %, watching the Play Console vitals (ANR, crash) each step.

## E. After publication
- [ ] Verify the listing renders and the Play download link opens the app page.
- [ ] Keep `app-ads.txt` comment-only until AdMob is added; then add `google.com, pub-…, DIRECT, f08c47fec0942fa0` and redeploy.
- [ ] When ads ship: update Data Safety (ads, advertising ID), the ads declaration, the privacy policy and this app's in-app legal text **together**.

## F. Never
- Never upload an unsigned or debug-signed AAB to a production track.
- Never commit `~/.sk-keys`, passwords or `local.properties` secrets.
- Never advertise 4.0 experimental features (A-B repeat, background playback, equalizer) in this listing.

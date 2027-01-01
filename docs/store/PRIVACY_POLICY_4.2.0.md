# SK Player — Privacy Policy (Version 4.2.0)

**Effective Date:** January 1, 2027  
**Application:** SK Player (`com.skplayer.app`)  
**Developer:** InDevBase / SK Player

---

## 1. Summary

SK Player is an offline-first local and direct-link video player. **We do not operate backend servers, we do not require user accounts, we do not display ads, and we do not collect, sell, or share your personal data.**

---

## 2. Information Processed On Your Device Only

All media indexing and playback features run locally on your Android device:

- **Local Videos & Subtitles:** With your permission (`READ_MEDIA_VIDEO` / `READ_MEDIA_VISUAL_USER_SELECTED` on Android 13+, or `READ_EXTERNAL_STORAGE` on Android 8–12), SK Player reads your device's local video library and matching sidecar subtitle files (`.srt`, `.vtt`, `.ass`, `.ssa`) strictly to list and play your videos. Media files and library metadata never leave your device.
- **Playback Preferences & Resume History:** Playback resume positions (stored using non-reversible SHA-256 hashed keys), preferred audio/subtitle selections, hidden folder identifiers, UI themes, and player customization settings are stored privately on your device in app-private storage (`MODE_PRIVATE`). Sensitive history, session, stream, and entitlement files are explicitly excluded from Android Cloud Backup and device-to-device transfer (`backup_rules.xml` and `data_extraction_rules.xml`).
- **Clear Playback History:** You can delete your local resume positions, active playback session, and saved playback queue at any time from **Settings → Playback → Clear playback history**.
- **Hidden Folders:** Hiding a folder removes it from SK Player's folder list only; it does not encrypt, move, or delete your files on device storage.
- **Screenshots:** If you capture a frame, the PNG image is saved locally to your device's `Pictures/SK Player Captures` folder and is only shared if you explicitly choose a sharing target.

---

## 3. Direct Network Streams (User-Initiated Only)

SK Player does not make background network requests to developer servers. Network traffic occurs only when:

1. **You explicitly open a network video link (`http://`, `https://`, `rtsp://`, HLS, or DASH):** Your device connects directly to the server address you entered or opened from another app. That third-party media server receives standard network connection information (such as your IP address and HTTP request headers) according to its own privacy policy. SK Player warns you before playing unencrypted `http://` links or links containing inline credentials, strips sensitive query tokens from diagnostic views/notifications, and blocks silent `HTTPS → HTTP` cross-protocol downgrade redirects.
2. **Optional StreamBoost Disk Cache:** When you opt into StreamBoost Pro disk caching, temporary encrypted-path media segments are stored inside your device's local app cache directory within your chosen 16 / 32 / 64 MiB cap and can be cleared at any time in the Network tab.

---

## 4. In-App Purchases (Google Play Billing)

SK Player offers an optional one-time **Lifetime Premium** upgrade (`skplayer_ad_free_lifetime`) processed exclusively by **Google Play Billing** (`com.android.billingclient:billing`).

- Payment processing, billing details, and purchase receipts are handled solely by Google Play under Google's Privacy Policy.
- SK Player never receives or stores your credit card, bank details, or Google account credentials.
- To support offline access after purchase verification, SK Player stores a hardware-backed Android Keystore HMAC-sealed verification token hash locally on your device (excluded from cloud backup).

---

## 5. Third-Party SDKs, Analytics & Advertising

- **No advertising SDKs** and **no `AD_ID` permission**.
- **No third-party analytics, crash-reporting, or behavioral tracking SDKs.**
- Runtime libraries are limited to official AndroidX, Jetpack Compose, Android Media3 (ExoPlayer), Kotlin standard libraries, and Google Play Billing Library.

---

## 6. Children's Privacy

SK Player does not collect personal information from anyone, including children under 13.

---

## 7. Contact

For privacy questions or support regarding SK Player, contact the developer through the support email listed on the Google Play Store listing for `com.skplayer.app`.

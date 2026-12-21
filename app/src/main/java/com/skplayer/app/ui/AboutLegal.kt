package com.skplayer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.BuildConfig

/**
 * In-app About & Legal content.
 *
 * This is deliberately **offline**: the same text is shipped inside the APK, so a user
 * without a network connection (or after the website moves) can always read what the app
 * does with their data. It must stay word-for-word consistent with `website/privacy.html`,
 * `website/terms.html` and `docs/store/PRIVACY_POLICY.html`; the wording is reviewed
 * together whenever either side changes.
 */
object Legal {

    const val APP_NAME = "SK Player"
    /** Single source of truth: the Gradle `versionName` (e.g. 4.2.0-preview). */
    val VERSION: String = BuildConfig.VERSION_NAME
    const val DEVELOPER = "KARISHAN SIVAKUMAR"
    const val SUPPORT_EMAIL = "sk@vizhi.me"
    const val WEBSITE = "https://sk.vizhi.me"
    const val PRIVACY_URL = "https://sk.vizhi.me/privacy"
    const val TERMS_URL = "https://sk.vizhi.me/terms"
    const val SUPPORT_URL = "https://sk.vizhi.me/support"

    val privacy: List<Pair<String, String>> = listOf(
        "Summary" to
            "SK Player plays video files that are already on your device and stream links " +
            "you paste in yourself. Version $VERSION has no account, no analytics, no crash " +
            "reporting, no advertising and no server of its own. Nothing you watch, search " +
            "for or type is sent to the developer or to any third party.",
        "What the app accesses" to
            "• Video files on your device, only to list and play them. On Android 14+ you can " +
            "grant access to selected videos instead of your whole library.\n" +
            "• Network access, only when you open a stream link you supplied. The app connects " +
            "straight to that address.\n" +
            "• The app's own private storage, for playback position, history, folder " +
            "preferences and display settings. This data is excluded from Android cloud backup " +
            "and device-to-device transfer.",
        "What the app never does" to
            "No account or sign-in, no advertising identifier, no analytics or telemetry SDK, " +
            "no access to contacts, calendar, location, microphone, camera, SMS or your list " +
            "of installed apps, and no sale or sharing of data — because no data leaves your " +
            "device.",
        "Advertising and purchases — planned update" to
            "Version $VERSION contains no advertising and no in-app purchases. A later " +
            "version is planned to add advertising (Google AdMob) together with a single " +
            "one-time purchase that removes it permanently. When that release ships, this " +
            "screen, the published privacy policy and the Google Play data-safety declaration " +
            "will describe it before or with the release. Advertising would involve device " +
            "and advertising-identifier data processed by Google as an independent controller; " +
            "your videos, file names, history and settings would still never be sent anywhere. " +
            "The purchase itself is processed by Google Play Billing, so the developer only " +
            "ever learns whether the purchase is active, never your payment details.",
        "Retention and deletion" to
            "The developer holds no data about you, so there is nothing to delete on a " +
            "server. All app data lives in the app's private storage and disappears when you " +
            "clear the app's data or uninstall it.",
        "Stream credentials" to
            "If you paste a link containing a token or password, it is stored locally in the " +
            "app's private storage and is redacted in any diagnostic output (only scheme, " +
            "host, port and path may be shown).",
        "Contact" to
            "Privacy questions: $SUPPORT_EMAIL — full policy: $PRIVACY_URL"
    )

    val terms: List<Pair<String, String>> = listOf(
        "Licence of use" to
            "SK Player is free to download and use for personal, non-commercial purposes. " +
            "No purchase, subscription or account is required.",
        "Your content" to
            "You are responsible for the videos and stream links you open. Use the app only " +
            "with content you own or are allowed to access. The app has no ability to bypass " +
            "DRM protection and does not attempt to.",
        "No warranty" to
            "The app is provided \"as is\", without warranties of any kind. Codec and " +
            "container support depends on the decoders of your device; a file that does not " +
            "play is usually unsupported by the hardware rather than defective behaviour of " +
            "the app. The app reports the actual cause when it can.",
        "Limitation of liability" to
            "To the extent permitted by law, the developer is not liable for any loss " +
            "resulting from use of the app, including loss of data. Keep your own backups of " +
            "your media.",
        "Privacy" to "Collection and use of information is described by the privacy section " +
            "in this dialog and at $PRIVACY_URL.",
        "Changes" to
            "These terms may be updated with a new version of the app; the current version is " +
            "always available in the app and at $TERMS_URL.",
        "Contact" to "Questions about these terms: $SUPPORT_EMAIL"
    )

    val licences: List<Pair<String, String>> = listOf(
        "SK Player" to
            "Source code published at https://github.com/officialfoneerp-tech/SK_Player.",
        "AndroidX / Jetpack Compose / Media3" to
            "Copyright The Android Open Source Project and the JetBrains Kotlin project. " +
            "Licensed under the Apache License, Version 2.0 " +
            "(https://www.apache.org/licenses/LICENSE-2.0).",
        "Kotlin standard library" to
            "Copyright JetBrains s.r.o. Licensed under the Apache License, Version 2.0.",
        "Fonts and icons" to
            "Material Icons and the system font stack are used under the Apache License, " +
            "Version 2.0. No proprietary asset is redistributed without a licence.",
        "No copyleft code" to
            "The application ships no GPL, LGPL or AGPL component. A per-dependency inventory " +
            "with licences is maintained in THIRD_PARTY_NOTICES.md in the source repository."
    )
}

/**
 * Offline About & Legal dialog. [show] false renders nothing, so callers can keep a plain
 * boolean and open it from the library settings sheet.
 */
@Composable
fun AboutLegalDialog(
    show: Boolean,
    onClose: () -> Unit,
    scrollTo: Int = 0,
) {
    if (!show) return
    val scroll = rememberScrollState()
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = onClose) { Text("Close") }
        },
        title = {
            Column {
                Text(Legal.APP_NAME, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text(
                    "Version ${Legal.VERSION} · ${Legal.DEVELOPER}",
                    fontSize = 11.sp,
                    color = Color(0xFF8A8A8A),
                )
            }
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (scrollTo == 0) {
                    Section("Privacy", Legal.privacy)
                    Spacer()
                    Section("Terms of use", Legal.terms)
                    Spacer()
                    Section("Licences", Legal.licences)
                    Spacer()
                    Text(
                        "${Legal.WEBSITE}  ·  ${Legal.SUPPORT_EMAIL}",
                        fontSize = 11.sp,
                        color = Color(0xFF8A8A8A),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } else {
                    Section("Privacy", Legal.privacy)
                }
            }
        },
        shape = RoundedCornerShape(22.dp),
    )
}

@Composable
private fun Section(title: String, rows: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        rows.forEach { (heading, body) ->
            Text(heading, fontWeight = FontWeight.Medium, fontSize = 12.sp)
            Text(body, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun Spacer() {
    androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
}

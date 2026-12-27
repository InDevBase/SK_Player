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
            "SK Player uses your local files and the stream links you open. You do not need an SK Player account. " +
            "This version has no advertising or analytics SDK.",
        "Video files and streams" to
            "The app reads the videos you allow it to access. On Android 14 and later you can select individual videos. " +
            "When you play a stream, your device sends requests to the streaming provider. The provider can see your IP address and the requested URL.",
        "Local storage" to
            "The app keeps playback history, preferences, video profiles and equalizer presets locally. " +
            "StreamBoost Pro can cache video segments on this device. You can clear them in Premium settings.",
        "Google Play Billing" to
            "The app contacts Google Play to check prices and purchase status, restore purchases and acknowledge payments. " +
            "Google Play processes payments. SK Player verifies signed purchase data locally and caches a sealed record " +
            "with the product ID, a token hash and the verification time. It does not receive your card details or send your library to Play.",
        "Retention and deletion" to
            "Clearing app data or uninstalling removes local app data. Google Play keeps purchase records separately. " +
            "Use Restore purchases with the same Play account to recover Premium.",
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
            "Basic playback requires no purchase or SK Player account.",
        "Premium" to
            "Premium is an optional one-time purchase through Google Play. The checkout shows your local price. " +
            "The same purchase covers all Premium themes. Google Play handles payments and refunds.",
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
            "Source code published at https://github.com/InDevBase/SK_Player.",
        "AndroidX / Jetpack Compose / Media3" to
            "Copyright The Android Open Source Project and the JetBrains Kotlin project. " +
            "Licensed under the Apache License, Version 2.0 " +
            "(https://www.apache.org/licenses/LICENSE-2.0).",
        "Google Play Billing Library" to "Google LLC. Subject to the Google Play Billing Library terms.",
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

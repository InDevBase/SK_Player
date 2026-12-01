package com.skplayer.app

import java.net.URI

/**
 * Validates direct network media links before playback starts.
 *
 * Only protocols the app really supports are accepted: http, https and rtsp.
 * Everything else (magnet, file, content, ftp, javascript...) gets a clear,
 * specific error instead of a failed player launch.
 */
object StreamLinks {

    data class Validation(val url: String?, val error: String?)

    private val supportedSchemes = setOf("http", "https", "rtsp")
    private val knownOtherSchemes = setOf(
        "magnet", "file", "content", "ftp", "ftps", "data", "javascript", "mailto",
    )

    fun validate(raw: String): Validation {
        val trimmed = raw.trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .trim()

        if (trimmed.isEmpty()) {
            return Validation(null, "Paste a video link to continue.")
        }
        if (trimmed.any { it.isWhitespace() }) {
            return Validation(null, "Links can't contain spaces. Paste the full URL.")
        }

        val hasScheme = trimmed.contains("://")
        val explicitScheme = if (hasScheme) trimmed.substringBefore("://").lowercase() else null
        val colonScheme = if (!hasScheme && ":" in trimmed) {
            trimmed.substringBefore(":").lowercase()
        } else {
            null
        }
        val knownScheme = explicitScheme ?: colonScheme?.takeIf {
            it in supportedSchemes || it in knownOtherSchemes
        }

        if (knownScheme == "magnet") {
            return Validation(null, "Magnet links aren't supported here. Paste a direct video URL.")
        }
        if (knownScheme == "file" || knownScheme == "content") {
            return Validation(null, "Use the folder library to play a video stored on this phone.")
        }
        if (knownScheme != null && knownScheme !in supportedSchemes) {
            return Validation(null, "Only http, https and rtsp links are supported.")
        }

        val candidate = if (hasScheme) trimmed else "https://$trimmed"
        val uri = runCatching { URI(candidate) }.getOrNull()
            ?: return Validation(null, "That doesn't look like a valid link.")

        val scheme = uri.scheme?.lowercase()
        if (scheme == null || scheme !in supportedSchemes) {
            return Validation(null, "Only http, https and rtsp links are supported.")
        }
        if (uri.host.isNullOrBlank()) {
            return Validation(null, "The link is missing a server address.")
        }
        if (uri.port != -1 && uri.port !in 1..65535) {
            return Validation(null, "The link uses an invalid port number.")
        }
        if (!hasScheme && uri.port == -1 && uri.path.isNullOrBlank()) {
            return Validation(null, "That doesn't look like a valid link.")
        }

        return Validation(candidate, null)
    }

    /**
     * Centralised check for external ACTION_VIEW intents (P3-034 / P3-035).
     * Media intents must carry a supported scheme and, for http(s)/rtsp,
     * a link that passes [validate]; content/file URIs stay allowed because
     * the system granted read access to them.
     */
    fun acceptsExternal(scheme: String?, mimeType: String?, raw: String): Boolean {
        val normalized = scheme?.lowercase() ?: return false
        return when (normalized) {
            "content", "file" -> true
            "http", "https", "rtsp" -> {
                val looksMedia = normalized == "rtsp" ||
                    mimeType == null ||
                    mimeType.startsWith("video") ||
                    mimeType.contains("mpegurl", ignoreCase = true) ||
                    mimeType.contains("dash", ignoreCase = true)
                looksMedia && validate(raw).url != null
            }
            else -> false
        }
    }

    fun isInsecure(raw: String): Boolean =
        raw.trim().lowercase().startsWith("http://")
}

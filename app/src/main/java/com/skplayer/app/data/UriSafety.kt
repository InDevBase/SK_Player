package com.skplayer.app.data

import android.net.Uri
import androidx.core.net.toUri

/**
 * Everything shown or logged that can contain a URL, a header or a secret goes
 * through this object.
 *
 * Design rule (release gate): **a diagnostic URL keeps only its scheme, host,
 * port and path.** The whole query string, the whole fragment, any matrix
 * parameter (`;jsessionid=…`) and any percent-encoded introducer (`%3F`, `%23`)
 * are removed, so no parameter *name* — known, unknown, camelCase or encoded —
 * can ever survive. Path segments are kept because they are what tells the user
 * *which* file failed.
 *
 * Header values, bearer/basic credentials, JWT-shaped tokens and `name=value`
 * assignments in prose are redacted separately, because they occur outside URLs.
 * Unknown header names are covered by shape (any `X-…` header carrying an opaque
 * value) rather than by a fixed name list.
 *
 * Every function is total and idempotent: malformed input never throws, and
 * sanitising an already sanitised string changes nothing.
 */
object UriSafety {

    private const val REDACTED = "[redacted]"

    // -- credentials -------------------------------------------------------

    /** `scheme://user:password@host` — the whole userinfo block is dropped. */
    private val schemeUserInfo = Regex(
        """([a-zA-Z][a-zA-Z0-9+.-]*://)[^/@\s]*@""",
    )

    /** `user:password@host` without a scheme, anywhere in the text. */
    private val bareUserInfo = Regex(
        """(?<![\w:/@.])[\w.%~+!&'()*+,;=-]{1,64}:[^\s@/?#]{1,160}@(?=[\w-]+(?:\.[\w-]+)*\.[A-Za-z]{2,}|localhost)""",
    )

    // -- URL-ish tokens ----------------------------------------------------

    /** Any token carrying a scheme. */
    private val urlWithScheme = Regex("""[a-zA-Z][a-zA-Z0-9+.-]*://[^\s"'<>`]+""")

    /**
     * A scheme-less link inside prose, e.g. `cdn.example.com/a.mp4?hdnts=…`.
     * Only tokens that actually carry a query or fragment are matched, so plain
     * file names and sentences are left untouched.
     */
    private val urlWithoutScheme = Regex(
        """(?i)(?<![\w.+-])(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,}(?::\d{1,5})?(?:/[^\s"'<>`]*)?[?#][^\s"'<>`]*""",
    )

    // -- secret shapes -----------------------------------------------------

    /** `Bearer …`, `Basic …`, `Digest …` — the scheme word is kept. */
    private val authSchemeValue = Regex(
        """(?i)\b(bearer|basic|digest|negotiate)(\s+)([A-Za-z0-9._~+/=-]{6,})""",
    )

    /** A JWT anywhere, even without the `Bearer` prefix. */
    private val jwtToken = Regex(
        """\beyJ[A-Za-z0-9_-]{8,}(?:\.[A-Za-z0-9_-]{4,}){0,2}\b""",
    )

    /**
     * The secret vocabulary. Used for header names, prose assignments and
     * encoded assignments — never for URL query parameter names, because those
     * are removed wholesale.
     */
    private const val SECRET_WORDS =
        "(?:pass(?:word|wd|phrase)?|secret|token|api[_-]?key|access[_-]?key|" +
            "credential|signature|sig|session|jwt|auth(?:orization)?|cookie|" +
            "hmac|digest|policy|acl|ticket|nonce|subscription[_-]?key)"

    private val secretName = Regex("(?i)$SECRET_WORDS")

    /** `password=…`, `apiKey: …`, `X-Amz-Signature=…` in prose. */
    private val assignmentSecret = Regex(
        """(?i)\b([\w.-]*$SECRET_WORDS[\w.-]*)[ \t]*([:=])[ \t]*[^\s&,;"']+""",
    )

    /** `…%3D` encoded assignments in prose (`hdnts%3Dexp%3D1~hmac%3Dabc`). */
    private val assignmentEncoded = Regex(
        """(?i)\b([\w.-]*$SECRET_WORDS[\w.-]*)%3d[^\s"'<>`]+""",
    )

    /**
     * Catch-all for unknown parameter names: a `name=value` pair whose value is
     * a long opaque token (24+ base64/hex characters). Providers invent names
     * (`hdnts`, `_sg`, `sp`, `x-sign`) that no vocabulary can enumerate.
     */
    private val assignmentOpaque = Regex(
        """\b([A-Za-z][\w.-]{0,39})[ \t]*=[ \t]*([A-Za-z0-9+/_-]{24,}={0,2})""",
    )

    /** A whole header line: `Name: value`. */
    private val headerLine = Regex("""(?im)^[ \t]*([A-Za-z][A-Za-z0-9-]{1,39})[ \t]*:[ \t]*(\S.*)$""")

    // -- query / fragment removal -----------------------------------------

    private val matrixParameter = Regex(""";[A-Za-z0-9_.-]{1,40}=[^;/?#\s]*""")
    /**
     * A secret assignment smuggled into the path itself
     * (`/dl/token=abc123/x.mp4`). The parameter name is kept so the user can
     * still recognise the request, the value never is.
     */
    private val pathAssignment = Regex(
        """(?i)([/;])([\w.-]*$SECRET_WORDS[\w.-]*)=([^/?#\s]+)""",
    )
    private val encodedIntroducer = Regex("""(?i)%3f|%23""")
    private val encodedSecretPair = Regex(
        """(?i)(?:^|/|&|;)([\w.-]*$SECRET_WORDS[\w.-]*)%3d[^\s/?#]*""",
    )

    // -- public API --------------------------------------------------------

    /** Query name classification, kept for callers that only need a label. */
    fun isSensitive(queryName: String): Boolean {
        val name = queryName.lowercase()
        return name in sensitiveParams || secretName.containsMatchIn(name)
    }

    private val sensitiveParams = setOf(
        "token", "access_token", "id_token", "refresh_token", "auth",
        "authorization", "key", "api_key", "apikey", "sig", "signature",
        "policy", "expires", "expire", "exp", "password", "passwd", "secret",
        "session", "sessionid", "ticket", "jwt",
    )

    /**
     * Returns only `scheme://host[:port]/path` for a diagnostic URL, with a
     * marker when something was removed. Total and idempotent.
     */
    fun sanitizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed

        var value = schemeUserInfo.replace(trimmed) { match -> match.groupValues[1] }
        value = bareUserInfo.replace(value, "")
        return stripQueryFragmentAndParameters(value)
    }

    private fun stripQueryFragmentAndParameters(input: String): String {
        var value = pathAssignment.replace(input) { match ->
            match.groupValues[1] + match.groupValues[2] + "=" + REDACTED
        }
        value = matrixParameter.replace(value, "")

        var cut = Int.MAX_VALUE
        var marker: String? = null
        fun consider(index: Int, replacement: String) {
            if (index in 0 until cut) {
                cut = index
                marker = replacement
            }
        }

        consider(value.indexOf('?'), "?…")
        consider(value.indexOf('#'), "#…")
        encodedIntroducer.find(value)?.let { match ->
            consider(
                match.range.first,
                if (match.value.equals("%3f", ignoreCase = true)) "?…" else "#…",
            )
        }
        encodedSecretPair.find(value)?.let { consider(it.range.first, "?…") }

        if (cut == Int.MAX_VALUE) return value
        return value.substring(0, cut) + (marker ?: "")
    }

    /**
     * Removes credentials, query strings, fragments, header values, auth
     * schemes, JWTs and secret assignments from free text before it reaches the
     * UI or a log line. Idempotent.
     */
    fun sanitize(message: String): String {
        if (message.isEmpty()) return message

        var safe = schemeUserInfo.replace(message) { match -> match.groupValues[1] }
        safe = bareUserInfo.replace(safe, "")
        safe = urlWithScheme.replace(safe) { match -> sanitizeUrl(match.value) }
        safe = urlWithoutScheme.replace(safe) { match -> sanitizeUrl(match.value) }
        safe = authSchemeValue.replace(safe) { match ->
            match.groupValues[1] + match.groupValues[2] + REDACTED
        }
        safe = jwtToken.replace(safe, REDACTED)
        safe = headerLine.replace(safe) { match ->
            val name = match.groupValues[1]
            val value = match.groupValues[2]
            if (looksSecret(name, value)) "$name: $REDACTED" else match.value
        }
        safe = assignmentEncoded.replace(safe) { match ->
            match.groupValues[1] + "=" + REDACTED
        }
        safe = assignmentSecret.replace(safe) { match ->
            match.groupValues[1] + match.groupValues[2] + " " + REDACTED
        }
        safe = assignmentOpaque.replace(safe) { match ->
            match.groupValues[1] + "=" + REDACTED
        }
        return safe
    }

    /**
     * A header value is secret when the name belongs to the credential
     * vocabulary, or when it is a custom `X-…` header whose value is a single
     * opaque token (an unknown vendor auth header such as `X-Subsonic-Token`).
     */
    private fun looksSecret(name: String, value: String): Boolean {
        if (secretName.containsMatchIn(name)) return true
        val lower = name.lowercase()
        val opaque = value.length >= 8 && value.none { it.isWhitespace() }
        return opaque && (lower.startsWith("x-") || lower.endsWith("-key") ||
            lower.endsWith("-sig") || lower.endsWith("-hash"))
    }

    /**
     * A label supplied by someone else — another app's `DISPLAY_NAME`, a
     * stream's `Format.label` — shown in the UI.
     *
     * Audit issue #5: those strings used to bypass the sanitiser entirely, so a
     * hostile peer could put a URL with tokens, a JWT or a `token=…` assignment
     * into the player header or the audio/subtitle dialogs. The label keeps its
     * readable part, loses every secret shape, and is bounded so a huge string
     * cannot break a layout.
     */
    fun safeLabel(raw: String?, fallback: String): String {
        if (raw.isNullOrBlank()) return fallback
        val cleaned = sanitize(raw).trim()
        if (cleaned.isBlank()) return fallback
        return if (cleaned.length <= MAX_LABEL) cleaned else cleaned.take(MAX_LABEL).trimEnd() + "…"
    }

    private const val MAX_LABEL = 120

    /** True when a link carries inline credentials and needs a warning. */
    fun hasCredentials(raw: String): Boolean = runCatching {
        val parsed = raw.toUri()
        !parsed.userInfo.isNullOrBlank() ||
            schemeUserInfo.containsMatchIn(raw) ||
            bareUserInfo.containsMatchIn(raw)
    }.getOrDefault(false)

    /** True when the link is http (not https) — used for the warning banner. */
    fun isInsecure(raw: String): Boolean =
        raw.trim().startsWith("http://", ignoreCase = true)
}

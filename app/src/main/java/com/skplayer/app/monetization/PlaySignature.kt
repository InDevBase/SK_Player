package com.skplayer.app.monetization

import java.security.PublicKey
import java.security.Signature
import java.util.Base64

/** Play Billing signs the original purchase JSON. Verify those exact bytes before granting access. */
internal fun validPlaySignature(key: PublicKey?, json: String, signature: String): Boolean {
    if (key == null || json.isBlank() || signature.isBlank()) return false
    return runCatching {
        Signature.getInstance("SHA1withRSA").run {
            initVerify(key)
            update(json.toByteArray(Charsets.UTF_8))
            verify(Base64.getDecoder().decode(signature))
        }
    }.getOrDefault(false)
}

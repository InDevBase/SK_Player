package com.skplayer.app.monetization

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class PlaySignatureTest {
    @Test fun verifyExactBytesAndRejectTampering() {
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val json = """{"productId":"fixture","purchaseState":0}"""
        val signature = Signature.getInstance("SHA1withRSA").run {
            initSign(keys.private)
            update(json.toByteArray())
            Base64.getEncoder().encodeToString(sign())
        }
        assertTrue(validPlaySignature(keys.public, json, signature))
        assertFalse(validPlaySignature(keys.public, json.replace("fixture", "other"), signature))
        assertFalse(validPlaySignature(null, json, signature))
        assertFalse(validPlaySignature(keys.public, json, "malformed!"))
        assertFalse(validPlaySignature(keys.public, json, ""))
    }
}

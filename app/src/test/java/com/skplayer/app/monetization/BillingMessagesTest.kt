package com.skplayer.app.monetization

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** User-visible copy: no empty strings, no raw error codes, and the state lines all differ. */
class BillingMessagesTest {

    @Test
    fun `every failure has a non empty sentence`() {
        BillingFailure.entries.forEach { failure ->
            val message = BillingMessages.message(failure)
            assertTrue("$failure has no message", message.isNotBlank())
            assertTrue("$failure message is too short", message.length > 20)
            assertFalse("$failure leaks a raw code", message.contains("BILLING_"))
            assertFalse("$failure leaks a code", message.contains("RESULT_"))
        }
    }

    @Test
    fun `cancellation is not an error`() {
        val message = BillingMessages.message(BillingFailure.USER_CANCELLED)
        assertTrue(message.contains("cancelled", ignoreCase = true))
    }

    @Test
    fun `already owned points at restore`() {
        val message = BillingMessages.message(BillingFailure.ALREADY_OWNED)
        assertTrue(message.contains("Restore", ignoreCase = true))
    }

    @Test
    fun `offline message mentions the connection`() {
        val message = BillingMessages.message(BillingFailure.NETWORK)
        assertTrue(message.contains("connection", ignoreCase = true))
    }

    @Test
    fun `every entitlement has a status line`() {
        Entitlement.entries.forEach { entitlement ->
            val line = BillingMessages.statusLine(entitlement)
            assertTrue("$entitlement has no status line", line.isNotBlank())
        }
    }

    @Test
    fun `status lines are distinct`() {
        val lines = Entitlement.entries.map { BillingMessages.statusLine(it) }
        assertTrue(lines.size == lines.toSet().size)
    }

    @Test
    fun `pending copy tells the user it is not finished`() {
        val line = BillingMessages.statusLine(Entitlement.PENDING)
        assertTrue(line.contains("confirming", ignoreCase = true))
    }

    @Test
    fun `active copy confirms the product`() {
        val line = BillingMessages.statusLine(Entitlement.ACTIVE)
        assertTrue(line.contains("active", ignoreCase = true))
    }
}

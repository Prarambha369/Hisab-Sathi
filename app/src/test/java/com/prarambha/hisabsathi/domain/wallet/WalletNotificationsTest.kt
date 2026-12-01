package com.prarambha.hisabsathi.domain.wallet

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletNotificationsTest {

    @Test
    fun `only eSewa and Khalti are read`() {
        assertEquals("eSewa", WalletNotifications.senderFor("com.f1soft.esewa"))
        assertEquals("KHALTI", WalletNotifications.senderFor("com.khalti"))
        assertNull(WalletNotifications.senderFor("com.whatsapp"))
    }

    @Test
    fun `title and text are joined once`() {
        assertEquals("Payment received. Rs. 500 from 98XXXXXX12", WalletNotifications.compose("Payment received", "Rs. 500 from 98XXXXXX12"))
        assertEquals("Rs. 500 received", WalletNotifications.compose("received", "Rs. 500 received"))
        assertEquals("Rs. 500 received", WalletNotifications.compose(null, "Rs. 500 received"))
        // No digits means no amount: not a payment.
        assertNull(WalletNotifications.compose("Offer", "Cashback week is here"))
        assertNull(WalletNotifications.compose(null, null))
    }

    @Test
    fun `same payment from SMS is detected within the window`() {
        fun same(savedMinutes: Long, amount: String = "500.00", type: String = "INCOME", bank: String? = "eSewa") =
            WalletNotifications.isSamePayment(
                BigDecimal("500"), "INCOME", "eSewa", savedMinutes,
                BigDecimal(amount), type, bank, 1_000L
            )
        assertTrue(same(1_000L))
        assertTrue(same(1_010L))
        assertFalse(same(1_020L))
        assertFalse(same(1_000L, amount = "501"))
        assertFalse(same(1_000L, type = "EXPENSE"))
        assertFalse(same(1_000L, bank = "Khalti"))
    }
}

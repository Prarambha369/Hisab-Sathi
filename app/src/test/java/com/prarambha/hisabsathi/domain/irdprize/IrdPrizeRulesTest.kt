package com.prarambha.hisabsathi.domain.irdprize

import java.math.BigDecimal
import java.time.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IrdPrizeRulesTest {

    private val shrawan1 = LocalDateTime.of(2026, 7, 17, 10, 0)

    @Test
    fun `purchases of at least Rs 100 from Shrawan 1 2083 are eligible`() {
        assertTrue(IrdPrizeRules.isEligiblePurchase(BigDecimal("100"), "NPR", shrawan1))
        assertTrue(IrdPrizeRules.isEligiblePurchase(BigDecimal("2500"), "npr", shrawan1.plusMonths(3)))
    }

    @Test
    fun `under Rs 100, earlier dates and foreign currency are not eligible`() {
        assertFalse(IrdPrizeRules.isEligiblePurchase(BigDecimal("99.99"), "NPR", shrawan1))
        assertFalse(IrdPrizeRules.isEligiblePurchase(BigDecimal("500"), "NPR", shrawan1.minusDays(1)))
        assertFalse(IrdPrizeRules.isEligiblePurchase(BigDecimal("500"), "USD", shrawan1))
    }

    @Test
    fun `validation mirrors the portal`() {
        assertTrue(IrdPrizeRules.isValidPan("601234567"))
        assertFalse(IrdPrizeRules.isValidPan("60123456"))
        assertTrue(IrdPrizeRules.isValidPanOrBlank(""))
        assertTrue(IrdPrizeRules.isValidBillNumber("2082/83-INV_001.A"))
        assertFalse(IrdPrizeRules.isValidBillNumber("-12"))
        assertFalse(IrdPrizeRules.isValidBillNumber("12 34"))
        assertTrue(IrdPrizeRules.isValidCoupon("123456789012"))
        assertFalse(IrdPrizeRules.isValidCoupon("12345678901"))
        assertTrue(IrdPrizeRules.isValidMobile("9801234567"))
        assertFalse(IrdPrizeRules.isValidAddress("Ktm"))
    }

    @Test
    fun `normalizePan keeps digits, converts Devanagari and caps at 9`() {
        assertEquals("601234567", IrdPrizeRules.normalizePan("601 234 567"))
        assertEquals("601234567", IrdPrizeRules.normalizePan("६०१२३४५६७"))
        assertEquals("123456789", IrdPrizeRules.normalizePan("1234567890"))
    }

    @Test
    fun `copyText lists the bill details with the BS date`() {
        val text = IrdPrizeRules.copyText("Bhatbhateni", "601234567", "INV-42", BigDecimal("1250.00"), shrawan1)
        assertEquals(
            "Seller: Bhatbhateni\nSeller PAN/VAT: 601234567\nBill no: INV-42\n" +
                "Date: 2026-07-17 AD (2083-04-01 BS)\nAmount: 1250",
            text
        )
    }
}

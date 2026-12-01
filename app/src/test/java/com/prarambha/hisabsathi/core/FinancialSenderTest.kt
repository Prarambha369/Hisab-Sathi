package com.prarambha.hisabsathi.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialSenderTest {

    @Test
    fun `Nepali bank and wallet sender IDs are kept`() {
        listOf("RBB_ALERT", "NICA_ALERT", "NBL_Alert", "eSewa", "KHALTI", "CITIZENS", "31001")
            .forEach { assertTrue(it, FinancialSender.isPotentialFinancialSender(it)) }
    }

    @Test
    fun `phone numbers and telecom operators are not`() {
        listOf("9841234567", "+9779812345678", "NTC", "Ncell", "NCELL_INFO", "SmartCell", "", "  ", "123")
            .forEach { assertFalse(it, FinancialSender.isPotentialFinancialSender(it)) }
    }
}

package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import com.prarambha.parser.core.test.ExpectedTransaction
import com.prarambha.parser.core.test.ParserTestCase
import com.prarambha.parser.core.test.ParserTestUtils
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.math.BigDecimal

/**
 * Parsers built from alerts customers posted publicly. Each message is the real alert as posted
 * (the poster already masked it); the only change is noted per case.
 */
class PublicSampleParsersTest {

    @TestFactory
    fun `Kumari Bank`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = KumariBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Credit - r/technepal 1aqlxt8",
                // The poster wrote the amount as "x"; 2,500.00 stands in for it.
                message = "A/C 0#1234 Credited by NPR 2,500.00 on 12/02/2024 12:33:21, Firstname Lastname Kumari Bank",
                sender = "KUMARI_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("2500.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "Firstname Lastname", accountLast4 = "1234"
                )
            ),
            ParserTestCase(
                name = "Remarks mentioning a debit don't flip a credit",
                // Same alert shape as the real sample; only the remarks differ.
                message = "A/C 0#1234 Credited by NPR 500.00 on 12/02/2024 12:33:21, Refund of amount Debited by NPR 500 Kumari Bank",
                sender = "KUMARI_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("500.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "Refund of amount Debited by NPR 500", accountLast4 = "1234"
                )
            ),
            ParserTestCase(
                name = "OTP is not a transaction",
                message = "Your Kumari Bank OTP is 123456. Do not share it with anyone.",
                sender = "KUMARI_ALERT",
                shouldParse = false
            )
        ),
        handleCases = listOf("KUMARI_ALERT" to true, "KumariBank" to true, "KBL_ALERT" to true, "NMB_ALERT" to false)
    )
}

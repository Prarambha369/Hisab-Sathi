package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import com.prarambha.parser.core.test.ExpectedTransaction
import com.prarambha.parser.core.test.ParserTestCase
import com.prarambha.parser.core.test.ParserTestUtils
import com.prarambha.parser.core.test.SimpleTestCase
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.math.BigDecimal

/**
 * NIC Asia, Global IME, Prabhu, Nepal Bank and NIMB.
 *
 * Every message is a real alert as published (already masked) in open-source Nepali trackers:
 * charitraa/Hisab test fixtures, yonkorabi1/Personal-Expense-Tracker, upstream PennyWise's
 * NepalBankParserTest and PennyWise issue #206. Names are replaced with NAME; nothing is invented.
 */
class NewNepaliBankParsersTest {

    @TestFactory
    fun `NIC Asia`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = NicAsiaBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit - eSewa load",
                message = "Your 014###95001 has been Debited by NPR 880.00 on 05/06/2026 12:24:33, Remarks: LoadeSewa/369731262. Survey: https://bit.ly/42utwDR ,Help us improve!. NIC ASIA BANK",
                sender = "NICA_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("880.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "eSewa Load", accountLast4 = "5001", reference = "369731262"
                )
            ),
            ParserTestCase(
                name = "QR receipt",
                message = "Rs. 75.00 received from 976****895 for RRN:793002064520 on 2026-07-12 07:22:02 Download MoBank- http://bit.ly/MoBank4 Thank You NIC ASIA BANK",
                sender = "NICA_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("75.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "QR Payment Received", reference = "793002064520"
                )
            ),
            ParserTestCase(
                name = "Debit - Khalti load written as one word",
                message = "Your 014###95001 has been Debited by NPR 1,250.00 on 05/06/2026 12:24:33, Remarks: KhaltiLoad/369731263. NIC ASIA BANK",
                sender = "NICA_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("1250.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "Khalti Load", accountLast4 = "5001", reference = "369731263"
                )
            ),
            ParserTestCase(
                name = "OTP is ignored",
                message = "Your OTP for NIC ASIA mobile banking is 123456. Do not share.",
                sender = "NICA_ALERT",
                shouldParse = false
            )
        ),
        handleCases = listOf("NICA_ALERT" to true, "NIC_ALERT" to true, "NIC_ASIA" to true, "NABIL_ALERT" to false)
    )

    @TestFactory
    fun `Global IME`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = GlobalImeBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Credit - Fonepay IBFT",
                message = "Dear user, Your account ##8155 is credited by NPR 8840 on 2026-06-26 13:35:41 by:FonePay:IBFT:1643394289",
                sender = "GBIME_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("8840"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "Fonepay IBFT", accountLast4 = "8155", reference = "1643394289"
                )
            ),
            ParserTestCase(
                name = "Payment to eSewa",
                message = "Payment successful to eSewa with amount 1,000.00 and remarks MOS/eSewa/98XXXXXX56/chari From a/c : ###8155 Txn ID : F7YDQWVTMYV",
                sender = "GBIME_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("1000.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "eSewa", accountLast4 = "8155", reference = "F7YDQWVTMYV"
                )
            ),
            ParserTestCase(
                name = "Payment to Khalti (multi-line)",
                message = "Payment successful to Khalti with amount 760.00 and remarks MOS/Khalti/98XXXXXX58/taxi\nFrom a/c : ###0779\nTxn ID : YJU54A8F2KX",
                sender = "GBIME_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("760.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "Khalti", accountLast4 = "0779", reference = "YJU54A8F2KX"
                )
            )
        ),
        handleCases = listOf("GBIME_ALERT" to true, "GIBL_ALERT" to true, "GBIME" to true, "IME_PAY" to false)
    )

    @TestFactory
    fun `Prabhu Bank`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = PrabhuBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Deposit - remittance",
                message = "Dear NAME, NPR 3,048.00 has been deposited in your A/C 324###18 on 14/06/2026 20:56:46. Rmk: TECHM/90805531865/IME LTD Thank You ! Prabhu Bank",
                sender = "PRBU_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("3048.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "TECHM", accountLast4 = "18", reference = "90805531865"
                )
            )
        ),
        handleCases = listOf("PRBU_ALERT" to true, "PRABHU_BANK" to true, "PRABHUPAY" to false)
    )

    @TestFactory
    fun `Nepal Bank`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = NepalBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Credit",
                message = "Dear CUSTOMER_NAME,##001 credited NPR 5,000.00 15/06/2026 12:53:44,5345345/1233123",
                sender = "NBL_Alert",
                expected = ExpectedTransaction(
                    amount = BigDecimal("5000.00"), currency = "NPR", type = TransactionType.INCOME,
                    accountLast4 = "001", reference = "5345345/1233123"
                )
            ),
            ParserTestCase(
                name = "Debit - VISA card",
                message = "Dear CUSTOMER_NAME,##001 debited NPR 5,000.00 04/04/2026 12:12:12,42343244@4234234 43432@VISA",
                sender = "NBL_Alert",
                expected = ExpectedTransaction(
                    amount = BigDecimal("5000.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "VISA Transaction", accountLast4 = "001", reference = "42343244@4234234",
                    isFromCard = true
                )
            )
        ),
        handleCases = listOf("NBL_Alert" to true, "NBL_ALERT" to true, "NABIL_ALERT" to false, "NMB_ALERT" to false)
    )

    @TestFactory
    fun `NIMB`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = NimbBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit - standing instruction",
                message = "AC#036XXXXX5868 Dr by NPR 5000 on 10Mar26 22:34:26 - SI 1301XXXXXXXXX751",
                sender = "NIMB_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("5000"), currency = "NPR", type = TransactionType.EXPENSE,
                    accountLast4 = "5868", reference = "1301XXXXXXXXX751"
                )
            )
        ),
        handleCases = listOf("NIMB_ALERT" to true, "NIBL" to true, "NMB_ALERT" to false)
    )

    @TestFactory
    fun `eSewa merchant QR receipt and factory routing`(): List<DynamicTest> =
        ParserTestUtils.runTestSuite(
            parser = EsewaParser(),
            testCases = listOf(
                ParserTestCase(
                    name = "eSewa_Alert QR received",
                    message = "Rs. 60.00 received From 98XXXXXX26 for RRN 48676344YTk7, Re:bisc/FonepayQR For support, toll-free number: 18102102121",
                    sender = "eSewa_Alert",
                    expected = ExpectedTransaction(
                        amount = BigDecimal("60.00"), currency = "NPR", type = TransactionType.INCOME,
                        merchant = "QR Payment Received", reference = "48676344YTk7"
                    )
                )
            ),
            handleCases = listOf("eSewa_Alert" to true, "eSewaAlert" to true, "ESEWA-ALERT" to true, "eSewa_Promo" to false)
        ) + ParserTestUtils.runFactoryTestSuite(
            listOf(
                SimpleTestCase("NIC Asia Bank", "NICA_ALERT", "NPR", "Your 014###95001 has been Debited by NPR 880.00 on 05/06/2026 12:24:33, Remarks: LoadeSewa/369731262. NIC ASIA BANK"),
                SimpleTestCase("Global IME Bank", "GBIME_ALERT", "NPR", "Dear user, Your account ##8155 is credited by NPR 8840 on 2026-06-26 13:35:41 by:FonePay:IBFT:1643394289"),
                SimpleTestCase("Prabhu Bank", "PRBU_ALERT", "NPR", "Dear NAME, NPR 3,048.00 has been deposited in your A/C 324###18 on 14/06/2026 20:56:46. Rmk: TECHM/90805531865/IME LTD Thank You ! Prabhu Bank"),
                SimpleTestCase("Nepal Bank", "NBL_Alert", "NPR", "Dear CUSTOMER_NAME,##001 credited NPR 5,000.00 15/06/2026 12:53:44,5345345/1233123"),
                SimpleTestCase("Nepal Investment Mega Bank", "NIMB_ALERT", "NPR", "AC#036XXXXX5868 Dr by NPR 5000 on 10Mar26 22:34:26 - SI 1301XXXXXXXXX751"),
                SimpleTestCase("eSewa", "eSewa_Alert", "NPR", "Rs. 60.00 received From 98XXXXXX26 for RRN 48676344YTk7, Re:bisc/FonepayQR For support, toll-free number: 18102102121")
            ),
            "New Nepali parsers via factory"
        )
}

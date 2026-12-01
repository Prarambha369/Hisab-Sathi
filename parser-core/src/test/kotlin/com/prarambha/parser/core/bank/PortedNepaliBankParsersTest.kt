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
 * Citizens, Machhapuchchhre, Standard Chartered Nepal, Nepal SBI, Prime Commercial, Lumbini Bikas and
 * Manjushree Finance, ported from upstream PennyWise (sarim2000/pennywiseai-tracker).
 *
 * Every message is copied verbatim from upstream's parser-core tests (CitizensBankParserTest,
 * MachchhapuchreBankParserTest, StandardCharteredNepalParserTest, NepalSBIBankParserTest,
 * PrimeCommercialBankParserTest, LumbiniBikashBankParserTest, ManjushreeFinanceParserTest), where they were
 * already anonymised. Nothing is invented. Expected values follow this repo's parsers, which differ from
 * upstream in a few places (see each parser's KDoc).
 */
class PortedNepaliBankParsersTest {

    @TestFactory
    fun `Citizens Bank International`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = CitizensBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit - ATM withdrawal",
                message = "Dear CUSTOMER, ###4041 is debited by NPR 5,000.00 on 29/03/2026, Remarks: ATM/459521x2018/CTZW Av Bal: 140270.04. Support Center:01-XXXXXXX",
                sender = "CTZN_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("5000.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "ATM Withdrawal", accountLast4 = "4041", reference = "ATM/459521x2018/CTZW",
                    balance = BigDecimal("140270.04"), isFromCard = false
                )
            ),
            ParserTestCase(
                name = "Credit - connectIPS transfer",
                message = "Dear CUSTOMER, ###4041 is credited by NPR 150,000.00 on 25/03/2026, Remarks: cIPS/NP2603250066636 Av Bal: 153520.04. Support Center:01-XXXXXXX",
                sender = "CTZN_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("150000.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "cIPS", accountLast4 = "4041", reference = "cIPS/NP2603250066636",
                    balance = BigDecimal("153520.04"), isFromCard = false
                )
            ),
            ParserTestCase(
                name = "Debit - VISA POS",
                message = "Dear CUSTOMER, ###4041 is debited by NPR 2,500.00 on 29/03/2026, Remarks: VISA/123456x2018/CTZW Av Bal: 137770.04. Support Center:01-XXXXXXX",
                sender = "CTZN_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("2500.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "VISA Transaction", accountLast4 = "4041", reference = "VISA/123456x2018/CTZW",
                    balance = BigDecimal("137770.04"), isFromCard = true
                )
            )
        ),
        handleCases = listOf("CTZN_ALERT" to true, "CTZN-ALERT" to true, "CTZN" to false)
    )

    @TestFactory
    fun `Machhapuchchhre Bank`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = MachhapuchchhreBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit - withdrawal, remarks cut short",
                message = "Dear CUSTOMER,NPR 3,190.00 Withdrawn from your A/C ###0018 on 29/03/2026 Remarks: medicine,K Available Bal: 20532.09. For app: http://bit.ly/3QZrCFj",
                sender = "MBL_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("3190.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "medicine", accountLast4 = "0018", balance = BigDecimal("20532.09")
                )
            ),
            ParserTestCase(
                name = "Credit - salary, remarks cut short",
                message = "Dear CUSTOMER,NPR 50,000.00 Deposited in your A/C ###0018 on 26/02/2026 Remarks: Salary (Ma Available Bal: 55652.24. For app: http://bit.ly/3QZrCFj",
                sender = "MBL_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("50000.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "Salary", accountLast4 = "0018", balance = BigDecimal("55652.24")
                )
            )
        ),
        handleCases = listOf("MBL_ALERT" to true, "MBL" to false, "NMB_ALERT" to false, "EBL_ALERT" to false)
    )

    @TestFactory
    fun `Standard Chartered Nepal`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = StandardCharteredNepalParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit",
                message = "NPR 95,000.00 has been debited from your account 3301.",
                sender = "SC_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("95000.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    accountLast4 = "3301"
                )
            ),
            ParserTestCase(
                name = "Credit",
                message = "NPR 80,000.00 has been deposited into your account 1234.",
                sender = "SC_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("80000.00"), currency = "NPR", type = TransactionType.INCOME,
                    accountLast4 = "1234"
                )
            ),
            ParserTestCase(
                name = "Debit - ATM",
                message = "NPR 5,000.00 has been debited from your account 3301 at ATM.",
                sender = "SC_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("5000.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "ATM Withdrawal", accountLast4 = "3301"
                )
            )
        ),
        handleCases = listOf("SC_ALERT" to true, "SCBANK" to false, "STANCHART" to false)
    )

    @TestFactory
    fun `Nepal SBI Bank`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = NepalSbiBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Credit - numeric Ref",
                message = "Your A/c XX0673 Credited by NPR 20000.00 on 08-06-2026 16:35:06,Ref: 664406213/. -NSBI\nDownload YONO Nepal SBI by clicking bit.ly/4e0NYk8 for A/c balance.",
                sender = "NSBI_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("20000.00"), currency = "NPR", type = TransactionType.INCOME,
                    accountLast4 = "0673", reference = "664406213"
                )
            ),
            ParserTestCase(
                name = "Debit - named Ref",
                message = "Your A/c XX0673 Debited by NPR 400000.00 on 08-06-2026 12:49:04,Ref: MERCHANT NAME. -NSBI\nDownload YONO Nepal SBI by clicking bit.ly/4e0NYk8 for A/c balance.",
                sender = "NSBI_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("400000.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "MERCHANT NAME", accountLast4 = "0673"
                )
            )
        ),
        handleCases = listOf("NSBI_ALERT" to true, "NSBI" to false, "SBL_ALERT" to false)
    )

    @TestFactory
    fun `Prime Commercial Bank`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = PrimeCommercialBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit - phone number remark",
                message = "Dear Customer, NPR 1,234.50 is withdrawn from A/C XXX#1234 on 01/01/2026 05:55. Rmk: 9812345678. Good Baln: NPR 321.45",
                sender = "PCBLNPKA",
                expected = ExpectedTransaction(
                    amount = BigDecimal("1234.50"), currency = "NPR", type = TransactionType.EXPENSE,
                    accountLast4 = "1234", balance = BigDecimal("321.45")
                )
            ),
            ParserTestCase(
                name = "Credit - cash deposit",
                message = "Dear Customer, NPR 9,876.00 is deposited in A/C XXX#5678 on 01/01/2026 05:55. Rmk: CASHDEP. Good Baln: NPR 54321.123.",
                sender = "PRIME_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("9876.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "CASHDEP", accountLast4 = "5678"
                )
            )
        ),
        handleCases = listOf(
            "PCBLNPKA" to true, "PRIME_ALERT" to true, "PRIME" to true, "AD-PRIME-ALERT" to true,
            "PRIMELIFE" to false, "UNKNOWN" to false
        )
    )

    @TestFactory
    fun `Lumbini Bikas Bank`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = LumbiniBikasBankParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit - eSewa load",
                message = "Dear Customer, NPR 1,199.00 has been withdrawn from your A/C 050######4545 on 28/04/2026 16:40. Remarks: 9841XXXXXXX Load eSewa;8234454",
                sender = "LBBL_SMART",
                expected = ExpectedTransaction(
                    amount = BigDecimal("1199.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "eSewa Load", accountLast4 = "4545", reference = "8234454"
                )
            ),
            ParserTestCase(
                name = "Credit - interest",
                message = "Dear Customer, NPR 15,000.00 has been deposited in your A/C 050#####4545 on 29/3/2026 16:31. Remarks: Int Paid 34234;345454",
                sender = "LBBL_SMART",
                expected = ExpectedTransaction(
                    amount = BigDecimal("15000.00"), currency = "NPR", type = TransactionType.INCOME,
                    merchant = "Int Paid 34234", accountLast4 = "4545", reference = "345454"
                )
            )
        ),
        handleCases = listOf("LBBL_SMART" to true, "LBBL" to false, "EBL_ALERT" to false)
    )

    @TestFactory
    fun `Manjushree Finance`(): List<DynamicTest> = ParserTestUtils.runTestSuite(
        parser = ManjushreeFinanceParser(),
        testCases = listOf(
            ParserTestCase(
                name = "Debit - IBFT transfer",
                message = "Your A/C ##0168658000001, has been debited by NPR 15,000.00 on 01/04/2026 10:27,Remarks:9800000000~2309320,IBFT,transfer FIRST LAST~RBB\nManjushree Finance",
                sender = "MFL_ALERT",
                expected = ExpectedTransaction(
                    amount = BigDecimal("15000.00"), currency = "NPR", type = TransactionType.EXPENSE,
                    merchant = "FIRST LAST", accountLast4 = "0001", reference = "9800000000~2309320"
                )
            )
        ),
        handleCases = listOf("MFL_ALERT" to true, "MFL" to true, "MANJUSHREE" to true, "UNKNOWN" to false)
    )

    @TestFactory
    fun `factory routes the ported senders`(): List<DynamicTest> = ParserTestUtils.runFactoryTestSuite(
        listOf(
            SimpleTestCase("Citizens Bank International", "CTZN_ALERT", "NPR", "Dear CUSTOMER, ###4041 is debited by NPR 5,000.00 on 29/03/2026, Remarks: ATM/459521x2018/CTZW Av Bal: 140270.04. Support Center:01-XXXXXXX"),
            SimpleTestCase("Machhapuchchhre Bank", "MBL_ALERT", "NPR", "Dear CUSTOMER,NPR 3,190.00 Withdrawn from your A/C ###0018 on 29/03/2026 Remarks: medicine,K Available Bal: 20532.09. For app: http://bit.ly/3QZrCFj"),
            SimpleTestCase("Standard Chartered Bank Nepal", "SC_ALERT", "NPR", "NPR 95,000.00 has been debited from your account 3301."),
            SimpleTestCase("Nepal SBI Bank", "NSBI_ALERT", "NPR", "Your A/c XX0673 Credited by NPR 20000.00 on 08-06-2026 16:35:06,Ref: 664406213/. -NSBI\nDownload YONO Nepal SBI by clicking bit.ly/4e0NYk8 for A/c balance."),
            SimpleTestCase("Prime Commercial Bank", "PCBLNPKA", "NPR", "Dear Customer, NPR 1,234.50 is withdrawn from A/C XXX#1234 on 01/01/2026 05:55. Rmk: 9812345678. Good Baln: NPR 321.45"),
            SimpleTestCase("Prime Commercial Bank", "PRIME_ALERT", "NPR", "Dear Customer, NPR 9,876.00 is deposited in A/C XXX#5678 on 01/01/2026 05:55. Rmk: CASHDEP. Good Baln: NPR 54321.123."),
            SimpleTestCase("Lumbini Bikas Bank", "LBBL_SMART", "NPR", "Dear Customer, NPR 1,199.00 has been withdrawn from your A/C 050######4545 on 28/04/2026 16:40. Remarks: 9841XXXXXXX Load eSewa;8234454"),
            SimpleTestCase("Manjushree Finance", "MFL_ALERT", "NPR", "Your A/C ##0168658000001, has been debited by NPR 15,000.00 on 01/04/2026 10:27,Remarks:9800000000~2309320,IBFT,transfer FIRST LAST~RBB\nManjushree Finance"),
            SimpleTestCase("Manjushree Finance", "MFL", "NPR", "Your A/C ##0168658000001, has been debited by NPR 15,000.00 on 01/04/2026 10:27,Remarks:9800000000~2309320,IBFT,transfer FIRST LAST~RBB\nManjushree Finance")
        ),
        "Ported Nepali parsers via factory"
    )
}

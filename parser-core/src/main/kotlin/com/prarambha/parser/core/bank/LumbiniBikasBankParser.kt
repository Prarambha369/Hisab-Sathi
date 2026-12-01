package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Lumbini Bikas Bank (development bank).
 *
 * Ported from upstream PennyWise (sarim2000/pennywiseai-tracker, PR #562, `LumbiniBikashBankParser`). Formats come
 * from the anonymised alerts in its `parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/LumbiniBikashBankParserTest.kt`
 * (sender LBBL_SMART):
 * - "Dear Customer, NPR 1,199.00 has been withdrawn from your A/C 050######4545 on 28/04/2026 16:40. Remarks: 9841XXXXXXX Load eSewa;8234454"
 * - "Dear Customer, NPR 15,000.00 has been deposited in your A/C 050#####4545 on 29/3/2026 16:31. Remarks: Int Paid 34234;345454"
 *
 * Remarks are "<text>;<transaction id>": the text gives the merchant and the number after ";" the reference.
 */
class LumbiniBikasBankParser : BankParser() {

    override fun getBankName() = "Lumbini Bikas Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.matches(Regex("""^LBBL[_-]?SMART$""")) || s.contains("LUMBINIBIKAS")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""has\s+been\s+(withdrawn\s+from|deposited\s+in)""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("withdrawn from") -> TransactionType.EXPENSE
            lower.contains("deposited in") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""A/C\s+([0-9#Xx*]{4,})""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? =
        NepaliSms.after(Regex("""Remarks:\s*([^;\n]+)""", RegexOption.IGNORE_CASE), message)
            ?.let(NepaliSms::merchantFromRemarks)

    override fun extractReference(message: String): String? =
        Regex("""Remarks:[^;\n]*;\s*([0-9A-Za-z]+)""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)

    override fun extractBalance(message: String): BigDecimal? = null
}

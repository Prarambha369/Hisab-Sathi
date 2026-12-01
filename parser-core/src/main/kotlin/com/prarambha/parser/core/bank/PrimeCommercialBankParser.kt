package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Prime Commercial Bank.
 *
 * Ported from upstream PennyWise (sarim2000/pennywiseai-tracker, commit dd0280d1). Formats come from the anonymised
 * alerts in its `parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/PrimeCommercialBankParserTest.kt`
 * (senders PCBLNPKA and PRIME_ALERT):
 * - "Dear Customer, NPR 1,234.50 is withdrawn from A/C XXX#1234 on 01/01/2026 05:55. Rmk: 9812345678. Good Baln: NPR 321.45"
 * - "Dear Customer, NPR 9,876.00 is deposited in A/C XXX#5678 on 01/01/2026 05:55. Rmk: CASHDEP. Good Baln: NPR 54321.123."
 *
 * Unlike upstream, the date isn't used as a reference (the alert has no transaction ID) and a bare phone number
 * in "Rmk:" isn't used as a merchant. Upstream matched any sender containing "PRIME"; this one is anchored so
 * that e.g. Prime Life Insurance isn't caught.
 */
class PrimeCommercialBankParser : BankParser() {

    override fun getBankName() = "Prime Commercial Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase().replace("-", "_")
        return s.contains("PCBLNPKA") ||
            s.matches(Regex("""^([A-Z]{2}_)?PRIME(_ALERT)?$""")) ||
            s.contains("PRIMEBANK") || s.contains("PRIMECOMMERCIAL")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""is\s+(withdrawn\s+from|deposited\s+in)\s+A/C""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("withdrawn") -> TransactionType.EXPENSE
            lower.contains("deposited") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""A/C\s+([0-9#Xx*]{4,})""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? =
        Regex("""Rmk:\s*([^.\n]+)""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)?.trim()
            ?.let(NepaliSms::merchantFromRemarks)

    override fun extractReference(message: String): String? = null

    override fun extractBalance(message: String): BigDecimal? =
        Regex("""Good\s+Baln:\s*NPR\s*([0-9,]+(?:\.\d{1,2})?)(?!\d)(?!\.\d)""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()
}

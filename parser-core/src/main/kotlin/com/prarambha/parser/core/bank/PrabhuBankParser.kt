package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Prabhu Bank (Nepal).
 *
 * Format from a real alert published in an open-source Nepali expense tracker (sender PRBU_ALERT):
 * "Dear NAME, NPR 3,048.00 has been deposited in your A/C 324###18 on 14/06/2026 20:56:46. Rmk: TECHM/90805531865/IME LTD Thank You ! Prabhu Bank"
 * Only deposits have been seen; withdrawals are read from the matching "withdrawn/debited from" wording.
 */
class PrabhuBankParser : BankParser() {

    override fun getBankName() = "Prabhu Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.matches(Regex("""^PRBU[_-]?(ALERT)?$""")) || s.contains("PRABHUBANK") || s.matches(Regex("""^PRABHU[_-]?(BANK|ALERT)$"""))
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""has\s+been\s+(deposited|credited|withdrawn|debited)""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("has been deposited") || lower.contains("has been credited") -> TransactionType.INCOME
            lower.contains("has been withdrawn") || lower.contains("has been debited") -> TransactionType.EXPENSE
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""A/C\s+([0-9#Xx*]{3,})""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? =
        NepaliSms.after(Regex("""Rmk:\s*(.+?)(?:\s+Thank\s+You|$)""", RegexOption.IGNORE_CASE), message)
            ?.let(NepaliSms::merchantFromRemarks)

    override fun extractReference(message: String): String? =
        Regex("""Rmk:\s*[^/]*/(\d{6,})""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)
}

package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Nepal SBI Bank.
 *
 * Ported from upstream PennyWise (sarim2000/pennywiseai-tracker, PR #562, `NepalSBIBankParser`). Formats come from
 * the anonymised alerts in its `parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/NepalSBIBankParserTest.kt`
 * (sender NSBI_ALERT):
 * - "Your A/c XX0673 Credited by NPR 20000.00 on 08-06-2026 16:35:06,Ref: 664406213/. -NSBI\nDownload YONO Nepal SBI ..."
 * - "Your A/c XX0673 Debited by NPR 400000.00 on 08-06-2026 12:49:04,Ref: MERCHANT NAME. -NSBI\nDownload YONO Nepal SBI ..."
 *
 * "Ref:" holds either a transaction number or the counterparty's name; a value with letters is the merchant,
 * one with digits the reference.
 */
class NepalSbiBankParser : BankParser() {

    override fun getBankName() = "Nepal SBI Bank"

    override fun canHandle(sender: String): Boolean =
        sender.uppercase().matches(Regex("""^NSBI[_-]?ALERT$"""))

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""\b(debited|credited)\s+by\s+NPR""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("debited by") -> TransactionType.EXPENSE
            lower.contains("credited by") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""A/c\s+([0-9#Xx*]{4,})""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    private fun ref(message: String): String? =
        Regex("""Ref:\s*([^.,\n]+)""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.trim()?.trimEnd('/')?.trim()?.takeIf { it.isNotEmpty() }

    override fun extractMerchant(message: String, sender: String): String? {
        val value = ref(message) ?: return null
        if (Regex("""\bATM\b""", RegexOption.IGNORE_CASE).containsMatchIn(value)) return "ATM Withdrawal"
        return value.takeIf { it.length >= 3 && it.any(Char::isLetter) }
    }

    override fun extractReference(message: String): String? = ref(message)?.takeIf { it.any(Char::isDigit) }

    // The alert sends users to the YONO app for the balance; it never states one.
    override fun extractBalance(message: String): BigDecimal? = null
}

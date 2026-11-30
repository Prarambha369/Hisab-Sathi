package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Nepal Bank Limited.
 *
 * Formats from upstream PennyWise's NepalBankParser fixtures (sender NBL_Alert):
 * - "Dear NAME,##001 credited NPR 5,000.00 15/06/2026 12:53:44,5345345/1233123"
 * - "Dear NAME,##001 debited NPR 5,000.00 04/04/2026 12:12:12,42343244@4234234 43432@VISA"
 */
class NepalBankParser : BankParser() {

    override fun getBankName() = "Nepal Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.matches(Regex("""^NBL[_-]?ALERT$""")) || s.contains("NEPALBANK")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""\b(debited|credited)\s+NPR""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("debited npr") -> TransactionType.EXPENSE
            lower.contains("credited npr") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""#+(\d{3,})""").find(message)?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? =
        if (message.contains("visa", ignoreCase = true)) "VISA Transaction" else null

    override fun extractReference(message: String): String? =
        Regex("""\d{2}:\d{2}:\d{2},\s*([^,\s]+)""").find(message)?.groupValues?.get(1)

    override fun detectIsCard(message: String): Boolean =
        message.contains("@VISA", ignoreCase = true) || super.detectIsCard(message)
}

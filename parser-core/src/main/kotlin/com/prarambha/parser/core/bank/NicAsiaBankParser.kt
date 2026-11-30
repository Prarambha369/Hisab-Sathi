package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * NIC Asia Bank (Nepal).
 *
 * Formats from real alerts published in open-source Nepali expense trackers (sender NICA_ALERT):
 * - "Your 014###95001 has been Debited by NPR 880.00 on 05/06/2026 12:24:33, Remarks: LoadeSewa/369731262. ... NIC ASIA BANK"
 * - "Rs. 75.00 received from 976****895 for RRN:793002064520 on 2026-07-12 07:22:02 ... NIC ASIA BANK" (QR)
 */
class NicAsiaBankParser : BankParser() {

    override fun getBankName() = "NIC Asia Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.matches(Regex("""^NICA?[_-]?(ALERT|ASIA)$""")) || s.contains("NICASIA")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""has\s+been\s+(debited|credited)""", RegexOption.IGNORE_CASE).containsMatchIn(message) ||
            Regex("""received\s+from\s+.*\bRRN""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("has been debited") -> TransactionType.EXPENSE
            lower.contains("has been credited") || lower.contains("received from") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""Your\s+([0-9#Xx*]{4,})\s+has\s+been""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? {
        NepaliSms.after(Regex("""Remarks:\s*([^.]+)""", RegexOption.IGNORE_CASE), message)
            ?.let(NepaliSms::merchantFromRemarks)?.let { return it }
        if (Regex("""\bRRN""").containsMatchIn(message)) return "QR Payment Received"
        return null
    }

    override fun extractReference(message: String): String? =
        Regex("""RRN[:\s]*([0-9A-Za-z]+)""").find(message)?.groupValues?.get(1)
            ?: Regex("""Remarks:\s*[^/]*/(\d{6,})""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)
}

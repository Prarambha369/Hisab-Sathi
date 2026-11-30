package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Global IME Bank (Nepal).
 *
 * Formats from real alerts published in open-source Nepali expense trackers (sender GBIME_ALERT):
 * - "Dear user, Your account ##8155 is credited by NPR 8840 on 2026-06-26 13:35:41 by:FonePay:IBFT:1643394289"
 * - "Payment successful to eSewa with amount 1,000.00 and remarks MOS/eSewa/98XXXXXX56/chari From a/c : ###8155 Txn ID : F7YDQWVTMYV"
 */
class GlobalImeBankParser : BankParser() {

    override fun getBankName() = "Global IME Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.matches(Regex("""^(GBIME|GIBL)[_-]?(ALERT)?$""")) || s.contains("GLOBALIME")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""\bis\s+(debited|credited)\s+by""", RegexOption.IGNORE_CASE).containsMatchIn(message) ||
            lower.contains("payment successful to")
    }

    override fun extractAmount(message: String): BigDecimal? =
        Regex("""with\s+amount\s+([0-9][0-9,]*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()
            ?: NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("is debited by") || lower.contains("payment successful to") -> TransactionType.EXPENSE
            lower.contains("is credited by") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        (Regex("""account\s+([#Xx*0-9]{3,})""", RegexOption.IGNORE_CASE).find(message)
            ?: Regex("""From\s+a/c\s*:\s*([#Xx*0-9]{3,})""", RegexOption.IGNORE_CASE).find(message))
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? {
        Regex("""Payment\s+successful\s+to\s+(.+?)\s+with\s+amount""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.trim()?.let { return it }
        NepaliSms.after(Regex("""\bby:\s*([^\s]+)""", RegexOption.IGNORE_CASE), message)
            ?.let { return NepaliSms.merchantFromRemarks(it.replace(':', '/')) }
        return null
    }

    override fun extractReference(message: String): String? =
        Regex("""Txn\s+ID\s*:\s*([0-9A-Za-z]+)""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)
            ?: Regex("""by:[A-Za-z]+:[A-Za-z]+:(\d+)""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)
}

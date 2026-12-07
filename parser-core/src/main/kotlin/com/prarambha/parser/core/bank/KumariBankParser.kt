package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Kumari Bank.
 *
 * Format from a real alert a customer posted, already masked, on r/technepal
 * (https://www.reddit.com/r/technepal/comments/1aqlxt8/, February 2024):
 * "A/C 0#1234 Credited by NPR x on 12/02/2024 12:33:21, Firstname Lastname Kumari Bank"
 * The text after the time is the counterparty or remarks. Only a credit has been seen; debits
 * are read from the matching "Debited by" wording. The sender ID isn't known yet, so any sender
 * containing KUMARI, or starting with KBL_, is accepted.
 */
class KumariBankParser : BankParser() {

    override fun getBankName() = "Kumari Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.contains("KUMARI") || s.startsWith("KBL_") || s.startsWith("KBL-")
    }

    private val alert = Regex(
        """A/C\s*([0-9Xx*#]+)\s+(Credited|Debited)\s+by\s+NPR\s*[0-9][0-9,]*(?:\.\d{1,2})?\s+on\s+[0-9/\-]+\s+[0-9:]+\s*,?\s*(.*?)\s*(?:-?\s*Kumari\s+Bank.*)?$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""\b(Credited|Debited)\s+by\s+NPR""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    /** Direction from the alert's own clause, so words in the remarks can't flip it. */
    override fun extractTransactionType(message: String): TransactionType? {
        val clause = alert.find(message)?.groupValues?.get(2)
            ?: Regex("""\b(Credited|Debited)\s+by\s+NPR""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)
        return when (clause?.lowercase()) {
            "debited" -> TransactionType.EXPENSE
            "credited" -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        alert.find(message)?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? =
        alert.find(message)?.groupValues?.get(3)?.trim()?.trimEnd(',', '.')
            ?.takeIf { it.isNotBlank() }
            ?.let { NepaliSms.merchantFromRemarks(it) ?: it }

    override fun extractReference(message: String): String? = null
}

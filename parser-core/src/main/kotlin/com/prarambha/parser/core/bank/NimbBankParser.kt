package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Nepal Investment Mega Bank (NIMB).
 *
 * Format from a user-reported alert (upstream PennyWise issue #206), matching the "AC#... Dr by NPR"
 * shape another Nepali tracker documents:
 * "AC#036XXXXX5868 Dr by NPR 5000 on 10Mar26 22:34:26 - SI 1301XXXXXXXXX751"
 * The sender ID hasn't been confirmed; any sender containing NIMB or NIBL is accepted.
 */
class NimbBankParser : BankParser() {

    override fun getBankName() = "Nepal Investment Mega Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.contains("NIMB") || s.contains("NIBL")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""\b(Dr|Cr)\s+by\s+NPR""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? = when {
        Regex("""\bDr\s+by""", RegexOption.IGNORE_CASE).containsMatchIn(message) -> TransactionType.EXPENSE
        Regex("""\bCr\s+by""", RegexOption.IGNORE_CASE).containsMatchIn(message) -> TransactionType.INCOME
        else -> null
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""AC#\s*([0-9Xx*#]{4,})""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? = null

    override fun extractReference(message: String): String? =
        Regex("""\s-\s+[A-Z]{1,4}\s+([0-9Xx]{6,})""").find(message)?.groupValues?.get(1)
}

package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Standard Chartered Bank Nepal.
 *
 * Ported from upstream PennyWise (sarim2000/pennywiseai-tracker, PR #562). Formats come from the samples in its
 * `parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/StandardCharteredNepalParserTest.kt` (sender SC_ALERT):
 * - "NPR 95,000.00 has been debited from your account 3301."
 * - "NPR 80,000.00 has been deposited into your account 1234."
 * - "NPR 5,000.00 has been debited from your account 3301 at ATM."
 *
 * These samples are short (no date, remarks, reference or balance) and upstream doesn't say where they came from,
 * so treat the format as unconfirmed until a user shares a full alert.
 */
class StandardCharteredNepalParser : BankParser() {

    override fun getBankName() = "Standard Chartered Bank Nepal"

    override fun canHandle(sender: String): Boolean =
        sender.uppercase().matches(Regex("""^SC[_-]ALERT$"""))

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""has\s+been\s+(debited\s+from|deposited\s+into)""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("debited from") -> TransactionType.EXPENSE
            lower.contains("deposited into") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""your\s+account\s+([0-9#Xx*]{4,})""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? = when {
        Regex("""\bat\s+ATM\b""", RegexOption.IGNORE_CASE).containsMatchIn(message) -> "ATM Withdrawal"
        Regex("""\bVISA\b""", RegexOption.IGNORE_CASE).containsMatchIn(message) -> "VISA Transaction"
        else -> null
    }

    override fun extractReference(message: String): String? = null

    override fun extractBalance(message: String): BigDecimal? = null
}

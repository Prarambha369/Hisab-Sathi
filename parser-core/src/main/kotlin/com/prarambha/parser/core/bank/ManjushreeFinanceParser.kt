package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Manjushree Finance (finance company).
 *
 * Ported from upstream PennyWise (sarim2000/pennywiseai-tracker, commits 54be9abb/6af222dd, originally from Cashiro).
 * The format comes from the anonymised alert in its
 * `parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/ManjushreeFinanceParserTest.kt` (sender MFL_ALERT):
 * - "Your A/C ##0168658000001, has been debited by NPR 15,000.00 on 01/04/2026 10:27,Remarks:9800000000~2309320,IBFT,transfer FIRST LAST~RBB\nManjushree Finance"
 *
 * Only this one debit sample exists; credits use the matching "credited"/"deposited" wording.
 */
class ManjushreeFinanceParser : BankParser() {

    override fun getBankName() = "Manjushree Finance"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s == "MFL" || s.matches(Regex("""^MFL[_-]ALERT$""")) || s.contains("MANJUSHREE")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""has\s+been\s+(debited|credited|deposited)""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("debited") -> TransactionType.EXPENSE
            lower.contains("credited") || lower.contains("deposited") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""A/C\s+([0-9#Xx*]{4,})""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? =
        Regex("""transfer\s+([^,~\n]+)""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.length >= 3 && it.any(Char::isLetter) }

    override fun extractReference(message: String): String? =
        Regex("""Remarks:\s*([^,\n]+)""", RegexOption.IGNORE_CASE).find(message)?.groupValues?.get(1)?.trim()

    override fun extractBalance(message: String): BigDecimal? = null
}

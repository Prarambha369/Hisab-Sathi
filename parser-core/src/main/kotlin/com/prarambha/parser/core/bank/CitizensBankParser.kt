package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Citizens Bank International.
 *
 * Ported from upstream PennyWise (sarim2000/pennywiseai-tracker, PR #562). Formats come from the
 * anonymised alerts in its `parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/CitizensBankParserTest.kt`
 * (sender CTZN_ALERT):
 * - "Dear CUSTOMER, ###4041 is debited by NPR 5,000.00 on 29/03/2026, Remarks: ATM/459521x2018/CTZW Av Bal: 140270.04. ..."
 * - "Dear CUSTOMER, ###4041 is credited by NPR 150,000.00 on 25/03/2026, Remarks: cIPS/NP2603250066636 Av Bal: 153520.04. ..."
 */
class CitizensBankParser : BankParser() {

    override fun getBankName() = "Citizens Bank International"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.matches(Regex("""^CTZN[_-]?ALERT$""")) || s.contains("CITIZENSBANK")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""is\s+(debited|credited)\s+by""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("is debited") -> TransactionType.EXPENSE
            lower.contains("is credited") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""#+(\d{3,})""").find(message)?.groupValues?.get(1)?.let(NepaliSms::last4)

    private fun remarks(message: String): String? =
        NepaliSms.after(Regex("""Remarks:\s*(.+?)(?:\s+Av\s+Bal\s*:|$)""", RegexOption.IGNORE_CASE), message)

    override fun extractMerchant(message: String, sender: String): String? {
        val raw = remarks(message) ?: return null
        val upper = raw.uppercase()
        return when {
            upper.startsWith("ATM") -> "ATM Withdrawal"
            upper.startsWith("VISA") -> "VISA Transaction"
            else -> NepaliSms.merchantFromRemarks(raw)
        }
    }

    override fun extractReference(message: String): String? = remarks(message)

    override fun extractBalance(message: String): BigDecimal? =
        Regex("""Av\s+Bal\s*:\s*([0-9,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()

    override fun detectIsCard(message: String): Boolean =
        remarks(message)?.uppercase()?.startsWith("VISA") == true || super.detectIsCard(message)
}

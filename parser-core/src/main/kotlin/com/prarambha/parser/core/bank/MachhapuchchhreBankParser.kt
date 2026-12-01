package com.prarambha.parser.core.bank

import com.prarambha.parser.core.TransactionType
import java.math.BigDecimal

/**
 * Machhapuchchhre Bank.
 *
 * Ported from upstream PennyWise (sarim2000/pennywiseai-tracker, PR #562, `MachchhapuchreBankParser`). Formats come
 * from the anonymised alerts in its `parser-core/src/test/kotlin/com/pennywiseai/parser/core/bank/MachchhapuchreBankParserTest.kt`
 * (sender MBL_ALERT):
 * - "Dear CUSTOMER,NPR 3,190.00 Withdrawn from your A/C ###0018 on 29/03/2026 Remarks: medicine,K Available Bal: 20532.09. ..."
 * - "Dear CUSTOMER,NPR 50,000.00 Deposited in your A/C ###0018 on 26/02/2026 Remarks: Salary (Ma Available Bal: 55652.24. ..."
 *
 * The bank cuts remarks short ("medicine,K", "Salary (Ma"), so the merchant is the part before the cut.
 * The alerts carry no transaction ID, so no reference is extracted.
 */
class MachhapuchchhreBankParser : BankParser() {

    override fun getBankName() = "Machhapuchchhre Bank"

    override fun canHandle(sender: String): Boolean {
        val s = sender.uppercase()
        return s.matches(Regex("""^MBL[_-]?ALERT$""")) || s.contains("MACHHAPUCHCHHRE")
    }

    override fun isTransactionMessage(message: String): Boolean {
        val lower = message.lowercase()
        if (lower.contains("otp") || lower.contains("verification code")) return false
        return Regex("""(withdrawn\s+from|deposited\s+in)\s+your""", RegexOption.IGNORE_CASE).containsMatchIn(message)
    }

    override fun extractAmount(message: String): BigDecimal? = NepaliSms.amount(message)

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("withdrawn from") -> TransactionType.EXPENSE
            lower.contains("deposited in") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractAccountLast4(message: String): String? =
        Regex("""A/C\s+([0-9#Xx*]{4,})""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.let(NepaliSms::last4)

    override fun extractMerchant(message: String, sender: String): String? {
        val raw = NepaliSms.after(
            Regex("""Remarks:\s*(.+?)(?:\s+Available\s+Bal\s*:|$)""", RegexOption.IGNORE_CASE), message
        ) ?: return null
        val head = raw.substringBefore(',').replace(Regex("""\s*\([^)]*$"""), "").trim()
        return NepaliSms.merchantFromRemarks(head)
    }

    override fun extractReference(message: String): String? = null

    override fun extractBalance(message: String): BigDecimal? =
        Regex("""Available\s+Bal\s*:\s*([0-9,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE).find(message)
            ?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()
}

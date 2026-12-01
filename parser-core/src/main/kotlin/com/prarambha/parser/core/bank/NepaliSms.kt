package com.prarambha.parser.core.bank

import java.math.BigDecimal

/** Small helpers shared by the Nepali bank parsers (amounts, masked accounts, remarks). */
internal object NepaliSms {

    /** "NPR 1,000.00", "NPR 8840", "Rs. 75.00", "रु 500". */
    private val AMOUNT = Regex("""(?:NPR|Rs\.?|रु\.?)\s*([0-9][0-9,]*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

    fun amount(message: String): BigDecimal? =
        AMOUNT.find(message)?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()

    /** Last digits of a masked account like "014###95001", "##8155", "324###18", "036XXXXX5868". */
    fun last4(masked: String): String? {
        val digits = masked.substringAfterLast('#').substringAfterLast('X').substringAfterLast('x')
            .filter(Char::isDigit)
        val all = masked.filter(Char::isDigit)
        // Digits after the last mask are the real ones; "324###18" gives "18", not a made-up "2418".
        val tail = if (digits.length >= 2) digits else all
        return when {
            tail.length >= 4 -> tail.takeLast(4)
            tail.isNotEmpty() -> tail
            else -> null
        }
    }

    /** Text after a label such as "Remarks:" / "Rmk:", up to the first sentence break. */
    fun after(label: Regex, message: String): String? =
        label.find(message)?.groupValues?.get(1)?.trim()?.trimEnd('.', ',')?.takeIf { it.isNotBlank() }

    /** A readable merchant from a remarks field like "LoadeSewa/369731262" or "TECHM/9080/IME LTD". */
    fun merchantFromRemarks(remarks: String): String? {
        val lower = remarks.lowercase()
        return when {
            lower.contains("loadesewa") || lower.contains("esewaload") || lower.contains("esewa load") ||
                lower.contains("load esewa") -> "eSewa Load"
            lower.contains("khalti load") || lower.contains("khaltiload") || lower.contains("loadkhalti") ||
                lower.contains("load khalti") -> "Khalti Load"
            lower.contains("fonepay") && lower.contains("ibft") -> "Fonepay IBFT"
            lower.contains("fonepay") -> "Fonepay"
            else -> remarks.split('/', '~').firstOrNull()?.trim()?.takeIf { part ->
                part.length >= 3 && part.any(Char::isLetter)
            }
        }
    }
}

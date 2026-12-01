package com.prarambha.hisabsathi.core

/**
 * Decides whether an SMS sender (that no parser handles yet) could be a Nepali bank or wallet, so
 * its transaction-looking messages are kept under Settings → SMS → Unrecognized Bank Messages,
 * where the user can report them. This is how parsers for banks without public samples (RBB,
 * IME Pay, smaller development banks) get real messages.
 *
 * Nepali banks send from alphanumeric IDs ("NABIL_ALERT", "NICA_ALERT", "NBL_Alert") or short
 * codes. Personal phone numbers and the telecom operators' own IDs (recharge/balance notices that
 * also say "received") are never kept.
 */
object FinancialSender {

    private val TELECOM = listOf("NTC", "NCELL", "SMARTCELL", "NAMASTE", "NEPALTELECOM", "UTL", "DISHHOME", "WORLDLINK")

    fun isPotentialFinancialSender(sender: String): Boolean {
        val s = sender.trim().uppercase()
        if (s.isEmpty()) return false
        val compact = s.filter { it.isLetterOrDigit() }
        if (compact.isEmpty()) return false
        if (compact.all(Char::isDigit)) {
            // 4-6 digit short codes can be banks; 7+ digits is a person's phone number.
            return s.none { it == '+' } && compact.length in 4..6
        }
        return TELECOM.none { compact.startsWith(it) }
    }
}

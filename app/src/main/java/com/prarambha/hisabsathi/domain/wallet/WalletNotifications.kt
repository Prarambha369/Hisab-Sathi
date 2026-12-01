package com.prarambha.hisabsathi.domain.wallet

import java.math.BigDecimal

/**
 * Turns a wallet app's notification into the (sender, text) pair the SMS parsers understand.
 *
 * eSewa and Khalti tell customers about most payments with an app notification rather than an
 * SMS, so with the user's permission Hisab Sathi reads those two apps' notifications (nothing else,
 * all on the phone) and feeds them through the existing eSewa/Khalti parsers.
 */
object WalletNotifications {

    /** Package name to the sender ID the matching parser accepts (see EsewaParser/KhaltiParser). */
    val PACKAGES: Map<String, String> = mapOf(
        "com.f1soft.esewa" to "eSewa",
        "com.khalti" to "KHALTI",
    )

    /** Payment notification and its SMS can arrive minutes apart; treat them as one if this close. */
    const val SAME_PAYMENT_WINDOW_MINUTES = 15L

    fun senderFor(packageName: String): String? = PACKAGES[packageName]

    /**
     * Title and body joined into one message. The title often carries the direction ("Payment
     * received") while the body has the amount, so both are kept unless one already contains the other.
     */
    fun compose(title: CharSequence?, text: CharSequence?): String? {
        val t = title?.toString()?.trim().orEmpty()
        val b = text?.toString()?.trim().orEmpty()
        val joined = when {
            t.isEmpty() -> b
            b.isEmpty() -> t
            b.contains(t, ignoreCase = true) -> b
            t.contains(b, ignoreCase = true) -> t
            else -> "$t. $b"
        }
        return joined.takeIf { it.isNotBlank() && it.any(Char::isDigit) }
    }

    /** True when an already-saved transaction (usually from the SMS) is this same payment. */
    fun isSamePayment(
        savedAmount: BigDecimal,
        savedType: String,
        savedBank: String?,
        savedEpochMinutes: Long,
        amount: BigDecimal,
        type: String,
        bank: String?,
        epochMinutes: Long,
    ): Boolean =
        savedAmount.compareTo(amount) == 0 &&
            savedType == type &&
            savedBank.equals(bank, ignoreCase = true) &&
            kotlin.math.abs(savedEpochMinutes - epochMinutes) <= SAME_PAYMENT_WINDOW_MINUTES
}

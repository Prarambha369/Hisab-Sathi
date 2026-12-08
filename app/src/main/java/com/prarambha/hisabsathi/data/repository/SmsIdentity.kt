package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import kotlin.math.abs

/**
 * Tells whether two transactions came from the same SMS, using the original SMS time kept in
 * [TransactionEntity.smsTimestamp].
 *
 * The receiver records the service-centre time; the inbox scan records `DATE_SENT`, the same
 * value, falling back to the receive time (`DATE`) on phones that leave it empty. Those can be
 * a little apart, so times within [SAME_SMS_WINDOW_MS] count as the same SMS (the window the
 * wallet notifications already use for duplicates).
 */
object SmsIdentity {
    const val SAME_SMS_WINDOW_MS = 15 * 60 * 1000L

    /** Unknown times (rows saved before v50, or added by hand) can't tell two SMS apart. */
    fun sameSms(a: Long?, b: Long?): Boolean = a == null || b == null || abs(a - b) <= SAME_SMS_WINDOW_MS

    /** Hash for an SMS whose day-based hash is already taken by another message. */
    fun suffixedHash(hash: String, smsTimestamp: Long) = "$hash-$smsTimestamp"

    /**
     * The hash to save [transaction] under, given the row already holding its hash ([holder]),
     * or null when that row is this same SMS and nothing should be saved.
     */
    fun hashToSave(transaction: TransactionEntity, holder: TransactionEntity?): String? {
        val smsTimestamp = transaction.smsTimestamp
        return when {
            holder == null -> transaction.transactionHash
            smsTimestamp == null || sameSms(holder.smsTimestamp, smsTimestamp) -> null
            else -> suffixedHash(transaction.transactionHash, smsTimestamp)
        }
    }
}

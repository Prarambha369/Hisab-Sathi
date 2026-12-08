package com.prarambha.hisabsathi.worker

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * When a deleted transaction's row (and its hash) can be dropped for good.
 *
 * Deleting a transaction only flags the row, so its hash keeps telling SMS scans to skip that
 * message. Once the SMS is older than anything a scan can read, the hash has no job left. A
 * row is purged when its SMS time (or, for rows without one, its transaction date, which the
 * user may have edited) is older than both [RETENTION_MONTHS] and the start of
 * the full scan window (the configured months, or about ten years for "all time"). Purging
 * anything newer would let the next full scan import the deleted transaction again.
 *
 * Widening the scan window later can still re-read a purged SMS; that is the trade-off for not
 * keeping deleted rows forever.
 */
object DeletedTransactionRetention {
    const val RETENTION_MONTHS = 6L

    fun cutoff(nowMillis: Long, zone: ZoneId, fullScanWindowStartMillis: Long): LocalDateTime {
        val retention = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone).minusMonths(RETENTION_MONTHS)
        val windowStart = LocalDateTime.ofInstant(Instant.ofEpochMilli(fullScanWindowStartMillis), zone)
        return minOf(retention, windowStart)
    }
}

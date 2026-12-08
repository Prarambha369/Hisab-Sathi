package com.prarambha.hisabsathi.worker

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Decides which part of the SMS inbox a scan reads.
 *
 * - **Full scan**: the configured window (N months back to the start of that day, or about
 *   all time). Used for the first scan, after the window grows, for "all time", and when the
 *   user asks for a full rescan in Settings.
 * - **Incremental scan**: everything since the last *completed* scan, and never less than the
 *   last [INCREMENTAL_BUFFER_DAYS] days, capped at the configured window. A phone that wasn't
 *   scanned for a week therefore reads the whole week. It also reads every SMS added to the
 *   inbox since that scan (inbox row `_id` above the highest one already read) whatever its
 *   date, as long as it falls inside the configured window: SMS restored from a backup, or
 *   delivered days late, carry an old date and would otherwise never be read.
 *
 * Messages already saved, or deleted by the user, are skipped later by their transaction hash,
 * so reading the same message twice is harmless.
 */
object SmsScanWindow {
    const val INCREMENTAL_BUFFER_DAYS = 3L
    const val ALL_TIME_YEARS = 10L

    /**
     * Reads SMS dated from [startMillis], plus, when [newerThanSmsId] is set, SMS whose inbox
     * `_id` is above it and that are dated from [periodStartMillis].
     */
    data class Window(
        val startMillis: Long,
        val isFull: Boolean,
        val newerThanSmsId: Long? = null,
        val periodStartMillis: Long = startMillis,
    ) {
        /** Same rule as the SQL selection in the worker; kept here so it can be unit-tested. */
        fun selects(dateMillis: Long, smsId: Long): Boolean =
            dateMillis >= startMillis ||
                (newerThanSmsId != null && smsId > newerThanSmsId && dateMillis >= periodStartMillis)
    }

    fun compute(
        nowMillis: Long,
        zone: ZoneId,
        lastScanTimestamp: Long,
        scanMonths: Int,
        scanAllTime: Boolean,
        lastScanPeriod: Int,
        fullRescan: Boolean,
        lastScannedSmsId: Long? = null,
    ): Window {
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        val needsFullScan = fullRescan || lastScanTimestamp <= 0L || scanAllTime ||
            scanMonths > lastScanPeriod

        if (needsFullScan) {
            val from = if (scanAllTime) now.minusYears(ALL_TIME_YEARS) else now.minusMonths(scanMonths.toLong())
            return Window(from.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli(), isFull = true)
        }

        val bufferStart = now.minusDays(INCREMENTAL_BUFFER_DAYS).toInstant().toEpochMilli()
        val periodLimit = now.minusMonths(scanMonths.toLong()).toInstant().toEpochMilli()
        return Window(
            startMillis = maxOf(minOf(lastScanTimestamp, bufferStart), periodLimit),
            isFull = false,
            // Unknown (scanned by an older version): 0 reads the configured window once.
            newerThanSmsId = lastScannedSmsId ?: 0L,
            periodStartMillis = periodLimit,
        )
    }
}

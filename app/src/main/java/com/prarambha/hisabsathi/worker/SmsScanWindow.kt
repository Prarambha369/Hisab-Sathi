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
 *   scanned for a week therefore reads the whole week.
 *
 * Messages already saved, or deleted by the user, are skipped later by their transaction hash,
 * so reading the same message twice is harmless.
 */
object SmsScanWindow {
    const val INCREMENTAL_BUFFER_DAYS = 3L
    const val ALL_TIME_YEARS = 10L

    data class Window(val startMillis: Long, val isFull: Boolean)

    fun compute(
        nowMillis: Long,
        zone: ZoneId,
        lastScanTimestamp: Long,
        scanMonths: Int,
        scanAllTime: Boolean,
        lastScanPeriod: Int,
        fullRescan: Boolean,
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
        return Window(maxOf(minOf(lastScanTimestamp, bufferStart), periodLimit), isFull = false)
    }
}

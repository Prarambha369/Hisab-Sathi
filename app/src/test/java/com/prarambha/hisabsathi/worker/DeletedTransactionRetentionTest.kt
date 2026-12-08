package com.prarambha.hisabsathi.worker

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class DeletedTransactionRetentionTest {
    private val zone = ZoneId.of("Asia/Kathmandu")
    private val now = ZonedDateTime.of(2026, 12, 7, 14, 30, 0, 0, zone)
    private val nowMillis = now.toInstant().toEpochMilli()

    private fun cutoff(months: Int, allTime: Boolean = false): LocalDateTime {
        val fullWindow = SmsScanWindow.compute(
            nowMillis, zone, lastScanTimestamp = nowMillis, scanMonths = months,
            scanAllTime = allTime, lastScanPeriod = months, fullRescan = true,
        )
        return DeletedTransactionRetention.cutoff(nowMillis, zone, fullWindow.startMillis)
    }

    @Test
    fun `default three month window keeps deleted hashes for six months`() {
        assertEquals(LocalDateTime.of(2026, 6, 7, 14, 30), cutoff(months = 3))
    }

    @Test
    fun `a longer scan window keeps hashes as long as scans can read the SMS`() {
        assertEquals(LocalDateTime.of(2025, 12, 7, 0, 0), cutoff(months = 12))
    }

    @Test
    fun `all time scanning keeps hashes for the whole ten year window`() {
        assertEquals(LocalDateTime.of(2016, 12, 7, 0, 0), cutoff(months = 3, allTime = true))
    }
}

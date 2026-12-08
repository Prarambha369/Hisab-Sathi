package com.prarambha.hisabsathi.worker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SmsScanWindowTest {
    private val zone = ZoneId.of("Asia/Kathmandu")
    private val now = ZonedDateTime.of(2026, 12, 7, 14, 30, 0, 0, zone)
    private val nowMillis = now.toInstant().toEpochMilli()
    private fun daysAgo(days: Long) = now.minusDays(days).toInstant().toEpochMilli()

    private fun window(
        lastScan: Long = daysAgo(1),
        months: Int = 3,
        allTime: Boolean = false,
        lastPeriod: Int = 3,
        fullRescan: Boolean = false,
    ) = SmsScanWindow.compute(nowMillis, zone, lastScan, months, allTime, lastPeriod, fullRescan)

    @Test
    fun `full rescan reads the whole window from the start of that day`() {
        val w = window(fullRescan = true)
        assertTrue(w.isFull)
        assertEquals(ZonedDateTime.of(2026, 9, 7, 0, 0, 0, 0, zone).toInstant().toEpochMilli(), w.startMillis)
    }

    @Test
    fun `full rescan with all time goes back ten years`() {
        val w = window(fullRescan = true, allTime = true)
        assertEquals(ZonedDateTime.of(2016, 12, 7, 0, 0, 0, 0, zone).toInstant().toEpochMilli(), w.startMillis)
    }

    @Test
    fun `first scan is a full scan`() {
        assertTrue(window(lastScan = 0L, lastPeriod = 0).isFull)
    }

    @Test
    fun `a longer scan period triggers a full scan`() {
        assertTrue(window(months = 6, lastPeriod = 3).isFull)
    }

    @Test
    fun `recent scan reads at least the last three days`() {
        val w = window(lastScan = daysAgo(0))
        assertFalse(w.isFull)
        assertEquals(daysAgo(3), w.startMillis)
    }
}

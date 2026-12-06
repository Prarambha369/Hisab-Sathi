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
        lastSmsId: Long? = 500L,
    ) = SmsScanWindow.compute(nowMillis, zone, lastScan, months, allTime, lastPeriod, fullRescan, lastSmsId)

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

    // --- Smart scanning: week-old messages that were never scanned ---

    @Test
    fun `phone not scanned for a week reads the whole week`() {
        val w = window(lastScan = daysAgo(7))
        assertFalse(w.isFull)
        assertTrue("6-day-old SMS", w.selects(daysAgo(6), smsId = 400))
        assertTrue("SMS from just before the last scan", w.selects(daysAgo(7) + 1, smsId = 400))
    }

    @Test
    fun `week-old SMS added after a recent scan is still read`() {
        // Scanned an hour ago; an SMS dated a week back lands in the inbox afterwards
        // (restored from a backup, or delivered late). Its row ID is new.
        val w = window(lastScan = nowMillis - 3_600_000L, lastSmsId = 500L)
        assertTrue(w.selects(daysAgo(7), smsId = 501))
    }

    @Test
    fun `week-old SMS that was already read is not read again`() {
        val w = window(lastScan = nowMillis - 3_600_000L, lastSmsId = 500L)
        assertFalse(w.selects(daysAgo(7), smsId = 480))
    }

    @Test
    fun `newly added SMS older than the scan window is ignored`() {
        val w = window(lastScan = nowMillis - 3_600_000L, months = 3, lastSmsId = 500L)
        assertFalse(w.selects(now.minusMonths(4).toInstant().toEpochMilli(), smsId = 900))
    }

    @Test
    fun `first incremental scan after upgrading reads the window once`() {
        // Older versions didn't store the last SMS ID.
        val w = window(lastScan = daysAgo(1), lastSmsId = null)
        assertTrue(w.selects(daysAgo(30), smsId = 1))
    }

    @Test
    fun `first scan covers three months and nothing older`() {
        val w = window(lastScan = 0L, lastPeriod = 0, lastSmsId = null)
        assertTrue(w.isFull)
        assertTrue(w.selects(daysAgo(7), smsId = 1))
        assertTrue(w.selects(now.minusMonths(3).toInstant().toEpochMilli(), smsId = 1))
        assertFalse(w.selects(now.minusMonths(3).minusDays(1).toInstant().toEpochMilli(), smsId = 1))
    }
}

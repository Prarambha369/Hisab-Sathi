package com.prarambha.hisabsathi.domain.irdprize

import java.time.LocalDate
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NepaliDateTest {

    @Test
    fun `new year days match published calendars`() {
        assertEquals(LocalDate.of(2023, 4, 14), NepaliDate.toAd(2080, 1, 1))
        assertEquals(LocalDate.of(2024, 4, 13), NepaliDate.toAd(2081, 1, 1))
        assertEquals(LocalDate.of(2025, 4, 14), NepaliDate.toAd(2082, 1, 1))
    }

    @Test
    fun `Shrawan 1 2083 is 17 July 2026, the programme start`() {
        assertEquals(LocalDate.of(2026, 7, 17), NepaliDate.toAd(2083, 4, 1))
        assertEquals(BsDate(2083, 4, 1), NepaliDate.toBs(LocalDate.of(2026, 7, 17)))
    }

    @Test
    fun `round trip over several years`() {
        var d = LocalDate.of(2020, 1, 1)
        while (d.isBefore(LocalDate.of(2030, 12, 31))) {
            assertEquals(d, NepaliDate.toAd(NepaliDate.toBs(d)!!))
            d = d.plusDays(13)
        }
    }

    @Test
    fun `invalid dates are rejected`() {
        assertNull(NepaliDate.toAd(2083, 13, 1))
        assertNull(NepaliDate.toAd(2083, 1, 33))
        assertNull(NepaliDate.toAd(1999, 1, 1))
        assertEquals("2083-04-05", BsDate(2083, 4, 5).toString())
    }
}

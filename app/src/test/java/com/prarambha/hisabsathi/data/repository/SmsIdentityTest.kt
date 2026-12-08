package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

class SmsIdentityTest {

    private fun row(smsTimestamp: Long?) = TransactionEntity(
        amount = BigDecimal("1000.00"), merchantName = "Wallet Load", category = "Transfer",
        transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 6, 1, 9, 0),
        smsBody = "NPR 1,000.00 paid for wallet load. Transaction successful.", smsSender = "KHALTI",
        transactionHash = "day-hash", smsTimestamp = smsTimestamp,
    )

    private val t = 1_780_000_000_000L
    private val minute = 60_000L

    @Test
    fun `a free hash is used as is`() = assertEquals("day-hash", SmsIdentity.hashToSave(row(t), null))

    @Test
    fun `the same SMS a little apart saves nothing`() = assertNull(SmsIdentity.hashToSave(row(t + minute), row(t)))

    @Test
    fun `another SMS with the same hash gets its time appended`() =
        assertEquals("day-hash-${t + 60 * minute}", SmsIdentity.hashToSave(row(t + 60 * minute), row(t)))

    @Test
    fun `a row without an SMS time is taken as the same SMS`() = assertNull(SmsIdentity.hashToSave(row(t), row(null)))
}

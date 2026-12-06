package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.data.database.dao.TransactionDao
import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDateTime

class TransactionRepositoryDedupeTest {

    private val sms = "Your 014###95001 has been Debited by NPR 880.00 on 05/06/2026 12:24:33, Remarks: LoadeSewa/369731262. NIC ASIA BANK"

    private fun row(hash: String, deleted: Boolean, date: LocalDateTime) = TransactionEntity(
        amount = BigDecimal("880.00"), merchantName = "eSewa Load", category = "Bills",
        transactionType = TransactionType.EXPENSE, dateTime = date, smsBody = sms,
        smsSender = "NICA_ALERT", transactionHash = hash, isDeleted = deleted,
    )

    /** A DAO holding [rows], answering only the lookups the repository makes. */
    private fun dao(vararg rows: TransactionEntity): TransactionDao = Proxy.newProxyInstance(
        TransactionDao::class.java.classLoader, arrayOf(TransactionDao::class.java)
    ) { _, method, args ->
        when (method.name) {
            "getTransactionByHash" -> rows.firstOrNull { it.transactionHash == args[0] }
            "getTransactionBySms" -> rows.firstOrNull { it.smsSender == args[0] && it.smsBody == args[1] }
            else -> error("unexpected ${method.name}")
        }
    } as TransactionDao

    // Parsed again after a parser update: different hash, same SMS, original date.
    private val reparsed = row("new-hash", deleted = false, date = LocalDateTime.of(2026, 6, 5, 12, 24, 33))

    @Test
    fun `deleted row whose date the user edited stays deleted after a parser change`() = runBlocking {
        val stored = row("old-hash", deleted = true, date = LocalDateTime.of(2026, 6, 1, 9, 0))
        val found = TransactionRepository(dao(stored)).findExistingForSms(reparsed, "legacy")
        assertTrue(found!!.isDeleted)
    }

    @Test
    fun `saved row with an edited date isn't duplicated after a parser change`() = runBlocking {
        val stored = row("old-hash", deleted = false, date = LocalDateTime.of(2026, 6, 1, 9, 0))
        assertEquals("old-hash", TransactionRepository(dao(stored)).findExistingForSms(reparsed, "legacy")?.transactionHash)
    }

    @Test
    fun `a different SMS is new`() = runBlocking {
        val other = row("old-hash", deleted = false, date = LocalDateTime.of(2026, 6, 1, 9, 0)).copy(smsBody = "$sms ")
        assertNull(TransactionRepository(dao(other)).findExistingForSms(reparsed, "legacy"))
    }
}

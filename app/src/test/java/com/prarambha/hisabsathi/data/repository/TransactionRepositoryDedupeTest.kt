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
import java.time.ZoneOffset

class TransactionRepositoryDedupeTest {

    private val sms = "Your 014###95001 has been Debited by NPR 880.00 on 05/06/2026 12:24:33, Remarks: LoadeSewa/369731262. NIC ASIA BANK"
    private val smsTime = LocalDateTime.of(2026, 6, 5, 12, 24, 33)

    private fun millis(date: LocalDateTime) = date.toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun row(
        hash: String,
        deleted: Boolean,
        date: LocalDateTime,
        smsTimestamp: Long? = millis(smsTime),
        body: String = sms,
    ) = TransactionEntity(
        amount = BigDecimal("880.00"), merchantName = "eSewa Load", category = "Bills",
        transactionType = TransactionType.EXPENSE, dateTime = date, smsBody = body,
        smsSender = "NICA_ALERT", transactionHash = hash, isDeleted = deleted,
        smsTimestamp = smsTimestamp,
    )

    /** A DAO holding [rows], answering the lookups the repository makes the way the SQL does. */
    private fun dao(vararg rows: TransactionEntity): TransactionDao = dao(rows.toMutableList())

    private fun dao(rows: MutableList<TransactionEntity>): TransactionDao = Proxy.newProxyInstance(
        TransactionDao::class.java.classLoader, arrayOf(TransactionDao::class.java)
    ) { _, method, args ->
        when (method.name) {
            "getTransactionByHash" -> rows.firstOrNull { it.transactionHash == args[0] }
            // Mirrors the DAO's @Transaction default method; the insert keeps the unique
            // index on transaction_hash with OnConflictStrategy.IGNORE.
            "insertSmsTransaction" -> {
                val row = args[0] as TransactionEntity
                val t = row.smsTimestamp
                val alreadySaved = t != null && rows.any {
                    it.smsSender == row.smsSender && it.smsBody == row.smsBody &&
                        SmsIdentity.sameSms(it.smsTimestamp, t) &&
                        (it.smsTimestamp != null || it.dateTime.toLocalDate() == row.dateTime.toLocalDate())
                }
                val hash = if (alreadySaved) null
                else SmsIdentity.hashToSave(row, rows.firstOrNull { it.transactionHash == row.transactionHash })
                if (hash == null || rows.any { it.transactionHash == hash }) -1L
                else { rows += row.copy(id = rows.size + 1L, transactionHash = hash); rows.size.toLong() }
            }
            "getTransactionBySms" -> rows.firstOrNull {
                it.smsSender == args[0] && it.smsBody == args[1] &&
                    (it.smsTimestamp?.let { t -> t in (args[2] as Long)..(args[3] as Long) } == true ||
                        (it.smsTimestamp == null && it.dateTime.toLocalDate().toString() == args[4]))
            }
            else -> error("unexpected ${method.name}")
        }
    } as TransactionDao

    // Parsed again after a parser update: different hash, same SMS, original date.
    private val reparsed = row("new-hash", deleted = false, date = smsTime)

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
        val other = row("old-hash", deleted = false, date = LocalDateTime.of(2026, 6, 1, 9, 0), body = "$sms ")
        assertNull(TransactionRepository(dao(other)).findExistingForSms(reparsed, "legacy"))
    }

    // Khalti sends the same text for every wallet load; each one is its own payment.
    private val walletText = "NPR 1,000.00 paid for wallet load. Transaction successful."
    private val dayOne = LocalDateTime.of(2026, 6, 1, 10, 0)
    private val dayTwo = LocalDateTime.of(2026, 6, 2, 18, 30)

    @Test
    fun `the same wallet text on another day is a new payment`() = runBlocking {
        val first = row("hash-1", deleted = false, date = dayOne, smsTimestamp = millis(dayOne), body = walletText)
        val second = row("hash-2", deleted = false, date = dayTwo, smsTimestamp = millis(dayTwo), body = walletText)
        assertNull(TransactionRepository(dao(first)).findExistingForSms(second, "legacy-2"))
    }

    @Test
    fun `a deleted wallet payment doesn't hide the next one with the same text`() = runBlocking {
        val first = row("hash-1", deleted = true, date = dayOne, smsTimestamp = millis(dayOne), body = walletText)
        val second = row("hash-2", deleted = false, date = dayTwo, smsTimestamp = millis(dayTwo), body = walletText)
        assertNull(TransactionRepository(dao(first)).findExistingForSms(second, "legacy-2"))
    }

    @Test
    fun `a row saved before sms_timestamp existed matches the same SMS on its day`() = runBlocking {
        val stored = row("old-hash", deleted = true, date = smsTime, smsTimestamp = null)
        assertTrue(TransactionRepository(dao(stored)).findExistingForSms(reparsed, "legacy")!!.isDeleted)
    }

    @Test
    fun `a row saved before sms_timestamp existed doesn't match the same text on another day`() = runBlocking {
        val stored = row("hash-1", deleted = false, date = dayOne, smsTimestamp = null, body = walletText)
        val second = row("hash-2", deleted = false, date = dayTwo, smsTimestamp = millis(dayTwo), body = walletText)
        assertNull(TransactionRepository(dao(stored)).findExistingForSms(second, "legacy-2"))
    }

    // Same text twice on one day: the parser's day-based hash is the same for both.
    private val dayHash = "khalti-day-hash"
    private val morning = LocalDateTime.of(2026, 6, 1, 9, 0)
    private val evening = LocalDateTime.of(2026, 6, 1, 19, 0)
    private fun walletLoad(at: LocalDateTime) =
        row(dayHash, deleted = false, date = at, smsTimestamp = millis(at), body = walletText)

    @Test
    fun `the same wallet text twice in one day is two payments`() = runBlocking {
        val rows = mutableListOf<TransactionEntity>()
        val repo = TransactionRepository(dao(rows))
        for (at in listOf(morning, evening)) {
            val load = walletLoad(at)
            assertNull(repo.findExistingForSms(load, "legacy"))
            assertTrue(repo.insertSmsTransaction(load) > 0)
        }
        assertEquals(2, rows.size)
        // A rescan finds each one again instead of saving it twice.
        assertEquals(millis(morning), repo.findExistingForSms(walletLoad(morning), "legacy")?.smsTimestamp)
        assertEquals(millis(evening), repo.findExistingForSms(walletLoad(evening), "legacy")?.smsTimestamp)
    }

    @Test
    fun `a deleted morning payment doesn't hide the evening one with the same text`() = runBlocking {
        val rows = mutableListOf(walletLoad(morning).copy(id = 1, isDeleted = true))
        val repo = TransactionRepository(dao(rows))
        assertNull(repo.findExistingForSms(walletLoad(evening), "legacy"))
        assertTrue(repo.insertSmsTransaction(walletLoad(evening)) > 0)
        assertTrue(repo.findExistingForSms(walletLoad(morning), "legacy")!!.isDeleted)
        assertEquals(false, repo.findExistingForSms(walletLoad(evening), "legacy")!!.isDeleted)
    }

    @Test
    fun `a scan finds the row the receiver saved although the two record slightly different times`() = runBlocking {
        // The receiver records the service-centre time; a phone without DATE_SENT gives the scan
        // the receive time, a few seconds later.
        val rows = mutableListOf<TransactionEntity>()
        val repo = TransactionRepository(dao(rows))
        assertTrue(repo.insertSmsTransaction(walletLoad(morning)) > 0)
        rows[0] = rows[0].copy(isDeleted = true)
        val scanned = walletLoad(morning.plusSeconds(20))
        assertTrue(repo.findExistingForSms(scanned, "legacy")!!.isDeleted)
        // Saved by both at once: the second insert sees the first and saves nothing.
        assertEquals(-1L, repo.insertSmsTransaction(scanned))
        assertEquals(1, rows.size)
    }

    @Test
    fun `a parser change still finds the row the receiver saved a few seconds apart`() = runBlocking {
        val stored = row("old-hash", deleted = true, date = smsTime, smsTimestamp = millis(smsTime))
        val scanned = row("new-hash", deleted = false, date = smsTime, smsTimestamp = millis(smsTime.plusSeconds(30)))
        assertTrue(TransactionRepository(dao(stored)).findExistingForSms(scanned, "legacy")!!.isDeleted)
    }

    @Test
    fun `the evening SMS saved by receiver and scan at once is kept once`() = runBlocking {
        // The morning payment holds the day hash; both paths then save the evening SMS with
        // slightly different times, so each would pick its own time-suffixed hash.
        val rows = mutableListOf<TransactionEntity>()
        val repo = TransactionRepository(dao(rows))
        assertTrue(repo.insertSmsTransaction(walletLoad(morning)) > 0)
        assertTrue(repo.insertSmsTransaction(walletLoad(evening)) > 0)
        assertEquals(-1L, repo.insertSmsTransaction(walletLoad(evening.plusSeconds(20))))
        assertEquals(2, rows.size)
    }
}

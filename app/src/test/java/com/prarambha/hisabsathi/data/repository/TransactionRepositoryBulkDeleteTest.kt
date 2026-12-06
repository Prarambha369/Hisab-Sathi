package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.data.database.dao.TransactionDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class TransactionRepositoryBulkDeleteTest {

    /** Records every DAO call; suspend methods return Unit at once (no real suspension). */
    private class RecordingDao {
        val calls = mutableListOf<Pair<String, List<Long>>>()

        @Suppress("UNCHECKED_CAST")
        val dao: TransactionDao = Proxy.newProxyInstance(
            TransactionDao::class.java.classLoader,
            arrayOf(TransactionDao::class.java)
        ) { _, method, args ->
            val ids = args?.firstOrNull() as? List<Long>
            if (ids != null) calls += method.name to ids
            Unit
        } as TransactionDao
    }

    @Test
    fun `bulk delete is a soft delete so rescans still see the hashes`() = runBlocking {
        val recorder = RecordingDao()
        TransactionRepository(recorder.dao).deleteTransactionsByIds(listOf(3L, 1L, 2L))

        assertEquals(listOf("softDeleteTransactions" to listOf(3L, 1L, 2L)), recorder.calls)
    }

    @Test
    fun `select all on a long history stays under the SQLite variable limit`() = runBlocking {
        val recorder = RecordingDao()
        val ids = (1L..2_345L).toList()
        TransactionRepository(recorder.dao).deleteTransactionsByIds(ids)

        assertTrue(recorder.calls.all { it.first == "softDeleteTransactions" })
        assertTrue(recorder.calls.all { it.second.size <= 999 })
        assertEquals(ids, recorder.calls.flatMap { it.second })
    }

    @Test
    fun `undo restores only the flag, in batches`() = runBlocking {
        val recorder = RecordingDao()
        val ids = (1L..1_200L).toList()
        TransactionRepository(recorder.dao).restoreTransactionsByIds(ids + ids.take(10))

        assertTrue(recorder.calls.all { it.first == "restoreTransactions" && it.second.size <= 999 })
        assertEquals(ids, recorder.calls.flatMap { it.second })
    }
}

package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.core.FinancialSender
import com.prarambha.hisabsathi.data.database.dao.UnrecognizedSmsDao
import com.prarambha.hisabsathi.data.database.entity.UnrecognizedSmsEntity
import kotlinx.coroutines.flow.Flow
import com.prarambha.parser.core.SmsFilter
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for managing unrecognized SMS messages from financial providers.
 */
@Singleton
class UnrecognizedSmsRepository @Inject constructor(
    private val dao: UnrecognizedSmsDao
) {
    
    /**
     * Get count of unreported messages
     */
    fun getUnreportedCount(): Flow<Int> = dao.getUnreportedCount()
    
    /**
     * Get all unreported messages
     */
    fun getAllUnreported(): Flow<List<UnrecognizedSmsEntity>> = dao.getAllUnreported()
    
    /**
     * Get all visible messages (including reported, excluding deleted)
     */
    fun getAllVisible(): Flow<List<UnrecognizedSmsEntity>> = dao.getAllVisible()
    
    /**
     * Get first unreported message
     */
    suspend fun getFirstUnreported(): UnrecognizedSmsEntity? = dao.getFirstUnreported()
    
    /**
     * Insert a new unrecognized SMS
     */
    suspend fun insert(sms: UnrecognizedSmsEntity): Long = dao.insert(sms)

    /**
     * Keeps a message that no parser could read, if it looks like a transaction from a possible
     * bank or wallet (see [FinancialSender]), so the user can report it. Returns true if stored.
     */
    suspend fun rememberIfFinancial(sender: String, body: String, timestamp: Long): Boolean {
        if (!FinancialSender.isPotentialFinancialSender(sender)) return false
        if (!SmsFilter.isTransactionMessage(body)) return false
        if (exists(sender, body)) return false
        insert(
            UnrecognizedSmsEntity(
                sender = sender,
                smsBody = body,
                receivedAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault())
            )
        )
        return true
    }
    
    /**
     * Mark messages as reported
     */
    suspend fun markAsReported(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            dao.markAsReported(ids)
        }
    }
    
    /**
     * Clean up old entries (older than 30 days)
     */
    suspend fun cleanupOldEntries() {
        val cutoffDate = LocalDateTime.now().minusDays(30)
        dao.deleteOldEntries(cutoffDate)
    }
    
    /**
     * Delete all entries
     */
    suspend fun deleteAll() {
        dao.deleteAll()
    }
    
    /**
     * Soft delete a specific message by ID
     */
    suspend fun deleteMessage(id: Long) {
        dao.softDeleteById(id)
    }
    
    /**
     * Check if a message already exists (including deleted ones)
     */
    suspend fun exists(sender: String, smsBody: String): Boolean {
        return dao.findBySenderAndBody(sender, smsBody) != null
    }
}
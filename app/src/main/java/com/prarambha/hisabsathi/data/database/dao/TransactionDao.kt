package com.prarambha.hisabsathi.data.database.dao

import com.prarambha.hisabsathi.data.repository.SmsIdentity
import androidx.room.*
import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Query("SELECT * FROM transactions WHERE is_deleted = 0 ORDER BY date_time DESC")
    fun getAllTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE is_deleted = 0")
    fun getTransactionCount(): Flow<Int>

    @Query("SELECT * FROM transactions WHERE id = :transactionId")
    suspend fun getTransactionById(transactionId: Long): TransactionEntity?

    @Query(
            """
        SELECT * FROM transactions
        WHERE is_deleted = 0
        AND date_time BETWEEN :startDate AND :endDate
        ORDER BY date_time DESC
    """
    )
    fun getTransactionsBetweenDates(
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): Flow<List<TransactionEntity>>

    /**
     * Optimized query that filters transactions at the database level. Combines date range,
     * currency, and transaction type filters to reduce memory usage.
     *
     * @param startDate Start of the date range (inclusive)
     * @param endDate End of the date range (inclusive)
     * @param currency Currency code to filter by (e.g., "NPR", "USD")
     * @param transactionType Optional transaction type filter (null means all types)
     * @return Flow of filtered transactions ordered by date descending
     */
    @Query(
            """
        SELECT * FROM transactions
        WHERE is_deleted = 0
        AND date_time BETWEEN :startDate AND :endDate
        AND currency = :currency
        AND (:transactionType IS NULL OR transaction_type = :transactionType)
        ORDER BY date_time DESC
    """
    )
    fun getTransactionsFiltered(
            startDate: LocalDateTime,
            endDate: LocalDateTime,
            currency: String,
            transactionType: TransactionType?
    ): Flow<List<TransactionEntity>>

    @Query(
            """
        SELECT * FROM transactions 
        WHERE is_deleted = 0 
        AND transaction_type = :type 
        ORDER BY date_time DESC
    """
    )
    fun getTransactionsByType(type: TransactionType): Flow<List<TransactionEntity>>

    @Query(
            """
        SELECT * FROM transactions 
        WHERE is_deleted = 0 
        AND category = :category 
        ORDER BY date_time DESC
    """
    )
    fun getTransactionsByCategory(category: String): Flow<List<TransactionEntity>>

    @Query(
            """
        SELECT * FROM transactions 
        WHERE is_deleted = 0 
        AND (merchant_name LIKE '%' || :searchQuery || '%' 
        OR description LIKE '%' || :searchQuery || '%'
        OR sms_body LIKE '%' || :searchQuery || '%') 
        ORDER BY date_time DESC
    """
    )
    fun searchTransactions(searchQuery: String): Flow<List<TransactionEntity>>

    @Query("SELECT DISTINCT category FROM transactions WHERE is_deleted = 0 ORDER BY category ASC")
    fun getAllCategories(): Flow<List<String>>

    @Query(
            """
        SELECT category FROM transactions
        WHERE is_deleted = 0
        GROUP BY category
        ORDER BY COUNT(*) DESC
        LIMIT :limit
    """
    )
    suspend fun getTopCategoriesByUsage(limit: Int = 3): List<String>

    @Query(
            "SELECT DISTINCT merchant_name FROM transactions WHERE is_deleted = 0 ORDER BY merchant_name ASC"
    )
    fun getAllMerchants(): Flow<List<String>>

    @Query(
            """
        SELECT SUM(amount) FROM transactions 
        WHERE is_deleted = 0 
        AND transaction_type = :type 
        AND date_time BETWEEN :startDate AND :endDate
    """
    )
    suspend fun getTotalAmountByTypeAndPeriod(
            type: TransactionType,
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): Double?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Update suspend fun updateTransaction(transaction: TransactionEntity)

    @Delete suspend fun deleteTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :transactionId")
    suspend fun deleteTransactionById(transactionId: Long)

    @Query("DELETE FROM transactions") suspend fun deleteAllTransactions()
    
    @Query("DELETE FROM transactions WHERE is_sample = 1")
    suspend fun deleteSampleTransactions()

    @Query("UPDATE transactions SET category = :newCategory WHERE merchant_name = :merchantName")
    suspend fun updateCategoryForMerchant(merchantName: String, newCategory: String)

    @Query(
            "SELECT COUNT(*) FROM transactions WHERE merchant_name = :merchantName AND id != :excludeId"
    )
    suspend fun getTransactionCountForMerchant(merchantName: String, excludeId: Long): Int

    @Query("SELECT DISTINCT currency FROM transactions WHERE is_deleted = 0 ORDER BY currency")
    fun getAllCurrencies(): Flow<List<String>>

    @Query(
            "SELECT DISTINCT currency FROM transactions WHERE is_deleted = 0 AND date_time BETWEEN :startDate AND :endDate ORDER BY currency"
    )
    fun getCurrenciesForPeriod(startDate: LocalDateTime, endDate: LocalDateTime): Flow<List<String>>

    // Soft delete methods
    // updated_at records when the row was deleted (local ISO time, as the converter writes it),
    // so the purge leaves recent deletions alone while Undo can still restore them.
    @Query("UPDATE transactions SET is_deleted = 1, updated_at = strftime('%Y-%m-%dT%H:%M:%S', 'now', 'localtime') WHERE id = :transactionId")
    suspend fun softDeleteTransaction(transactionId: Long)

    @Query("UPDATE transactions SET is_deleted = 1 WHERE transaction_hash = :transactionHash")
    suspend fun softDeleteByHash(transactionHash: String)

    @Query("UPDATE transactions SET is_deleted = 1, updated_at = strftime('%Y-%m-%dT%H:%M:%S', 'now', 'localtime') WHERE id IN (:transactionIds)")
    suspend fun softDeleteTransactions(transactionIds: List<Long>)

    @Query("UPDATE transactions SET is_deleted = 0 WHERE id IN (:transactionIds)")
    suspend fun restoreTransactions(transactionIds: List<Long>)

    /**
     * Sets `is_deleted` for many rows in one database transaction, so a failure or a cancel
     * leaves the whole selection as it was. IDs go in [batches] because Android 8 ships
     * SQLite 3.18, which allows at most 999 bound variables per statement.
     */
    /**
     * Saves a transaction parsed from an SMS, deciding its hash in the same database
     * transaction so the receiver and a scan saving the same SMS at once can't both insert it.
     * Returns -1 when this same SMS is already saved (found again by sender, body and SMS time,
     * which also covers a copy saved meanwhile under a time-suffixed hash).
     */
    @Transaction
    suspend fun insertSmsTransaction(transaction: TransactionEntity): Long {
        val sender = transaction.smsSender
        val body = transaction.smsBody
        val smsTimestamp = transaction.smsTimestamp
        if (!sender.isNullOrEmpty() && !body.isNullOrEmpty() && smsTimestamp != null &&
            getTransactionBySms(
                sender, body,
                smsTimestamp - SmsIdentity.SAME_SMS_WINDOW_MS,
                smsTimestamp + SmsIdentity.SAME_SMS_WINDOW_MS,
                transaction.dateTime.toLocalDate().toString()
            ) != null
        ) return -1L
        val hash = SmsIdentity.hashToSave(transaction, getTransactionByHash(transaction.transactionHash))
            ?: return -1L
        return insertTransaction(transaction.copy(transactionHash = hash))
    }

    @Transaction
    suspend fun setDeletedInBatches(batches: List<List<Long>>, deleted: Boolean) {
        batches.forEach { batch ->
            if (deleted) softDeleteTransactions(batch) else restoreTransactions(batch)
        }
    }

    @Transaction
    suspend fun hardDeleteInBatches(batches: List<List<Long>>) {
        batches.forEach { deleteTransactionsByIds(it) }
    }

    @Query("DELETE FROM transactions WHERE id IN (:transactionIds)")
    suspend fun deleteTransactionsByIds(transactionIds: List<Long>)

    /**
     * Drops deleted rows (and their hashes) older than the cutoff. Returns how many. Rows from
     * an SMS are aged by the SMS time, which the user can't edit; others by their date. Rows
     * deleted after [deletedBefore] stay, so a pending Undo still finds its row.
     */
    @Query(
        """
        DELETE FROM transactions WHERE is_deleted = 1 AND updated_at < :deletedBefore AND CASE
            WHEN sms_timestamp IS NOT NULL THEN sms_timestamp < :cutoffMillis
            ELSE date_time < :cutoff
        END
        """
    )
    suspend fun purgeDeletedBefore(cutoff: LocalDateTime, cutoffMillis: Long, deletedBefore: LocalDateTime): Int

    // Method to check if transaction exists by hash (including deleted)
    @Query("SELECT * FROM transactions WHERE transaction_hash = :transactionHash LIMIT 1")
    suspend fun getTransactionByHash(transactionHash: String): TransactionEntity?

    /**
     * A row (deleted or not) created from this exact SMS, whatever the parser made of it and
     * whatever date the user later gave it: same sender, body and original SMS time (within
     * [SmsIdentity.SAME_SMS_WINDOW_MS], passed as a range). Some
     * wallets send the same text for every payment, so the body alone isn't enough.
     * Rows saved before `sms_timestamp` existed are matched by the day of their date instead.
     */
    @Query(
        """
        SELECT * FROM transactions
        WHERE sms_sender = :sender AND sms_body = :body
        AND (sms_timestamp BETWEEN :fromSmsTimestamp AND :toSmsTimestamp
             OR (sms_timestamp IS NULL AND substr(date_time, 1, 10) = :day))
        LIMIT 1
        """
    )
    suspend fun getTransactionBySms(
        sender: String,
        body: String,
        fromSmsTimestamp: Long,
        toSmsTimestamp: Long,
        /** `yyyy-MM-dd`; old rows store the date with a `T` or a space before the time. */
        day: String
    ): TransactionEntity?

    @Query(
            """
        SELECT * FROM transactions 
        WHERE is_deleted = 0 
        AND date_time BETWEEN :startDate AND :endDate 
        ORDER BY date_time DESC
    """
    )
    suspend fun getTransactionsBetweenDatesList(
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): List<TransactionEntity>

    @Query(
            """
        SELECT * FROM transactions
        WHERE is_deleted = 0
        AND bank_name = :bankName
        AND (account_number = :accountLast4 OR account_number IS NULL)
        ORDER BY date_time DESC
    """
    )
    fun getTransactionsByAccount(
            bankName: String,
            accountLast4: String
    ): Flow<List<TransactionEntity>>

    @Query(
            """
        SELECT * FROM transactions 
        WHERE is_deleted = 0 
        AND bank_name = :bankName 
        AND account_number = :accountLast4
        AND date_time BETWEEN :startDate AND :endDate
        ORDER BY date_time DESC
    """
    )
    fun getTransactionsByAccountAndDateRange(
            bankName: String,
            accountLast4: String,
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): Flow<List<TransactionEntity>>

    @Query(
            "UPDATE transactions SET bank_name = :newBankName, account_number = :newAccountNumber WHERE bank_name = :oldBankName AND account_number = :oldAccountNumber"
    )
    suspend fun updateAccountForTransactions(
            oldBankName: String,
            oldAccountNumber: String,
            newBankName: String,
            newAccountNumber: String
    )

    @Query("UPDATE transactions SET category = :newCategory, subcategory = :newSubcategory WHERE category = :oldCategory")
    suspend fun updateTransactionsCategory(oldCategory: String, newCategory: String, newSubcategory: String?)

    @Query("SELECT COUNT(*) FROM transactions WHERE is_deleted = 0 AND category = :category")
    suspend fun getTransactionCountByCategory(category: String): Int

    @Query(
        """
        SELECT * FROM transactions
        WHERE is_deleted = 0
        AND date_time BETWEEN :startDate AND :endDate
    """
    )
    suspend fun findPotentialDuplicates(
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): List<TransactionEntity>
}

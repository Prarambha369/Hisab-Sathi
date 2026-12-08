package com.prarambha.hisabsathi.data.repository

import com.prarambha.hisabsathi.data.database.dao.TransactionDao
import com.prarambha.hisabsathi.data.database.entity.TransactionEntity
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class TransactionRepository @Inject constructor(private val transactionDao: TransactionDao) {
    fun getAllTransactions(): Flow<List<TransactionEntity>> = transactionDao.getAllTransactions()

    fun getTransactionCount(): Flow<Int> = transactionDao.getTransactionCount()

    suspend fun getTransactionById(id: Long): TransactionEntity? =
            transactionDao.getTransactionById(id)

    fun getTransactionsBetweenDates(
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): Flow<List<TransactionEntity>> =
            transactionDao.getTransactionsBetweenDates(startDate, endDate)

    fun getTransactionsBetweenDates(
            startDate: LocalDate,
            endDate: LocalDate
    ): Flow<List<TransactionEntity>> =
            transactionDao.getTransactionsBetweenDates(
                    startDate.atStartOfDay(),
                    endDate.atTime(23, 59, 59)
            )

    /**
     * Gets transactions filtered at the database level for better performance. Combines date range,
     * currency, and transaction type filters to reduce memory usage.
     *
     * @param startDate Start of the date range (inclusive)
     * @param endDate End of the date range (inclusive)
     * @param currency Currency code to filter by (e.g., "NPR", "USD")
     * @param transactionType Optional transaction type filter (null means all types)
     * @return Flow of filtered transactions
     */
    fun getTransactionsFiltered(
            startDate: LocalDate,
            endDate: LocalDate,
            currency: String,
            transactionType: TransactionType? = null
    ): Flow<List<TransactionEntity>> =
            transactionDao.getTransactionsFiltered(
                    startDate.atStartOfDay(),
                    endDate.atTime(23, 59, 59),
                    currency,
                    transactionType
            )

    fun getTransactionsByType(type: TransactionType): Flow<List<TransactionEntity>> =
            transactionDao.getTransactionsByType(type)

    fun getTransactionsByCategory(category: String): Flow<List<TransactionEntity>> =
            transactionDao.getTransactionsByCategory(category)

    fun searchTransactions(query: String): Flow<List<TransactionEntity>> =
            transactionDao.searchTransactions(query)

    fun getAllCurrencies(): Flow<List<String>> = transactionDao.getAllCurrencies()

    fun getCurrenciesForPeriod(
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): Flow<List<String>> = transactionDao.getCurrenciesForPeriod(startDate, endDate)

    fun getAllCategories(): Flow<List<String>> = transactionDao.getAllCategories()

    /**
     * Gets the top N categories by usage count (number of transactions). Useful for showing user's
     * most frequently used categories in notifications.
     *
     * @param limit Maximum number of categories to return (default: 3)
     * @return List of category names ordered by usage count (most used first)
     */
    suspend fun getTopCategoriesByUsage(limit: Int = 3): List<String> =
            transactionDao.getTopCategoriesByUsage(limit)

    fun getAllMerchants(): Flow<List<String>> = transactionDao.getAllMerchants()

    suspend fun getTotalAmountByTypeAndPeriod(
            type: TransactionType,
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): Double? = transactionDao.getTotalAmountByTypeAndPeriod(type, startDate, endDate)

    suspend fun insertTransaction(transaction: TransactionEntity): Long =
            transactionDao.insertTransaction(transaction)

    suspend fun insertTransactions(transactions: List<TransactionEntity>) =
            transactionDao.insertTransactions(transactions)

    suspend fun updateTransaction(transaction: TransactionEntity) =
            transactionDao.updateTransaction(transaction)

    suspend fun deleteTransaction(transaction: TransactionEntity, hardDelete: Boolean = false) {
        if (hardDelete) {
            transactionDao.deleteTransaction(transaction)
        } else {
            transactionDao.softDeleteTransaction(transaction.id)
        }
    }

    suspend fun deleteTransactionById(id: Long, hardDelete: Boolean = false) {
        if (hardDelete) {
            transactionDao.deleteTransactionById(id)
        } else {
            transactionDao.softDeleteTransaction(id)
        }
    }

    suspend fun deleteAllTransactions() = transactionDao.deleteAllTransactions()

    /** See [com.prarambha.hisabsathi.worker.DeletedTransactionRetention]. */
    suspend fun purgeDeletedBefore(cutoff: LocalDateTime, zone: java.time.ZoneId): Int =
        transactionDao.purgeDeletedBefore(
            cutoff,
            // The SMS time is the sent time while scans select by receive time, which can be a
            // little later; the margin keeps a tombstone whose SMS a scan can still read.
            cutoff.minusDays(1).atZone(zone).toInstant().toEpochMilli(),
            LocalDateTime.now(zone).minusDays(1)
        )

    suspend fun deleteSampleTransactions() = transactionDao.deleteSampleTransactions()

    // Helper method to check if transaction exists by hash
    suspend fun getTransactionByHash(transactionHash: String): TransactionEntity? =
            transactionDao.getTransactionByHash(transactionHash)

    /**
     * Saves a transaction parsed from an SMS that [findExistingForSms] didn't find. The hash
     * covers the day, not the time, so a wallet that sends the same text twice in one day gives
     * both payments the same hash; the second one is then saved under
     * [SmsIdentity.suffixedHash] instead of being dropped by the unique index. Returns -1 when
     * the same SMS was saved meanwhile (by the receiver during a scan, for example).
     */
    suspend fun insertSmsTransaction(transaction: TransactionEntity): Long =
        transactionDao.insertSmsTransaction(transaction)

    /**
     * The stored row for an SMS-parsed transaction, deleted ones included, so scans neither
     * duplicate it nor bring a deleted one back. Matches the current hash, then the legacy hash,
     * then the same SMS (sender, body and original SMS time): a parser update can change the
     * parsed fields that go into the hash, and the user can edit the date, but neither changes
     * the SMS itself. Two wallet payments with identical text still differ by their SMS time:
     * a hash match whose row has another SMS time is another payment, which
     * [insertSmsTransaction] saved under [SmsIdentity.suffixedHash].
     */
    suspend fun findExistingForSms(entity: TransactionEntity, legacyHash: String): TransactionEntity? {
        val smsTimestamp = entity.smsTimestamp
        fun TransactionEntity.sameSms() = SmsIdentity.sameSms(this.smsTimestamp, smsTimestamp)
        return transactionDao.getTransactionByHash(entity.transactionHash)?.takeIf { it.sameSms() }
            ?: smsTimestamp?.let { transactionDao.getTransactionByHash(SmsIdentity.suffixedHash(entity.transactionHash, it)) }
            ?: transactionDao.getTransactionByHash(legacyHash)?.takeIf { it.sameSms() }
            ?: run {
                val sender = entity.smsSender
                val body = entity.smsBody
                val smsTimestamp = entity.smsTimestamp
                if (sender.isNullOrEmpty() || body.isNullOrEmpty() || smsTimestamp == null) null
                else transactionDao.getTransactionBySms(
                    sender, body,
                    smsTimestamp - SmsIdentity.SAME_SMS_WINDOW_MS,
                    smsTimestamp + SmsIdentity.SAME_SMS_WINDOW_MS,
                    entity.dateTime.toLocalDate().toString()
                )
            }
    }

    suspend fun undoDeleteTransaction(transaction: TransactionEntity) {
        transactionDao.updateTransaction(transaction.copy(isDeleted = false))
    }

    /**
     * Deletes many transactions at once. The default soft delete keeps each row (and its
     * transaction hash) with `is_deleted = 1`, so SMS rescans recognise the message and skip it
     * instead of importing it again. A hard delete drops the hash, so rescans bring rows back.
     */
    suspend fun deleteTransactions(transactions: List<TransactionEntity>, hardDelete: Boolean = false) =
        deleteTransactionsByIds(transactions.map { it.id }, hardDelete)

    suspend fun deleteTransactionsByIds(transactionIds: Collection<Long>, hardDelete: Boolean = false) {
        val batches = sqliteBatches(transactionIds)
        if (batches.isEmpty()) return
        if (hardDelete) {
            transactionDao.hardDeleteInBatches(batches)
        } else {
            transactionDao.setDeletedInBatches(batches, deleted = true)
        }
    }

    /** Undoes a soft delete. Only the flag changes, so edits made since are kept. */
    suspend fun undoDeleteTransactions(transactions: List<TransactionEntity>) =
        restoreTransactionsByIds(transactions.map { it.id })

    suspend fun restoreTransactionsByIds(transactionIds: Collection<Long>) {
        val batches = sqliteBatches(transactionIds)
        if (batches.isNotEmpty()) transactionDao.setDeletedInBatches(batches, deleted = false)
    }

    suspend fun updateCategoryForMerchant(merchantName: String, newCategory: String) {
        transactionDao.updateCategoryForMerchant(merchantName, newCategory)
    }

    suspend fun getOtherTransactionCountForMerchant(merchantName: String, excludeId: Long): Int {
        return transactionDao.getTransactionCountForMerchant(merchantName, excludeId)
    }

    // Additional methods for Home screen
    data class MonthlyBreakdown(
            val total: BigDecimal,
            val income: BigDecimal,
            val expenses: BigDecimal
    )

    fun getCurrentMonthBreakdown(): Flow<MonthlyBreakdown> {
        val now = LocalDate.now()
        val startDate = now.withDayOfMonth(1).atStartOfDay()
        val endDate = now.atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate).map { transactions ->
            val income =
                    transactions.filter { it.transactionType == TransactionType.INCOME }.fold(
                                    BigDecimal.ZERO
                            ) { acc, transaction -> acc + transaction.amount }
            val expenses =
                    transactions.filter { it.transactionType == TransactionType.EXPENSE }.fold(
                                    BigDecimal.ZERO
                            ) { acc, transaction -> acc + transaction.amount }
            MonthlyBreakdown(total = income - expenses, income = income, expenses = expenses)
        }
    }

    fun getCurrentMonthTotal(): Flow<BigDecimal> {
        return getCurrentMonthBreakdown().map { it.total }
    }

    fun getLastMonthBreakdown(): Flow<MonthlyBreakdown> {
        val now = LocalDate.now()
        val dayOfMonth = now.dayOfMonth
        val lastMonth = now.minusMonths(1)

        // Compare same period: if today is 10th, compare 1st-10th of last month
        val startDate = lastMonth.withDayOfMonth(1).atStartOfDay()
        val lastMonthMaxDay = min(dayOfMonth, lastMonth.lengthOfMonth())
        val endDate = lastMonth.withDayOfMonth(lastMonthMaxDay).atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate).map { transactions ->
            val income =
                    transactions.filter { it.transactionType == TransactionType.INCOME }.fold(
                                    BigDecimal.ZERO
                            ) { acc, transaction -> acc + transaction.amount }
            val expenses =
                    transactions.filter { it.transactionType == TransactionType.EXPENSE }.fold(
                                    BigDecimal.ZERO
                            ) { acc, transaction -> acc + transaction.amount }
            MonthlyBreakdown(total = income - expenses, income = income, expenses = expenses)
        }
    }

    fun getLastMonthTotal(): Flow<BigDecimal> {
        return getLastMonthBreakdown().map { it.total }
    }

    // Currency-grouped breakdown methods
    fun getCurrentMonthBreakdownByCurrency(): Flow<Map<String, MonthlyBreakdown>> {
        val now = LocalDate.now()
        val startDate = now.withDayOfMonth(1).atStartOfDay()
        val endDate = now.atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate).map { transactions ->
            transactions.groupBy { it.currency }.mapValues { (_, currencyTransactions) ->
                val income =
                        currencyTransactions
                                .filter { it.transactionType == TransactionType.INCOME }
                                .fold(BigDecimal.ZERO) { acc, transaction ->
                                    acc + transaction.amount
                                }
                val expenses =
                        currencyTransactions
                                .filter { it.transactionType == TransactionType.EXPENSE }
                                .fold(BigDecimal.ZERO) { acc, transaction ->
                                    acc + transaction.amount
                                }
                MonthlyBreakdown(total = income - expenses, income = income, expenses = expenses)
            }
        }
    }

    fun getLastMonthBreakdownByCurrency(): Flow<Map<String, MonthlyBreakdown>> {
        val now = LocalDate.now()
        val dayOfMonth = now.dayOfMonth
        val lastMonth = now.minusMonths(1)

        // Compare same period: if today is 10th, compare 1st-10th of last month
        val startDate = lastMonth.withDayOfMonth(1).atStartOfDay()
        val lastMonthMaxDay = min(dayOfMonth, lastMonth.lengthOfMonth())
        val endDate = lastMonth.withDayOfMonth(lastMonthMaxDay).atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate).map { transactions ->
            transactions.groupBy { it.currency }.mapValues { (_, currencyTransactions) ->
                val income =
                        currencyTransactions
                                .filter { it.transactionType == TransactionType.INCOME }
                                .fold(BigDecimal.ZERO) { acc, transaction ->
                                    acc + transaction.amount
                                }
                val expenses =
                        currencyTransactions
                                .filter { it.transactionType == TransactionType.EXPENSE }
                                .fold(BigDecimal.ZERO) { acc, transaction ->
                                    acc + transaction.amount
                                }
                MonthlyBreakdown(total = income - expenses, income = income, expenses = expenses)
            }
        }
    }

    fun getCurrentYearBreakdownByCurrency(): Flow<Map<String, MonthlyBreakdown>> {
        val now = LocalDate.now()
        val startDate = now.withDayOfYear(1).atStartOfDay()
        val endDate = now.atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate).map { transactions ->
            transactions.groupBy { it.currency }.mapValues { (_, currencyTransactions) ->
                val income =
                    currencyTransactions
                        .filter { it.transactionType == TransactionType.INCOME }
                        .fold(BigDecimal.ZERO) { acc, transaction ->
                            acc + transaction.amount
                        }
                val expenses =
                    currencyTransactions
                        .filter { it.transactionType == TransactionType.EXPENSE }
                        .fold(BigDecimal.ZERO) { acc, transaction ->
                            acc + transaction.amount
                        }
                MonthlyBreakdown(total = income - expenses, income = income, expenses = expenses)
            }
        }
    }

    fun getRecentTransactions(limit: Int = 5): Flow<List<TransactionEntity>> {
        return transactionDao.getAllTransactions().map { transactions -> transactions.take(limit) }
    }

    fun getTransactionsByAccount(
            bankName: String,
            accountLast4: String
    ): Flow<List<TransactionEntity>> {
        return transactionDao.getTransactionsByAccount(bankName, accountLast4)
    }

    fun getTransactionsByAccountAndDateRange(
            bankName: String,
            accountLast4: String,
            startDate: LocalDateTime,
            endDate: LocalDateTime
    ): Flow<List<TransactionEntity>> {
        return transactionDao.getTransactionsByAccountAndDateRange(
                bankName,
                accountLast4,
                startDate,
                endDate
        )
    }

    // Methods for batch rule application
    suspend fun getAllTransactionsList(): List<TransactionEntity> {
        // Get all non-deleted transactions as a list (not Flow) for batch processing
        // Use a large date range to get all transactions
        val startDate = LocalDateTime.of(2000, 1, 1, 0, 0)
        val endDate = LocalDateTime.now().plusYears(10)
        return transactionDao.getTransactionsBetweenDatesList(startDate, endDate)
    }

    suspend fun getUncategorizedTransactions(): List<TransactionEntity> {
        // Get all transactions without a category or with "Others" category
        return getAllTransactionsList().filter { transaction ->
            transaction.category.isNullOrBlank() || transaction.category == "Others"
        }
    }

    suspend fun updateAccountForTransactions(
            oldBankName: String,
            oldAccountNumber: String,
            newBankName: String,
            newAccountNumber: String
    ) {
        transactionDao.updateAccountForTransactions(
                oldBankName,
                oldAccountNumber,
                newBankName,
                newAccountNumber
        )
    }

    suspend fun updateTransactionsCategory(oldCategory: String, newCategory: String, newSubcategory: String?) {
        transactionDao.updateTransactionsCategory(oldCategory, newCategory, newSubcategory)
    }

    suspend fun getTransactionCountByCategory(category: String): Int {
        return transactionDao.getTransactionCountByCategory(category)
    }

    suspend fun findPotentialDuplicates(
        amount: BigDecimal,
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): List<TransactionEntity> {
        return transactionDao.findPotentialDuplicates(startDate, endDate)
            .filter { it.amount.compareTo(amount) == 0 }
    }

    companion object {
        /**
         * Android 8 ships SQLite 3.18, which allows at most 999 bound variables per statement,
         * so `IN (:ids)` lists are split. "Select all" on a long history easily passes 999.
         */
        const val SQLITE_ID_BATCH = 500

        fun sqliteBatches(ids: Collection<Long>): List<List<Long>> =
            ids.distinct().chunked(SQLITE_ID_BATCH)
    }
}

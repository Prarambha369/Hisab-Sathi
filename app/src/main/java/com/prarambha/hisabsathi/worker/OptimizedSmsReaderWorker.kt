package com.prarambha.hisabsathi.worker

import com.prarambha.hisabsathi.BuildConfig

import android.content.Context
import android.provider.Telephony
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.prarambha.parser.core.bank.BankParserFactory
import com.prarambha.parser.core.SmsFilter
import com.prarambha.hisabsathi.data.mapper.toEntity
import com.prarambha.hisabsathi.data.mapper.toEntityType
import com.prarambha.hisabsathi.data.repository.AccountBalanceRepository
import com.prarambha.hisabsathi.data.repository.CardRepository
import com.prarambha.hisabsathi.data.repository.LlmRepository
import com.prarambha.hisabsathi.data.repository.MerchantMappingRepository
import com.prarambha.hisabsathi.data.repository.SubscriptionRepository
import com.prarambha.hisabsathi.data.repository.TransactionRepository
import com.prarambha.hisabsathi.data.repository.UnrecognizedSmsRepository
import com.prarambha.hisabsathi.domain.repository.RuleRepository
import com.prarambha.hisabsathi.domain.service.RuleEngine
import com.prarambha.hisabsathi.data.database.entity.AccountBalanceEntity
import com.prarambha.hisabsathi.data.database.entity.TransactionType
import com.prarambha.hisabsathi.data.database.entity.UnrecognizedSmsEntity
import com.prarambha.hisabsathi.data.preferences.UserPreferencesRepository
import com.prarambha.hisabsathi.utils.CurrencyFormatter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import androidx.work.workDataOf
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Worker responsible for reading SMS messages and logging them.
 * This is the first step in our SMS scanning pipeline.
 */
@HiltWorker
class OptimizedSmsReaderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val transactionRepository: TransactionRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val accountBalanceRepository: AccountBalanceRepository,
    private val cardRepository: CardRepository,
    private val llmRepository: LlmRepository,
    private val merchantMappingRepository: MerchantMappingRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val unrecognizedSmsRepository: UnrecognizedSmsRepository,
    private val ruleRepository: RuleRepository,
    private val ruleEngine: RuleEngine
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "SmsReaderWorker"
        const val WORK_NAME = "sms_reader_work"
        const val PROGRESS_TOTAL = "total"
        const val PROGRESS_PROCESSED = "processed"
        const val PROGRESS_PARSED = "parsed"
        const val PROGRESS_SAVED = "saved"
        const val PROGRESS_TIME_ELAPSED = "time_elapsed"
        const val PROGRESS_ESTIMATED_TIME_REMAINING = "estimated_time_remaining"
        const val PROGRESS_CURRENT_BATCH = "current_batch"
        const val PROGRESS_TOTAL_BATCHES = "total_batches"
        const val INPUT_FULL_RESCAN = "full_rescan"
        const val PROGRESS_IS_FULL_RESCAN = "is_full_rescan"
        private const val PROGRESS_EVERY_MESSAGES = 25


        // SMS Content Provider columns
        private val SMS_PROJECTION = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT,
            Telephony.Sms.BODY,
            Telephony.Sms.TYPE
        )
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            if (BuildConfig.DEBUG) Log.d(TAG, "Starting SMS reading and parsing work...")

            // Full rescan (Settings, Home): re-read the whole scan window but keep every saved row.
            // Duplicates and transactions the user deleted are skipped through their hash.
            // A cancelled or killed full rescan stays pending, so the next scan reads the whole
            // window again instead of only the last few days.
            if (inputData.getBoolean(INPUT_FULL_RESCAN, false) &&
                userPreferencesRepository.getFullRescanRequest() == 0L
            ) {
                userPreferencesRepository.requestFullRescan()
            }
            val fullRescanToken = userPreferencesRepository.getFullRescanRequest()
            val fullRescan = fullRescanToken != 0L
            val scanMonths = userPreferencesRepository.getSmsScanMonths()
            // SMS row IDs only grow; if the inbox was rebuilt and IDs restarted, forget the old one.
            val lastScannedSmsId = userPreferencesRepository.getLastScannedSmsId()
                ?.takeIf { it <= currentMaxSmsId() }
            val window = SmsScanWindow.compute(
                nowMillis = System.currentTimeMillis(),
                zone = ZoneId.systemDefault(),
                lastScanTimestamp = userPreferencesRepository.getLastScanTimestamp().first() ?: 0L,
                scanMonths = scanMonths,
                scanAllTime = userPreferencesRepository.getSmsScanAllTime(),
                lastScanPeriod = userPreferencesRepository.getLastScanPeriod().first() ?: 0,
                fullRescan = fullRescan,
                lastScannedSmsId = lastScannedSmsId,
            )
            // Taken before reading, so messages that arrive while this scan runs are read next time.
            val scanStartedAt = System.currentTimeMillis()

            // Read SMS messages
            val messages = readSmsMessages(window)
            if (BuildConfig.DEBUG) Log.d(TAG, "Found ${messages.size} SMS messages")

            val totalBatches = 1 // Sequential processing
            // Report initial progress
            setProgress(
                workDataOf(
                    PROGRESS_TOTAL to messages.size,
                    PROGRESS_PROCESSED to 0,
                    PROGRESS_PARSED to 0,
                    PROGRESS_SAVED to 0,
                    PROGRESS_TIME_ELAPSED to 0L,
                    PROGRESS_ESTIMATED_TIME_REMAINING to 0L,
                    PROGRESS_CURRENT_BATCH to 1,
                    PROGRESS_TOTAL_BATCHES to totalBatches
                )
            )

            var parsedCount = 0
            var savedCount = 0
            // Messages whose row couldn't be written; the scan then doesn't count as complete.
            var saveFailures = 0
            var subscriptionCount = 0
            val startTime = System.currentTimeMillis()

            // Process all messages from the scan period
            for ((index, sms) in messages.withIndex()) {
                // Cancelling from the progress dialog stops here; nothing is half-written,
                // and the scan marker below is only moved once the whole window is processed.
                currentCoroutineContext().ensureActive()
                if (index > 0 && index % PROGRESS_EVERY_MESSAGES == 0) {
                    val elapsed = System.currentTimeMillis() - startTime
                    setProgress(
                        workDataOf(
                            PROGRESS_TOTAL to messages.size,
                            PROGRESS_PROCESSED to index,
                            PROGRESS_PARSED to parsedCount,
                            PROGRESS_SAVED to savedCount,
                            PROGRESS_TIME_ELAPSED to elapsed,
                            PROGRESS_ESTIMATED_TIME_REMAINING to elapsed * (messages.size - index) / index,
                            PROGRESS_CURRENT_BATCH to 1,
                            PROGRESS_TOTAL_BATCHES to totalBatches,
                            PROGRESS_IS_FULL_RESCAN to fullRescan
                        )
                    )
                }
                // Check if sender is from a known bank
                val parser = BankParserFactory.getParser(sms.sender)
                if (parser != null) {
                    if (BuildConfig.DEBUG) Log.d(TAG, "Processing SMS from ${parser.getBankName()}")

                    // Calculate SMS age for subscription filtering
                    val smsDateTime = LocalDateTime.ofInstant(
                        Instant.ofEpochMilli(sms.timestamp),
                        ZoneId.systemDefault()
                    )
                    val thirtyDaysAgo = LocalDateTime.now().minusDays(30)
                    val isRecentMessage = smsDateTime.isAfter(thirtyDaysAgo)

                            // Parse the transaction
                    val parsedTransaction = parser.parse(sms.body, sms.sender, sms.timestamp)

                    if (parsedTransaction != null) {
                        parsedCount++
                        if (BuildConfig.DEBUG) Log.d(TAG, """
                            Parsed Transaction:
                            Bank: ${parsedTransaction.bankName}
                            Amount: ${parsedTransaction.amount}
                            Type: ${parsedTransaction.type}
                            Merchant: ${parsedTransaction.merchant}
                            Reference: ${parsedTransaction.reference}
                            Account: ${parsedTransaction.accountLast4}
                            Balance: ${parsedTransaction.balance}
                            Credit Limit: ${parsedTransaction.creditLimit}
                            ID: ${parsedTransaction.generateTransactionId()}
                        """.trimIndent())

                        // Convert to entity and save. The SMS identity uses the service-centre
                        // time, as the receiver does, so both paths recognise each other's rows.
                        val entity = parsedTransaction.toEntity()
                            .copy(smsTimestamp = sms.sentAt.takeIf { it > 0 } ?: sms.timestamp)

                        // Check if this transaction was previously deleted by the user or already exists
                        val existingTransaction = transactionRepository.findExistingForSms(entity, parsedTransaction.generateLegacyTransactionId())
                        if (existingTransaction != null) {
                            if (existingTransaction.isDeleted) {
                                if (BuildConfig.DEBUG) Log.d(TAG, "Skipping previously deleted transaction with hash: ${existingTransaction.transactionHash}")
                                continue
                            }
                            // Transaction already exists and not deleted - normal deduplication
                            if (BuildConfig.DEBUG) Log.d(TAG, "Transaction already exists: ${existingTransaction.transactionHash}")
                            continue
                        }

                        // Check for custom merchant mapping
                        val customCategory = merchantMappingRepository.getCategoryForMerchant(entity.merchantName)
                        val entityWithMapping = if (customCategory != null) {
                            if (BuildConfig.DEBUG) Log.d(TAG, "Found custom category mapping: ${entity.merchantName} -> $customCategory")
                            entity.copy(category = customCategory)
                        } else {
                            entity
                        }

                        // Apply rule engine to the transaction
                        // Optimize by getting rules specific to this transaction type
                        val activeRules = ruleRepository.getActiveRulesByType(entityWithMapping.transactionType)

                        // Check if this transaction should be blocked
                        val blockingRule = ruleEngine.shouldBlockTransaction(
                            entityWithMapping,
                            sms.body,
                            activeRules
                        )

                        if (blockingRule != null) {
                            if (BuildConfig.DEBUG) Log.d(TAG, "Transaction blocked by rule: ${blockingRule.name}")
                            continue  // Don't save the transaction
                        }

                        val (entityWithRules, ruleApplications) = ruleEngine.evaluateRules(
                            entityWithMapping,
                            sms.body,
                            activeRules
                        )

                        if (ruleApplications.isNotEmpty()) {
                            if (BuildConfig.DEBUG) Log.d(TAG, "Applied ${ruleApplications.size} rules to transaction")
                            ruleApplications.forEach { app ->
                                if (BuildConfig.DEBUG) Log.d(TAG, "Applied rule: ${app.ruleName}")
                            }
                        }

                        // Saving the row and its balance must finish together; a cancel waits for
                        // this message and then stops at the next loop check.
                        var rowWritten = false
                        withContext(NonCancellable) { try {
                            // Check if this transaction matches an active subscription
                            val matchedSubscription = subscriptionRepository.matchTransactionToSubscription(
                                entityWithRules.merchantName,
                                entityWithRules.amount
                            )

                            // If matched to active subscription, update the entity to mark as recurring
                            val finalEntity = if (matchedSubscription != null) {
                                if (BuildConfig.DEBUG) Log.d(TAG, "Transaction matched to active subscription: ${matchedSubscription.merchantName}")
                                // Update next payment date for the subscription
                                subscriptionRepository.updateNextPaymentDateAfterCharge(
                                    matchedSubscription.id,
                                    entityWithRules.dateTime.toLocalDate()
                                )
                                entityWithRules.copy(isRecurring = true)
                            } else {
                                entityWithRules
                            }

                            val rowId = transactionRepository.insertSmsTransaction(finalEntity)
                            rowWritten = true
                            if (rowId != -1L) {
                                savedCount++
                                if (BuildConfig.DEBUG) Log.d(TAG, "Saved new transaction with ID: $rowId${if (finalEntity.isRecurring) " (Recurring)" else ""}")

                                // Save rule applications if any rules were applied
                                if (ruleApplications.isNotEmpty()) {
                                    val applicationsWithId = ruleApplications.map {
                                        it.copy(transactionId = rowId.toString())
                                    }
                                    ruleRepository.saveRuleApplications(applicationsWithId)
                                    if (BuildConfig.DEBUG) Log.d(TAG, "Saved ${ruleApplications.size} rule applications for transaction: $rowId")
                                }

                                // Only save balance/credit limit information for NEW transactions (not duplicates)
                                // This prevents incorrect balance accumulation from duplicate SMS messages
                                if (parsedTransaction.accountLast4 != null) {

                                // Determine if this transaction is from a card based on the message pattern
                                val isFromCard = parsedTransaction.isFromCard

                                if (BuildConfig.DEBUG) Log.d(TAG, """
                                    Processing transaction:
                                    - Bank: ${parsedTransaction.bankName}
                                    - Number: **${parsedTransaction.accountLast4}
                                    - Is From Card: $isFromCard
                                    - Transaction Type: ${parsedTransaction.type}
                                    - SMS Body (first 200 chars): ${parsedTransaction.smsBody.take(200)}
                                """.trimIndent())

                                // Handle card vs account logic
                                val targetAccountLast4 = if (isFromCard) {
                                    // This is a card transaction
                                    if (BuildConfig.DEBUG) Log.d(TAG, "Transaction identified as CARD transaction")

                                    var card = parsedTransaction.accountLast4?.let {
                                        cardRepository.getCard(parsedTransaction.bankName, it)
                                    }

                                    if (card == null) {
                                        // First time seeing this card - create it
                                        // Determine if it's a credit card based on transaction type
                                        val isCredit = (parsedTransaction.type.toEntityType() == TransactionType.CREDIT)
                                        if (BuildConfig.DEBUG) Log.d(TAG, "Creating new card for ${parsedTransaction.bankName}")

                                        card = parsedTransaction.accountLast4?.let { accountLast4 ->
                                            cardRepository.findOrCreateCard(
                                                cardLast4 = accountLast4,
                                                bankName = parsedTransaction.bankName,
                                                isCredit = isCredit
                                            )
                                        }

                                        // CRITICAL: Refetch the card to get the actual state (might have been created before)
                                        card = parsedTransaction.accountLast4?.let {
                                            cardRepository.getCard(parsedTransaction.bankName, it)
                                        }!!
                                        if (BuildConfig.DEBUG) Log.d(TAG, "Card created/found successfully")
                                    } else {
                                        if (BuildConfig.DEBUG) Log.d(TAG, "Found existing card")
                                    }

                                    // Always update card's balance and source (for debugging)
                                    if (BuildConfig.DEBUG) Log.d(TAG, "Updating card balance")
                                    cardRepository.updateCardBalance(
                                        cardId = card.id,
                                        balance = parsedTransaction.balance,  // Can be null
                                        source = parsedTransaction.smsBody.take(200),  // Always save source
                                        date = LocalDateTime.ofInstant(
                                            Instant.ofEpochMilli(parsedTransaction.timestamp),
                                            ZoneId.systemDefault()
                                        )
                                    )

                                    // For cards, check if we should create balance entry
                                    val result = when {
                                        card.cardType == com.prarambha.hisabsathi.data.database.entity.CardType.CREDIT -> {
                                            // Credit cards get balance entries
                                            if (BuildConfig.DEBUG) Log.d(TAG, "CREDIT card - will create balance entry")
                                            parsedTransaction.accountLast4
                                        }
                                        card.cardType == com.prarambha.hisabsathi.data.database.entity.CardType.DEBIT && card.accountLast4 != null -> {
                                            // Linked debit card - use the linked account for balance
                                            if (BuildConfig.DEBUG) Log.d(TAG, "DEBIT card linked to account **${card.accountLast4} - will update linked account balance")
                                            card.accountLast4
                                        }
                                        else -> {
                                            // Unlinked debit card - no balance entry
                                            if (BuildConfig.DEBUG) Log.d(TAG, "DEBIT card NOT linked - NO balance entry will be created")
                                            null
                                        }
                                    }
                                    result
                                } else {
                                    // This is a direct account transaction - always create balance entry
                                    if (BuildConfig.DEBUG) Log.d(TAG, "Transaction identified as ACCOUNT transaction - will create balance entry")
                                    parsedTransaction.accountLast4
                                }

                                // Only create balance entry if we have a target account
                                if (targetAccountLast4 != null) {
                                    // Determine if this is a credit card based on transaction type or card info
                                    val isCreditCard = (parsedTransaction.type.toEntityType() == TransactionType.CREDIT) ||
                                        parsedTransaction.accountLast4?.let {
                                            cardRepository.getCard(parsedTransaction.bankName, it)?.cardType
                                        } ==
                                            com.prarambha.hisabsathi.data.database.entity.CardType.CREDIT

                                    // Get the existing account using the target account
                                    val existingAccount = accountBalanceRepository.getLatestBalance(
                                        parsedTransaction.bankName,
                                        targetAccountLast4
                                    )

                                    // Calculate new balance based on transaction
                                    val newBalance = when {
                                        // For credit cards: spending increases balance (debt), payments decrease it
                                        isCreditCard -> {
                                            val currentBalance = existingAccount?.balance ?: BigDecimal.ZERO
                                            // Credit card transaction (CREDIT type) = spending, add to outstanding
                                            currentBalance + parsedTransaction.amount
                                        }
                                        // Check if this is a payment TO a credit card (reducing debt)
                                        existingAccount?.isCreditCard == true && parsedTransaction.type.toEntityType() == TransactionType.INCOME -> {
                                            val currentBalance = existingAccount.balance ?: BigDecimal.ZERO
                                            // Payment to credit card, reduce outstanding
                                            (currentBalance - parsedTransaction.amount).max(BigDecimal.ZERO)
                                        }
                                        // For regular accounts, use balance from SMS if available
                                        parsedTransaction.balance != null -> {
                                            parsedTransaction.balance!!
                                        }
                                        // Otherwise keep existing or zero
                                        else -> {
                                            existingAccount?.balance ?: BigDecimal.ZERO
                                        }
                                    }

                                    if (BuildConfig.DEBUG) Log.d(TAG, """
                                        Saving account balance:
                                        - Bank: ${parsedTransaction.bankName}
                                        - Original: **${parsedTransaction.accountLast4}
                                        - Target Account: **$targetAccountLast4
                                        - Is Card Transaction: ${parsedTransaction.isFromCard}
                                        - Is Credit Card: $isCreditCard
                                        - Transaction Amount: ${parsedTransaction.amount}
                                        - Previous Balance: ${existingAccount?.balance}
                                        - New Balance: $newBalance
                                        - Available Limit (from SMS): ${parsedTransaction.creditLimit}
                                    """.trimIndent())

                                    // Save balance if:
                                    val shouldSaveBalance = when {
                                        parsedTransaction.balance != null -> true  // Always save if SMS had explicit balance
                                        parsedTransaction.creditLimit != null -> true  // Save if credit limit info
                                        newBalance != BigDecimal.ZERO -> true  // Save non-zero balances
                                        existingAccount != null -> true  // Save to update existing account or create new one
                                        else -> true  // Create new account even with 0 balance (first time)
                                    }

                                    if (shouldSaveBalance) {
                                        // Create the balance entity using the target account
                                        val balanceEntity = AccountBalanceEntity(
                                            bankName = parsedTransaction.bankName,
                                            accountLast4 = targetAccountLast4,
                                            balance = newBalance,
                                            timestamp = finalEntity.dateTime,
                                            transactionId = if (rowId != -1L) rowId else null,
                                            creditLimit = existingAccount?.creditLimit, // Keep existing credit limit
                                            isCreditCard = isCreditCard || (existingAccount?.isCreditCard ?: false),
                                            smsSource = parsedTransaction.smsBody.take(500),  // Store SMS snippet
                                            sourceType = "TRANSACTION",
                                            currency = parsedTransaction.currency
                                        )

                                        accountBalanceRepository.insertBalance(balanceEntity)

                                        val logMsg = if (parsedTransaction.creditLimit != null) {
                                            "Saved balance/credit limit (${CurrencyFormatter.formatCurrency(parsedTransaction.creditLimit!!)}) for ${parsedTransaction.bankName} **$targetAccountLast4"
                                        } else {
                                            "Saved balance update for ${parsedTransaction.bankName} **$targetAccountLast4"
                                        }
                                        if (BuildConfig.DEBUG) Log.d(TAG, logMsg)
                                    } else {
                                        if (BuildConfig.DEBUG) Log.d(TAG, "Skipped saving balance: ${parsedTransaction.bankName} **$targetAccountLast4")
                                    }
                                } else {
                                    if (BuildConfig.DEBUG) Log.d(TAG, "No balance entry created for unlinked debit card: ${parsedTransaction.bankName} **${parsedTransaction.accountLast4}")
                                }
                            }
                            } else {
                                if (BuildConfig.DEBUG) Log.d(TAG, "Transaction already exists (duplicate), skipping both transaction and balance update: ${entity.transactionHash}")
                            }
                        } catch (e: Exception) {
                            // A failure after the row was written (balance, rule log) needs no rescan:
                            // the row is there and the next scan skips the message.
                            if (!rowWritten) saveFailures++
                            if (BuildConfig.DEBUG) Log.e(TAG, "Error saving transaction: ${e.message}")
                        } }
                    }
                } else {
                    if (com.prarambha.hisabsathi.core.FinancialSender.isPotentialFinancialSender(sms.sender)) {
                        try {
                            // Only store as unrecognized if it's a potential financial provider AND not an OTP/Promo
                            val isTransaction = SmsFilter.isTransactionMessage(sms.body)
                            val alreadyExists = unrecognizedSmsRepository.exists(sms.sender, sms.body)

                            if (isTransaction && !alreadyExists) {
                                // Store unrecognized SMS for later reporting
                                val unrecognizedSms = UnrecognizedSmsEntity(
                                    sender = sms.sender,
                                    smsBody = sms.body,
                                    receivedAt = LocalDateTime.ofInstant(
                                        Instant.ofEpochMilli(sms.timestamp),
                                        ZoneId.systemDefault()
                                    )
                                )
                                unrecognizedSmsRepository.insert(unrecognizedSms)
                                if (BuildConfig.DEBUG) Log.d(TAG, "Stored unrecognized SMS from potential financial provider: ${sms.sender}")
                            } else {
                                if (BuildConfig.DEBUG) Log.d(TAG, "Skipping duplicate unrecognized SMS from: ${sms.sender}")
                            }
                        } catch (e: Exception) {
                            // Kept for the next scan, like a transaction that couldn't be saved.
                            saveFailures++
                            if (BuildConfig.DEBUG) Log.e(TAG, "Error storing unrecognized SMS: ${e.message}")
                        }
                    }
                }
            }

            // Every message in the window was handled: only now move the scan marker, so a
            // cancelled or killed scan is picked up again by the next incremental scan. If a
            // message couldn't be saved, keep the old markers (and any pending full rescan) so the
            // next scan reads it again; the worker still finishes, so a message that always fails
            // can't make it loop.
            if (saveFailures == 0) {
                userPreferencesRepository.setLastScanTimestamp(scanStartedAt)
                // Written even after an empty scan, so a marker discarded above (inbox rebuilt)
                // doesn't come back on the next run.
                userPreferencesRepository.setLastScannedSmsId(
                    maxOf(messages.maxOfOrNull { it.id } ?: 0L, lastScannedSmsId ?: 0L)
                )
                if (window.isFull) {
                    userPreferencesRepository.setLastScanPeriod(scanMonths)
                    userPreferencesRepository.completeFullRescan(fullRescanToken)
                }
            } else if (BuildConfig.DEBUG) {
                Log.w(TAG, "$saveFailures message(s) not saved; the next scan reads this window again")
            }

            // Drop deleted transactions whose SMS no scan can read any more (older than six
            // months and than the full scan window); newer ones keep their hash so they stay deleted.
            try {
                val fullWindow = SmsScanWindow.compute(
                    nowMillis = scanStartedAt,
                    zone = ZoneId.systemDefault(),
                    lastScanTimestamp = scanStartedAt,
                    scanMonths = scanMonths,
                    scanAllTime = userPreferencesRepository.getSmsScanAllTime(),
                    lastScanPeriod = scanMonths,
                    fullRescan = true,
                )
                val cutoff = DeletedTransactionRetention.cutoff(scanStartedAt, ZoneId.systemDefault(), fullWindow.startMillis)
                val purged = transactionRepository.purgeDeletedBefore(cutoff, ZoneId.systemDefault())
                if (BuildConfig.DEBUG) Log.d(TAG, "Purged $purged deleted transactions dated before $cutoff")
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Error purging old deleted transactions: ${e.message}")
            }

            // Clean up old unrecognized SMS entries
            try {
                unrecognizedSmsRepository.cleanupOldEntries()
                if (BuildConfig.DEBUG) Log.d(TAG, "Cleaned up old unrecognized SMS entries")
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Error cleaning up unrecognized SMS: ${e.message}")
            }

            if (BuildConfig.DEBUG) Log.d(TAG, "SMS parsing completed. Parsed: $parsedCount, Saved: $savedCount, Subscriptions: $subscriptionCount")

            // Update system prompt with new financial data if any transactions were saved
            if (savedCount > 0) {
                try {
                    llmRepository.updateSystemPrompt()
                    if (BuildConfig.DEBUG) Log.d(TAG, "Updated system prompt with latest financial data")
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) Log.e(TAG, "Error updating system prompt: ${e.message}")
                }
            }

            val elapsed = System.currentTimeMillis() - startTime
            // Report final progress
            setProgress(
                workDataOf(
                    PROGRESS_TOTAL to messages.size,
                    PROGRESS_PROCESSED to messages.size,
                    PROGRESS_PARSED to parsedCount,
                    PROGRESS_SAVED to savedCount,
                    PROGRESS_TIME_ELAPSED to elapsed,
                    PROGRESS_ESTIMATED_TIME_REMAINING to 0L,
                    PROGRESS_CURRENT_BATCH to totalBatches,
                    PROGRESS_TOTAL_BATCHES to totalBatches
                )
            )

            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.e(TAG, "Error in SMS parsing work", e)
            Result.failure()
        }
    }

    /** Highest `_id` in the SMS provider right now, or [Long.MAX_VALUE] if it can't be read. */
    private fun currentMaxSmsId(): Long = try {
        applicationContext.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            null,
            null,
            "${Telephony.Sms._ID} DESC LIMIT 1"
        )?.use { if (it.moveToFirst()) it.getLong(0) else 0L } ?: Long.MAX_VALUE
    } catch (e: Exception) {
        Long.MAX_VALUE
    }

    /**
     * Reads inbox SMS from [window] onwards, oldest first.
     */
    private fun readSmsMessages(window: SmsScanWindow.Window): List<SmsMessage> {
        val messages = mutableListOf<SmsMessage>()

        try {
            val scanStartTime = window.startMillis
            if (BuildConfig.DEBUG) Log.d(TAG, "Reading SMS since $scanStartTime (full scan: ${window.isFull})")

            // Query SMS inbox from the scan start time in chronological order so
            // balance reconstruction uses earlier messages before later ones.
            // Mirrors SmsScanWindow.Window.selects().
            val newerThanId = window.newerThanSmsId
            val (selection, args) = if (newerThanId == null) {
                "${Telephony.Sms.TYPE} = ? AND ${Telephony.Sms.DATE} >= ?" to
                    arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString(), scanStartTime.toString())
            } else {
                "${Telephony.Sms.TYPE} = ? AND (${Telephony.Sms.DATE} >= ? OR " +
                    "(${Telephony.Sms._ID} > ? AND ${Telephony.Sms.DATE} >= ?))" to
                    arrayOf(
                        Telephony.Sms.MESSAGE_TYPE_INBOX.toString(),
                        scanStartTime.toString(),
                        newerThanId.toString(),
                        window.periodStartMillis.toString()
                    )
            }
            val cursor = applicationContext.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                SMS_PROJECTION,
                selection,
                args,
                "${Telephony.Sms.DATE} ASC"
            )

            // A null cursor means the provider failed, not an empty inbox: fail the scan so the
            // markers and any pending full rescan stay as they are.
            checkNotNull(cursor) { "SMS provider returned no cursor" }
            cursor.use {
                val idIndex = it.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addressIndex = it.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val dateIndex = it.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val dateSentIndex = it.getColumnIndex(Telephony.Sms.DATE_SENT)
                val bodyIndex = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val typeIndex = it.getColumnIndexOrThrow(Telephony.Sms.TYPE)

                while (it.moveToNext()) {
                    val message = SmsMessage(
                        id = it.getLong(idIndex),
                        sender = it.getString(addressIndex) ?: "",
                        timestamp = it.getLong(dateIndex),
                        sentAt = if (dateSentIndex >= 0) it.getLong(dateSentIndex) else 0L,
                        body = it.getString(bodyIndex) ?: "",
                        type = it.getInt(typeIndex)
                    )
                    messages.add(message)
                }
            }

            if (BuildConfig.DEBUG) Log.d(TAG, "SMS scan completed. Processed ${messages.size} messages")
        } catch (e: Exception) {
            // Fail the scan instead of reporting an empty inbox, which would move the scan
            // marker past messages that were never read.
            if (BuildConfig.DEBUG) Log.e(TAG, "Error querying SMS content provider", e)
            throw e
        }

        return messages
    }

    /**
     * Data class representing an SMS message.
     */
    private data class SmsMessage(
        val id: Long,
        val sender: String,
        val timestamp: Long,
        /** Service-centre time (`DATE_SENT`), what the SMS receiver records; 0 when the phone doesn't store it. */
        val sentAt: Long,
        val body: String,
        val type: Int
    )
}

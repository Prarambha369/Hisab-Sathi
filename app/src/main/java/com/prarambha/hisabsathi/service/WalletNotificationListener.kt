package com.prarambha.hisabsathi.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.prarambha.hisabsathi.BuildConfig
import com.prarambha.hisabsathi.data.manager.SmsTransactionProcessor
import com.prarambha.hisabsathi.data.repository.TransactionRepository
import com.prarambha.hisabsathi.data.repository.UnrecognizedSmsRepository
import com.prarambha.hisabsathi.domain.wallet.WalletNotifications
import com.prarambha.parser.core.bank.BankParserFactory
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Records eSewa and Khalti payments from their app notifications.
 *
 * Only runs after the user turns on notification access for Hisab Sathi (Settings → SMS → Wallet
 * notifications). Notifications from every other app are ignored without being read. Nothing
 * leaves the phone. Text the parsers can't read yet goes to Unrecognized Bank Messages so the user
 * can report it.
 */
@AndroidEntryPoint
class WalletNotificationListener : NotificationListenerService() {

    @Inject lateinit var processor: SmsTransactionProcessor
    @Inject lateinit var transactionRepository: TransactionRepository
    @Inject lateinit var unrecognizedSmsRepository: UnrecognizedSmsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val sender = WalletNotifications.senderFor(sbn.packageName) ?: return
        val notification = sbn.notification ?: return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val extras = notification.extras ?: return
        val body = WalletNotifications.compose(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        ) ?: return
        val postedAt = sbn.postTime

        scope.launch {
            try {
                // The same payment often also arrives by SMS; give it a moment so the SMS is saved
                // first and the notification is recognised as a duplicate.
                delay(SMS_GRACE_MS)
                handle(sender, body, postedAt)
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Could not handle wallet notification", e)
            }
        }
    }

    private suspend fun handle(sender: String, body: String, postedAt: Long) {
        val parser = BankParserFactory.getParser(sender)
        val parsed = parser?.parse(body, sender, postedAt)
        if (parsed == null) {
            unrecognizedSmsRepository.rememberIfFinancial(sender, body, postedAt)
            return
        }

        val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(postedAt), ZoneId.systemDefault())
        val window = WalletNotifications.SAME_PAYMENT_WINDOW_MINUTES
        val nearby = transactionRepository
            .getTransactionsBetweenDates(at.minusMinutes(window), at.plusMinutes(window))
            .first()
        val minutes = postedAt / 60_000
        val duplicate = nearby.any { saved ->
            WalletNotifications.isSamePayment(
                savedAmount = saved.amount,
                savedType = saved.transactionType.name,
                savedBank = saved.bankName,
                savedEpochMinutes = saved.dateTime.atZone(ZoneId.systemDefault()).toEpochSecond() / 60,
                amount = parsed.amount,
                type = parsed.type.name,
                bank = parsed.bankName,
                epochMinutes = minutes,
            )
        }
        if (duplicate) {
            if (BuildConfig.DEBUG) Log.d(TAG, "Wallet notification already recorded (SMS)")
            return
        }
        val result = processor.saveParsedTransaction(parsed, body)
        if (BuildConfig.DEBUG) Log.d(TAG, "Wallet notification saved=${result.success} ${result.reason ?: ""}")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "WalletNotifications"
        const val SMS_GRACE_MS = 90_000L
    }
}

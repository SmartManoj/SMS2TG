package com.papputech.sms2tg

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

const val PREFS = "sms2tg_prefs"
private const val TAG = "SmsReceiver"

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull()
        if (parts.isNullOrEmpty()) return
        // One broadcast carries one SMS. A long SMS comes as several parts: join them, so the
        // regex sees the whole text and Telegram gets one message.
        val sender = parts[0].displayOriginatingAddress
        val body = parts.joinToString("") { it.messageBody ?: "" }
        queueTelegramSend(context, sender, body)
    }
}

/**
 * Finds the chats for the SMS (the main regex filter and the rules, see [chatsFor]) and queues
 * one [TelegramWorker] job for each chat. Call it from onReceive().
 *
 * Do not send from onReceive() itself: once it returns, Android treats the process as an empty
 * cached process, and the low-memory killer can kill it mid-send (an OTP was lost this way on
 * 2026-11-27). WorkManager stores the job and runs it, with retries, even if this process dies.
 */
fun BroadcastReceiver.queueTelegramSend(context: Context, sender: String?, body: String) {
    val message = "SMS from $sender: $body"

    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val chats = chatsFor(
        message,
        mainChatId = prefs.getString("chat_id", "") ?: "",
        mainRegex = prefs.getString("regex", "") ?: "",
        rules = loadRules(prefs),
        onBadRegex = { Log.e(TAG, "Bad regex, it matches nothing: $it") },
    )
    if (chats.isEmpty()) {
        Log.i(TAG, "Message matches no chat, not sending.")
        return
    }

    // One job for each chat: a chat that fails does not stop or repeat the send to the others.
    val requests = chats.map { chatId ->
        OneTimeWorkRequestBuilder<TelegramWorker>()
            .setInputData(
                workDataOf(TelegramWorker.KEY_TEXT to message, TelegramWorker.KEY_CHAT_ID to chatId)
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .apply {
                // Expedited = start now. Below Android 12 it would need a foreground notification.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                }
            }
            .build()
    }

    // enqueue() writes the jobs to WorkManager's database on a background thread. goAsync() keeps
    // this broadcast, and with it the process priority, alive until that write is done.
    val pending = goAsync()
    val operation = WorkManager.getInstance(context).enqueue(requests)
    operation.result.addListener({
        try {
            operation.result.get()
            Log.i(TAG, "Queued Telegram send to ${requests.size} chat(s)")
        } catch (e: Exception) {
            Log.e(TAG, "Could not queue Telegram send", e)
        } finally {
            pending.finish()
        }
    }, { it.run() })
}

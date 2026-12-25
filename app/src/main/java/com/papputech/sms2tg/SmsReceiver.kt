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
import java.util.regex.PatternSyntaxException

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
 * Applies the regex filter and queues the SMS for [TelegramWorker]. Call it from onReceive().
 *
 * Do not send from onReceive() itself: once it returns, Android treats the process as an empty
 * cached process, and the low-memory killer can kill it mid-send (an OTP was lost this way on
 * 2026-11-27). WorkManager stores the job and runs it, with retries, even if this process dies.
 */
fun BroadcastReceiver.queueTelegramSend(context: Context, sender: String?, body: String) {
    val message = "SMS from $sender: $body"

    val regex = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("regex", "")
    if (!regex.isNullOrEmpty()) {
        val matches = try {
            message.contains(regex.toRegex(RegexOption.IGNORE_CASE))
        } catch (e: PatternSyntaxException) {
            Log.e(TAG, "Bad regex filter, not sending: $regex", e)
            false
        }
        if (!matches) {
            Log.i(TAG, "Message does not match regex, not sending.")
            return
        }
    }

    val request = OneTimeWorkRequestBuilder<TelegramWorker>()
        .setInputData(workDataOf(TelegramWorker.KEY_TEXT to message))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        .apply {
            // Expedited = start now. Below Android 12 it would need a foreground notification.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
        }
        .build()

    // enqueue() writes the job to WorkManager's database on a background thread. goAsync() keeps
    // this broadcast, and with it the process priority, alive until that write is done.
    val pending = goAsync()
    val operation = WorkManager.getInstance(context).enqueue(request)
    operation.result.addListener({
        try {
            operation.result.get()
            Log.i(TAG, "Queued Telegram send ${request.id}")
        } catch (e: Exception) {
            Log.e(TAG, "Could not queue Telegram send", e)
        } finally {
            pending.finish()
        }
    }, { it.run() })
}

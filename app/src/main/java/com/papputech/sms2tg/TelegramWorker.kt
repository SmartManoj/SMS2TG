package com.papputech.sms2tg

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/**
 * Sends one SMS text to one Telegram chat. Network errors, HTTP 429 and 5xx make WorkManager run it
 * again later (exponential backoff); other HTTP errors (bad token or chat ID) do not.
 */
class TelegramWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val text = inputData.getString(KEY_TEXT) ?: return@withContext Result.failure()
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val botToken = prefs.getString("bot_token", "")
        // A job that v1.2 queued has no chat ID: it goes to the main chat, as v1.2 sent it.
        val chatId = inputData.getString(KEY_CHAT_ID) ?: prefs.getString("chat_id", "")
        if (botToken.isNullOrEmpty() || chatId.isNullOrEmpty()) {
            Log.e(TAG, "Bot token or chat ID is not set.")
            return@withContext Result.failure()
        }
        val attempt = runAttemptCount + 1

        try {
            val conn = URL("https://api.telegram.org/bot$botToken/sendMessage")
                .openConnection() as HttpsURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                // Real SMS contain spaces, newlines, &, # and Tamil, so the text must be
                // URL-encoded. Telegram accepts at most 4096 characters.
                val form = "chat_id=" + URLEncoder.encode(chatId, "UTF-8") +
                    "&text=" + URLEncoder.encode(text.take(4096), "UTF-8")
                conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                if (code == 200) {
                    Log.i(TAG, "Sent to Telegram chat $chatId (attempt $attempt)")
                    return@withContext Result.success()
                }
                val error = conn.errorStream?.bufferedReader()?.use { it.readText() }
                Log.e(TAG, "Telegram HTTP $code for chat $chatId (attempt $attempt): $error")
                if (code == 429 || code >= 500) retryOrFail() else Result.failure()
            } finally {
                conn.disconnect()
            }
        } catch (e: IOException) {
            Log.e(TAG, "Telegram send to chat $chatId failed (attempt $attempt)", e)
            retryOrFail()
        }
    }

    private fun retryOrFail(): Result =
        if (runAttemptCount + 1 < MAX_ATTEMPTS) Result.retry() else Result.failure()

    companion object {
        const val KEY_TEXT = "text"
        const val KEY_CHAT_ID = "chat_id"
        private const val TAG = "TelegramWorker"
        private const val MAX_ATTEMPTS = 10
    }
}

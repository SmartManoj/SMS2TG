package com.papputech.sms2tg

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            for (message in messages) {
                val sender = message.displayOriginatingAddress
                val messageBody = message.messageBody
                val fullMessage = "SMS from $sender: $messageBody"
                sendToTelegram(context, fullMessage)
            }
        }
    }

    private fun sendToTelegram(context: Context, message: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val sharedPreferences = context.getSharedPreferences("sms2tg_prefs", Context.MODE_PRIVATE)
                val botToken = sharedPreferences.getString("bot_token", "")
                val chatId = sharedPreferences.getString("chat_id", "")
                val regex = sharedPreferences.getString("regex", "")
                if (botToken.isNullOrEmpty() || chatId.isNullOrEmpty()) {
                    Log.e("SmsReceiver", "Bot token or chat ID is not set.")
                    return@launch
                }

                if (!regex.isNullOrEmpty()) {
                    if (!message.contains(regex.toRegex(RegexOption.IGNORE_CASE))) {
                        Log.d("SmsReceiver", "Message does not match regex, not sending.")
                        return@launch
                    }
                }

                val urlString = "https://api.telegram.org/bot$botToken/sendMessage?chat_id=$chatId&text=$message"
                val url = URL(urlString)
                val conn = url.openConnection() as HttpsURLConnection
                conn.requestMethod = "GET"
                conn.connect()
                Log.d("SmsReceiver", "Telegram response code: ${conn.responseCode}")
            } catch (e: Exception) {
                Log.e("SmsReceiver", "Error sending to Telegram", e)
            }
        }
    }
}
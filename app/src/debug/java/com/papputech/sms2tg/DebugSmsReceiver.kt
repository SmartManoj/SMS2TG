package com.papputech.sms2tg

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Debug builds only: runs the real filter + WorkManager + Telegram path without a real SMS.
 *
 *   adb shell am broadcast -n com.papputech.sms2tg/.DebugSmsReceiver --es from TEST --es body "test code 123"
 */
class DebugSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        queueTelegramSend(
            context,
            intent.getStringExtra("from") ?: "adb-test",
            intent.getStringExtra("body") ?: "",
        )
    }
}

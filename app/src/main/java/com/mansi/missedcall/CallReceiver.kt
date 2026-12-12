package com.mansi.missedcall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf

class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                if (!ringing) answered = false
                ringing = true
                if (!number.isNullOrBlank()) lastNumber = number
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                if (ringing) answered = true
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                if (ringing && !answered) {
                    val n = lastNumber ?: ""
                    val req = OneTimeWorkRequestBuilder<ReplyWorker>()
                        .setInputData(workDataOf("number" to n, "test" to false))
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build()
                    WorkManager.getInstance(context.applicationContext).enqueue(req)
                }
                ringing = false
                answered = false
                lastNumber = null
            }
        }
    }

    companion object {
        @Volatile private var ringing = false
        @Volatile private var answered = false
        @Volatile private var lastNumber: String? = null
    }
}

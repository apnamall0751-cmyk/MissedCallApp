package com.mansi.missedcall

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters

class ReplyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val test = inputData.getBoolean("test", false)
        var number = inputData.getString("number") ?: ""
        try {
            if (test) {
                Replier.handleTest(applicationContext, number)
            } else {
                if (number.isBlank()) number = Replier.lastMissedFromLog(applicationContext) ?: ""
                Replier.handleMissed(applicationContext, number)
            }
        } catch (e: Exception) {
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val ctx = applicationContext
        val channel = "missedcall_reply"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(channel, "Auto reply", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(android.R.drawable.sym_call_missed)
            .setContentTitle("मैसेज भेज रहा है…")
            .setOngoing(true)
            .build()
        return ForegroundInfo(1001, n)
    }
}

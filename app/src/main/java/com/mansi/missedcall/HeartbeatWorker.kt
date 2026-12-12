package com.mansi.missedcall

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

// हर ~15 मिनट में डैशबोर्ड को बताता है कि फ़ोन चालू है, और स्टेटस ताज़ा करता है
class HeartbeatWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        try {
            Dashboard.refreshStatus(applicationContext)
        } catch (e: Exception) {
        }
        return Result.success()
    }
}

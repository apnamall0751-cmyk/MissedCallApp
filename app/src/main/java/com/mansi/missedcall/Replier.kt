package com.mansi.missedcall

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.CallLog
import android.telephony.SmsManager

// WhatsApp वाला काम इसी से साझा होता है: Replier -> WaAccessibilityService
object WaState {
    @Volatile var pendingNumber: String? = null
    @Volatile var startedAt: Long = 0L
    @Volatile var done: Boolean = false
}

object Replier {

    fun normalize(raw: String, cc: String): String? {
        var d = raw.filter { it.isDigit() }
        if (d.isEmpty()) return null
        if (d.startsWith("00")) {
            d = d.substring(2)
        } else if (d.length == 11 && d.startsWith("0")) {
            d = d.substring(1)
        }
        if (d.length == 10) d = cc + d
        if (d.length < 11) return null
        return d
    }

    // कॉल लॉग से आखिरी मिस्ड नंबर (जब सिस्टम ने नंबर नहीं दिया)
    fun lastMissedFromLog(ctx: Context): String? {
        return try {
            Thread.sleep(2500)
            val c = ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE),
                CallLog.Calls.TYPE + " IN (?, ?)",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString(), CallLog.Calls.REJECTED_TYPE.toString()),
                CallLog.Calls.DATE + " DESC"
            )
            var result: String? = null
            if (c != null) {
                if (c.moveToFirst()) {
                    val num = c.getString(0)
                    val date = c.getLong(1)
                    if (System.currentTimeMillis() - date < 3L * 60L * 1000L) result = num
                }
                c.close()
            }
            result
        } catch (e: Exception) {
            null
        }
    }

    fun handleMissed(ctx: Context, raw: String) {
        val p = Prefs(ctx)
        val num = normalize(raw, p.countryCode)
        Dashboard.log(ctx, "missed", num ?: (if (raw.isBlank()) "unknown" else raw), "ok")
        if (num == null) return
        if (!p.enabled) return
        if (!Dashboard.isActive(ctx)) return
        val now = System.currentTimeMillis()
        if (now - p.lastSent(num) < Config.COOLDOWN_MS) return
        p.setLastSent(num, now)
        sendReply(ctx, num)
    }

    fun handleTest(ctx: Context, raw: String) {
        val p = Prefs(ctx)
        val num = normalize(raw, p.countryCode) ?: return
        if (!Dashboard.isActive(ctx)) return
        sendReply(ctx, num)
    }

    private fun sendReply(ctx: Context, num: String) {
        val p = Prefs(ctx)
        val msg = p.fullMessage()
        when (p.mode) {
            0 -> doSms(ctx, num, msg)
            1 -> {
                val ok = doWhatsApp(ctx, num, msg, 45)
                Dashboard.log(ctx, "whatsapp", num, if (ok) "sent" else "failed")
            }
            else -> {
                val ok = doWhatsApp(ctx, num, msg, 30)
                Dashboard.log(ctx, "whatsapp", num, if (ok) "sent" else "failed")
                if (!ok) doSms(ctx, num, msg)
            }
        }
    }

    private fun doSms(ctx: Context, num: String, msg: String) {
        val ok = sendSms(ctx, num, msg)
        Dashboard.log(ctx, "sms", num, if (ok) "sent" else "failed")
    }

    @Suppress("DEPRECATION")
    private fun sendSms(ctx: Context, num: String, msg: String): Boolean {
        return try {
            val sm: SmsManager = if (Build.VERSION.SDK_INT >= 31) {
                ctx.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }
            val parts = sm.divideMessage(msg)
            sm.sendMultipartTextMessage("+" + num, null, parts, null, null)
            true
        } catch (e: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun doWhatsApp(ctx: Context, num: String, msg: String, timeoutSec: Int): Boolean {
        val p = Prefs(ctx)
        var wl: PowerManager.WakeLock? = null
        try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "missedcall:wa"
            )
            wl.acquire((timeoutSec + 20) * 1000L)

            WaState.done = false
            WaState.startedAt = System.currentTimeMillis()
            WaState.pendingNumber = num

            val uri = Uri.parse("https://wa.me/" + num + "?text=" + Uri.encode(msg))
            val i = Intent(Intent.ACTION_VIEW, uri)
            i.setPackage(p.waPkg)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ctx.startActivity(i)

            val end = System.currentTimeMillis() + timeoutSec * 1000L
            while (System.currentTimeMillis() < end && !WaState.done) {
                Thread.sleep(500)
            }
            return WaState.done
        } catch (e: Exception) {
            return false
        } finally {
            WaState.pendingNumber = null
            try {
                if (wl != null && wl.isHeld) wl.release()
            } catch (e: Exception) {
            }
        }
    }
}

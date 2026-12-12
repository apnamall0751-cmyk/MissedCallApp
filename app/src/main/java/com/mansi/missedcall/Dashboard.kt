package com.mansi.missedcall

import android.content.Context
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Dashboard {
    private val lock = Any()
    private const val OFFLINE_GRACE_MS = 7L * 24L * 3600L * 1000L

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun deviceId(ctx: Context): String {
        val id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        return if (id.isNullOrBlank()) Prefs(ctx).fallbackId else id
    }

    fun deviceName(): String = Build.MANUFACTURER + " " + Build.MODEL

    private fun httpGet(url: String): String? {
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 25000
            c.instanceFollowRedirects = true
            val code = c.responseCode
            val body = if (code in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
            c.disconnect()
            body
        } catch (e: Exception) {
            null
        }
    }

    // सही जवाब पर true/false, नेटवर्क या सर्वर की दिक्कत पर null
    fun refreshStatus(ctx: Context): Boolean? {
        val url = Config.DASHBOARD_URL + "?action=status&id=" + enc(deviceId(ctx)) + "&name=" + enc(deviceName())
        val body = httpGet(url) ?: return null
        return try {
            val a = JSONObject(body).optBoolean("active", false)
            val p = Prefs(ctx)
            p.active = a
            p.lastOk = System.currentTimeMillis()
            flushQueue(ctx)
            a
        } catch (e: Exception) {
            null
        }
    }

    fun isActive(ctx: Context): Boolean {
        val r = refreshStatus(ctx)
        if (r != null) return r
        val p = Prefs(ctx)
        return p.active && (System.currentTimeMillis() - p.lastOk < OFFLINE_GRACE_MS)
    }

    // type: missed / whatsapp / sms,  result: ok / sent / failed
    fun log(ctx: Context, type: String, number: String, result: String) {
        val url = Config.DASHBOARD_URL + "?action=log&id=" + enc(deviceId(ctx)) +
            "&type=" + enc(type) + "&number=" + enc(number) + "&result=" + enc(result)
        if (httpGet(url) == null) enqueue(ctx, url)
    }

    private fun enqueue(ctx: Context, url: String) {
        synchronized(lock) {
            val p = Prefs(ctx)
            val arr = JSONArray(p.queue)
            if (arr.length() < 300) {
                arr.put(url)
                p.queue = arr.toString()
            }
        }
    }

    fun flushQueue(ctx: Context) {
        synchronized(lock) {
            val p = Prefs(ctx)
            val arr = JSONArray(p.queue)
            if (arr.length() == 0) return
            val rest = JSONArray()
            var failed = false
            for (i in 0 until arr.length()) {
                val u = arr.getString(i)
                if (failed || httpGet(u) == null) {
                    failed = true
                    rest.put(u)
                }
            }
            p.queue = rest.toString()
        }
    }
}

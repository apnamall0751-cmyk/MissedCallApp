package com.mansi.missedcall

import android.content.Context
import java.util.UUID

object Config {
    // आपके डैशबोर्ड (Apps Script Web app) का लिंक। बदलना हो तो सिर्फ़ यही लाइन बदलें।
    const val DASHBOARD_URL =
        "https://script.google.com/macros/s/AKfycbwNdryVmfv_V_cdEwT5FNLtaVpJZW2-h3UDUl-GY-FQsDSi997DIHRAgSpGFvyJypXF/exec"

    const val DEFAULT_MESSAGE =
        "मैं अभी थोड़ा बिज़ी हूँ, थोड़ी देर में कॉल करता हूँ। अपॉइंटमेंट बुक करना हो तो इस लिंक पर क्लिक करें:"

    const val PKG_BUSINESS = "com.whatsapp.w4b"
    const val PKG_NORMAL = "com.whatsapp"

    // एक ही नंबर को इतने मिनट में दोबारा मैसेज नहीं जाएगा
    const val COOLDOWN_MS = 10L * 60L * 1000L
}

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("missedcall", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) { sp.edit().putBoolean("enabled", v).apply() }

    // 0 = सिर्फ़ SMS, 1 = सिर्फ़ WhatsApp, 2 = पहले WhatsApp, न जाए तो SMS
    var mode: Int
        get() = sp.getInt("mode", 2)
        set(v) { sp.edit().putInt("mode", v).apply() }

    var countryCode: String
        get() = sp.getString("cc", "91") ?: "91"
        set(v) { sp.edit().putString("cc", v).apply() }

    var message: String
        get() = sp.getString("msg", Config.DEFAULT_MESSAGE) ?: Config.DEFAULT_MESSAGE
        set(v) { sp.edit().putString("msg", v).apply() }

    var link: String
        get() = sp.getString("link", "") ?: ""
        set(v) { sp.edit().putString("link", v).apply() }

    var waPkg: String
        get() = sp.getString("wapkg", Config.PKG_BUSINESS) ?: Config.PKG_BUSINESS
        set(v) { sp.edit().putString("wapkg", v).apply() }

    // डैशबोर्ड से आखिरी बार मिला स्टेटस
    var active: Boolean
        get() = sp.getBoolean("active", false)
        set(v) { sp.edit().putBoolean("active", v).apply() }

    var lastOk: Long
        get() = sp.getLong("lastok", 0L)
        set(v) { sp.edit().putLong("lastok", v).apply() }

    // जो लॉग इंटरनेट न होने से नहीं जा पाए
    var queue: String
        get() = sp.getString("queue", "[]") ?: "[]"
        set(v) { sp.edit().putString("queue", v).apply() }

    val fallbackId: String
        get() {
            var v = sp.getString("fid", null)
            if (v == null) {
                v = UUID.randomUUID().toString().replace("-", "").take(12)
                sp.edit().putString("fid", v).apply()
            }
            return v
        }

    fun lastSent(num: String): Long = sp.getLong("ls_" + num, 0L)

    fun setLastSent(num: String, t: Long) {
        sp.edit().putLong("ls_" + num, t).apply()
    }

    fun fullMessage(): String {
        val l = link.trim()
        return if (l.isEmpty()) message else message + "\n" + l
    }
}

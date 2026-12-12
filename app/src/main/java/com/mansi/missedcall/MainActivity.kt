package com.mansi.missedcall

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var tvStatus: TextView
    private lateinit var tvChecks: TextView
    private lateinit var swEnabled: Switch
    private lateinit var rbSms: RadioButton
    private lateinit var rbWa: RadioButton
    private lateinit var rbBoth: RadioButton
    private lateinit var rbBiz: RadioButton
    private lateinit var rbNormal: RadioButton
    private lateinit var etCc: EditText
    private lateinit var etMsg: EditText
    private lateinit var etLink: EditText
    private lateinit var etTest: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val sv = ScrollView(this)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(20), dp(16), dp(40))
        sv.addView(root)

        root.addView(label("मिस्ड कॉल ऑटो-रिप्लाई", 22, true))
        tvStatus = label("डैशबोर्ड की स्थिति जाँच रहा हूँ…", 14, false)
        root.addView(tvStatus)

        root.addView(label("पहली बार के चार काम", 17, true))
        tvChecks = label("", 14, false)
        root.addView(tvChecks)
        root.addView(button("1. अनुमतियाँ दें (कॉल, कॉल लॉग, SMS)") { askPermissions() })
        root.addView(button("2. Accessibility चालू करें") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(button("3. Display over other apps की अनुमति") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName)))
        })
        root.addView(button("4. बैटरी की पाबंदी हटाएँ") {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + packageName)))
        })

        root.addView(label("सेटिंग", 17, true))
        swEnabled = Switch(this)
        swEnabled.text = "ऑटो-रिप्लाई चालू"
        swEnabled.isChecked = prefs.enabled
        root.addView(swEnabled)

        root.addView(label("मैसेज कैसे भेजें", 14, true))
        val rgMode = RadioGroup(this)
        rbBoth = RadioButton(this)
        rbBoth.text = "पहले WhatsApp, न जाए तो SMS (सबसे सही)"
        rbWa = RadioButton(this)
        rbWa.text = "सिर्फ़ WhatsApp"
        rbSms = RadioButton(this)
        rbSms.text = "सिर्फ़ SMS"
        rgMode.addView(rbBoth)
        rgMode.addView(rbWa)
        rgMode.addView(rbSms)
        root.addView(rgMode)
        when (prefs.mode) {
            0 -> rbSms.isChecked = true
            1 -> rbWa.isChecked = true
            else -> rbBoth.isChecked = true
        }

        root.addView(label("कौन-सा WhatsApp", 14, true))
        val rgWa = RadioGroup(this)
        rbBiz = RadioButton(this)
        rbBiz.text = "WhatsApp Business"
        rbNormal = RadioButton(this)
        rbNormal.text = "WhatsApp (साधारण)"
        rgWa.addView(rbBiz)
        rgWa.addView(rbNormal)
        root.addView(rgWa)
        if (prefs.waPkg == Config.PKG_NORMAL) rbNormal.isChecked = true else rbBiz.isChecked = true

        root.addView(label("देश का कोड (भारत के लिए 91)", 14, true))
        etCc = EditText(this)
        etCc.inputType = InputType.TYPE_CLASS_NUMBER
        etCc.setText(prefs.countryCode)
        root.addView(etCc)

        root.addView(label("मैसेज", 14, true))
        etMsg = EditText(this)
        etMsg.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        etMsg.minLines = 3
        etMsg.setText(prefs.message)
        root.addView(etMsg)

        root.addView(label("अपॉइंटमेंट का लिंक (मैसेज के नीचे जुड़ जाएगा)", 14, true))
        etLink = EditText(this)
        etLink.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        etLink.setText(prefs.link)
        root.addView(etLink)

        root.addView(button("सेटिंग सेव करें") {
            saveSettings()
            toast("सेव हो गया")
        })

        root.addView(label("टेस्ट", 17, true))
        root.addView(label("किसी दूसरे फ़ोन का नंबर डालें", 14, false))
        etTest = EditText(this)
        etTest.inputType = InputType.TYPE_CLASS_PHONE
        root.addView(etTest)
        root.addView(button("टेस्ट मैसेज भेजें") {
            saveSettings()
            val n = etTest.text.toString().trim()
            if (n.isEmpty()) {
                toast("पहले नंबर डालें")
            } else {
                val req = OneTimeWorkRequestBuilder<ReplyWorker>()
                    .setInputData(workDataOf("number" to n, "test" to true))
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                WorkManager.getInstance(this).enqueue(req)
                toast("टेस्ट शुरू हुआ, 30-40 सेकंड रुकिए")
            }
        })

        setContentView(sv)
        scheduleHeartbeat()
    }

    override fun onResume() {
        super.onResume()
        refreshChecks()
        refreshStatus()
    }

    private fun saveSettings() {
        prefs.enabled = swEnabled.isChecked
        prefs.mode = if (rbSms.isChecked) 0 else if (rbWa.isChecked) 1 else 2
        prefs.waPkg = if (rbNormal.isChecked) Config.PKG_NORMAL else Config.PKG_BUSINESS
        val cc = etCc.text.toString().filter { it.isDigit() }
        prefs.countryCode = if (cc.isEmpty()) "91" else cc
        prefs.message = etMsg.text.toString().trim()
        prefs.link = etLink.text.toString().trim()
    }

    private fun scheduleHeartbeat() {
        val req = PeriodicWorkRequestBuilder<HeartbeatWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("heartbeat", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun askPermissions() {
        val list = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= 33) list.add("android.permission.POST_NOTIFICATIONS")
        requestPermissions(list.toTypedArray(), 11)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshChecks()
    }

    private fun hasPerm(p: String): Boolean = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun accessibilityOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.contains(packageName + "/")
    }

    private fun batteryOk(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun tick(ok: Boolean, text: String): String = (if (ok) "✔ " else "✘ ") + text

    private fun refreshChecks() {
        val phone = hasPerm(Manifest.permission.READ_PHONE_STATE) && hasPerm(Manifest.permission.READ_CALL_LOG)
        val sms = hasPerm(Manifest.permission.SEND_SMS)
        tvChecks.text = listOf(
            tick(phone, "कॉल और कॉल लॉग की अनुमति"),
            tick(sms, "SMS की अनुमति"),
            tick(accessibilityOn(), "Accessibility चालू"),
            tick(Settings.canDrawOverlays(this), "Display over other apps"),
            tick(batteryOk(), "बैटरी की पाबंदी हटी")
        ).joinToString("\n")
    }

    private fun refreshStatus() {
        Thread {
            val r = Dashboard.refreshStatus(this)
            val s = when (r) {
                true -> "डैशबोर्ड: चालू ✔"
                false -> "डैशबोर्ड: बंद ✘ (मालिक ने Deactive किया है या तारीख निकल गई)"
                null -> "डैशबोर्ड से कनेक्ट नहीं हो पाया (इंटरनेट देखें)"
            }
            val txt = "Device ID: " + Dashboard.deviceId(this) + "\n" + s
            runOnUiThread { tvStatus.text = txt }
        }.start()
    }

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Int, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size.toFloat()
        if (bold) t.setTypeface(null, Typeface.BOLD)
        t.setPadding(0, dp(12), 0, dp(4))
        return t
    }

    private fun button(text: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        return b
    }
}

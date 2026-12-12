package com.mansi.missedcall

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class WaAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (WaState.pendingNumber == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != Config.PKG_BUSINESS && pkg != Config.PKG_NORMAL) return
        if (System.currentTimeMillis() - WaState.startedAt > 90000L) return

        val root = rootInActiveWindow ?: return
        val send = findSend(root, pkg) ?: return
        if (clickNode(send)) {
            WaState.pendingNumber = null
            Handler(Looper.getMainLooper()).postDelayed({
                WaState.done = true
                performGlobalAction(GLOBAL_ACTION_HOME)
            }, 2500L)
        }
    }

    private fun findSend(root: AccessibilityNodeInfo, pkg: String): AccessibilityNodeInfo? {
        val byId = root.findAccessibilityNodeInfosByViewId(pkg + ":id/send")
        if (byId != null) {
            for (n in byId) {
                if (n.isEnabled) return n
            }
        }
        for (label in listOf("Send", "भेजें", "भेजे")) {
            val list = root.findAccessibilityNodeInfosByText(label)
            if (list != null) {
                for (n in list) {
                    if (n.isEnabled && (n.isClickable || n.parent?.isClickable == true)) return n
                }
            }
        }
        return null
    }

    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 4) {
            if (cur.isClickable) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            cur = cur.parent
            depth++
        }
        return false
    }

    override fun onInterrupt() {}
}

package com.monika.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Turns the Wi-Fi or Bluetooth switch on or off, only after the user asks Monika to.
 * It acts only in the Settings and System UI windows, and only on one switch per request.
 * It does not read, store, or send anything else on the screen.
 */
class MonikaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val request = pending ?: return
        if (System.currentTimeMillis() > request.expiresAt) {
            pending = null
            return
        }
        val pkg = event?.packageName?.toString() ?: return
        if (pkg !in ALLOWED_PACKAGES) return
        val root = rootInActiveWindow ?: return
        val toggle = findToggle(root, request.label) ?: return
        if (toggle.isChecked == request.on) {
            pending = null
            return
        }
        if (toggle.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            pending = null
        }
    }

    override fun onInterrupt() {
        pending = null
    }

    /** Finds a switch near a node whose text matches the label (for example "Wi-Fi"). */
    private fun findToggle(root: AccessibilityNodeInfo, label: String): AccessibilityNodeInfo? {
        val labelNodes = root.findAccessibilityNodeInfosByText(label).orEmpty()
        for (labelNode in labelNodes) {
            var node: AccessibilityNodeInfo? = labelNode
            for (level in 0 until 5) {
                val current = node ?: break
                findSwitch(current, 0)?.let { return it }
                node = current.parent
            }
        }
        return null
    }

    private fun findSwitch(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 6) return null
        val cls = node.className?.toString().orEmpty()
        if (node.isCheckable && (cls.contains("Switch") || cls.contains("CheckBox") || cls.contains("Toggle"))) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findSwitch(child, depth + 1)?.let { return it }
        }
        return null
    }

    companion object {
        private val ALLOWED_PACKAGES = setOf("com.android.settings", "com.android.systemui")

        @Volatile
        var instance: MonikaAccessibilityService? = null

        @Volatile
        private var pending: ToggleRequest? = null

        private class ToggleRequest(val label: String, val on: Boolean, val expiresAt: Long)

        fun isEnabled(): Boolean = instance != null

        /** Asks the service to set the switch for [label] to [on]. Expires after 10 seconds. */
        fun request(label: String, on: Boolean) {
            pending = ToggleRequest(label, on, System.currentTimeMillis() + 10_000L)
        }
    }
}

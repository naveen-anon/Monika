package com.monika.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Two narrow jobs, both started by the user:
 * 1. Turns the Wi-Fi or Bluetooth switch on or off inside Settings.
 * 2. Presses Send in WhatsApp, only for the exact text the user confirmed, and only
 *    when that text is already in the open chat.
 * It never reads or sends anything else, and it tells the user what it did.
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
        val pkg = event?.packageName?.toString() ?: return
        pendingToggle?.let { handleToggle(it, pkg) }
        pendingSend?.let { handleSend(it, pkg) }
    }

    override fun onInterrupt() {
        pendingToggle = null
    }

    private fun handleToggle(request: ToggleRequest, pkg: String) {
        if (System.currentTimeMillis() > request.expiresAt) {
            pendingToggle = null
            return
        }
        if (pkg !in SETTINGS_PACKAGES) return
        val root = rootInActiveWindow ?: return
        val toggle = findToggle(root, request.label) ?: return
        if (toggle.isChecked == request.on) {
            pendingToggle = null
            return
        }
        if (toggle.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            pendingToggle = null
        }
    }

    private fun handleSend(request: SendRequest, pkg: String) {
        if (System.currentTimeMillis() > request.expiresAt) {
            pendingSend = null
            report("Message ${request.recipient} ko nahi bheja ja saka. Time out ho gaya.")
            return
        }
        if (pkg !in WHATSAPP_PACKAGES) return
        val root = rootInActiveWindow ?: return
        if (findNode(root, 0) { it.isEditable && it.text?.toString() == request.text } == null) return
        val send = findSendButton(root) ?: return
        if (send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            pendingSend = null
            val time = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())
            report("Message ${request.recipient} ko $time par bhej diya gaya.")
        }
    }

    /** Finds a switch near a node whose text matches the label (for example "Wi-Fi"). */
    private fun findToggle(root: AccessibilityNodeInfo, label: String): AccessibilityNodeInfo? {
        val labels = root.findAccessibilityNodeInfosByText(label).orEmpty()
        for (labelNode in labels) {
            var node: AccessibilityNodeInfo? = labelNode
            for (level in 0 until 5) {
                val current = node ?: break
                findNode(current, 0) { isSwitch(it) }?.let { return it }
                node = current.parent
            }
        }
        return null
    }

    private fun isSwitch(node: AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString().orEmpty()
        return node.isCheckable && (cls.contains("Switch") || cls.contains("CheckBox") || cls.contains("Toggle"))
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        for (id in listOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send")) {
            val byId = root.findAccessibilityNodeInfosByViewId(id).orEmpty()
            byId.firstOrNull { it.isVisibleToUser }?.let { return it }
        }
        return findNode(root, 0) {
            it.isClickable && it.contentDescription?.toString()?.equals("send", ignoreCase = true) == true
        }
    }

    private fun findNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        match: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (match(node)) return node
        if (depth > 12) return null
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findNode(child, depth + 1, match)?.let { return it }
        }
        return null
    }

    private fun report(message: String) {
        lastStatus = message
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, "Monika: $message", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private val SETTINGS_PACKAGES = setOf("com.android.settings", "com.android.systemui")
        private val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

        @Volatile
        var instance: MonikaAccessibilityService? = null

        @Volatile
        var lastStatus: String = "Abhi tak koi message nahi bheja gaya."

        @Volatile
        private var pendingToggle: ToggleRequest? = null

        @Volatile
        private var pendingSend: SendRequest? = null

        private class ToggleRequest(val label: String, val on: Boolean, val expiresAt: Long)

        private class SendRequest(val recipient: String, val text: String, val expiresAt: Long)

        fun isEnabled(): Boolean = instance != null

        fun request(label: String, on: Boolean) {
            pendingToggle = ToggleRequest(label, on, System.currentTimeMillis() + 10_000L)
        }

        /** Called only after the user confirmed the exact text. Waits up to 20 seconds for the chat to show. */
        fun requestSend(recipient: String, text: String) {
            pendingSend = SendRequest(recipient, text, System.currentTimeMillis() + 20_000L)
        }
    }
}

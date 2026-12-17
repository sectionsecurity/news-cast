package com.example.whatsapp

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Optional, user-consented Accessibility Service helper.
 * Strictly disabled by default. Only acts when explicitly armed by News Cast
 * within a 30-second share window to click WhatsApp's Send button when present.
 */
class WhatsAppAutoSendAccessibilityService : AccessibilityService() {

    companion object {
        private const val WINDOW_MS = 30_000L

        @Volatile
        private var armedUntilMillis: Long = 0L

        @Volatile
        private var pendingCallback: (() -> Unit)? = null

        fun armAutoSend(onConfirmed: (() -> Unit)? = null) {
            armedUntilMillis = System.currentTimeMillis() + WINDOW_MS
            pendingCallback = onConfirmed
        }

        fun disarm() {
            armedUntilMillis = 0L
            pendingCallback = null
        }

        fun isArmed(): Boolean = System.currentTimeMillis() <= armedUntilMillis
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isArmed() || event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != WhatsAppShareManager.WHATSAPP_PACKAGE &&
            pkg != WhatsAppShareManager.WHATSAPP_BUSINESS_PACKAGE
        ) {
            return
        }

        val root = rootInActiveWindow ?: return
        val sendNode = findSendButtonNode(root, pkg)
        if (sendNode != null && sendNode.isEnabled) {
            val clicked = sendNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (clicked) {
                val callback = pendingCallback
                disarm()
                callback?.invoke()
            }
        }
    }

    override fun onInterrupt() {
        disarm()
    }

    private fun findSendButtonNode(
        root: AccessibilityNodeInfo,
        pkg: String
    ): AccessibilityNodeInfo? {
        val idCandidates = listOf(
            "$pkg:id/send",
            "com.whatsapp:id/send",
            "com.whatsapp.w4b:id/send"
        )
        for (viewId in idCandidates) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            val clickable = nodes?.firstOrNull { it.isClickable && it.isVisibleToUser }
            if (clickable != null) return clickable
        }

        val descNodes = root.findAccessibilityNodeInfosByText("Send")
        return descNodes?.firstOrNull {
            it.isClickable && it.isVisibleToUser &&
                (it.contentDescription?.toString()?.equals("Send", ignoreCase = true) == true)
        }
    }
}

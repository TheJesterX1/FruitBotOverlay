package com.fruitbot.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class BotAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: BotAccessibilityService? = null
        @Volatile var foregroundPackage: String = ""

        fun isConnected() = instance != null

        fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 60): Boolean {
            val svc = instance ?: return false
            return try {
                val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
                val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
                val gesture = GestureDescription.Builder().addStroke(stroke).build()
                svc.dispatchGesture(gesture, null, null)
                true
            } catch (e: Exception) { false }
        }
    }

    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { super.onDestroy(); instance = null }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank()) foregroundPackage = pkg
        }
    }

    override fun onInterrupt() {}
}

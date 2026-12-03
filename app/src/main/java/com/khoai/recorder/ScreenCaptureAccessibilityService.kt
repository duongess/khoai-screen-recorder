package com.khoai.recorder

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class ScreenCaptureAccessibilityService : AccessibilityService() {
    companion object {
        var instance: ScreenCaptureAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    // Gọi lệnh chụp màn hình gốc của hệ thống
    fun takeScreenshotNow() {
        performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
    }
}
package com.valera.device

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class ValeraAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityController.service = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        AccessibilityController.service = null
        super.onDestroy()
    }
}

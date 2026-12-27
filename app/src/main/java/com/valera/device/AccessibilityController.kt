package com.valera.device

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Bridge to the running Valera accessibility service, used to drive the on-screen UI:
 * tap by text, scroll, and global navigation actions (back / home / recents / etc).
 */
object AccessibilityController {
    var service: ValeraAccessibilityService? = null

    fun performGlobalAction(action: Int): Boolean = service?.performGlobalAction(action) ?: false

    fun clickByText(text: String): Boolean {
        val root = service?.rootInActiveWindow ?: return false
        return clickByText(root, text)
    }

    private fun clickByText(node: AccessibilityNodeInfo, text: String): Boolean {
        val t = node.text?.toString().orEmpty()
        if (t.contains(text, ignoreCase = true) && node.isClickable) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (clickByText(child, text)) return true
        }
        return false
    }

    fun scroll(direction: Int): Boolean {
        val root = service?.rootInActiveWindow ?: return false
        return scrollRec(root, direction)
    }

    private fun scrollRec(node: AccessibilityNodeInfo, direction: Int): Boolean {
        if (node.isScrollable) {
            node.performAction(direction)
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (scrollRec(child, direction)) return true
        }
        return false
    }
}

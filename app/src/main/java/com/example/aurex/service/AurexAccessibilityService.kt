package com.example.aurex.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AurexAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Real-time monitoring of screen changes can be handled here if needed
    }

    override fun onInterrupt() {
        Log.d("AurexAccessibility", "Accessibility service interrupted")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d("AurexAccessibility", "Accessibility service connected")
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile
        private var instance: AurexAccessibilityService? = null

        fun getInstance(): AurexAccessibilityService? = instance

        fun isEnabled(): Boolean = instance != null
    }

    /**
     * Finds and clicks a button/node containing the specified text.
     */
    fun clickText(targetText: String): Boolean {
        val rootNode = rootInActiveWindow ?: return false
        val nodes = rootNode.findAccessibilityNodeInfosByText(targetText)
        if (nodes.isNullOrEmpty()) {
            // Try recursive scan for sub-text match if direct API doesn't find it
            return scanAndClickText(rootNode, targetText)
        }
        for (node in nodes) {
            if (node.isClickable) {
                val success = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (success) {
                    Log.d("AurexAccessibility", "Successfully clicked direct node with text: $targetText")
                    return true
                }
            }
            // If the node itself is not clickable, try to click its parent
            var parent = node.parent
            while (parent != null) {
                if (parent.isClickable) {
                    val success = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    if (success) {
                        Log.d("AurexAccessibility", "Successfully clicked parent of text: $targetText")
                        return true
                    }
                }
                parent = parent.parent
            }
        }
        return false
    }

    private fun scanAndClickText(node: AccessibilityNodeInfo, targetText: String): Boolean {
        if (node.text != null && node.text.toString().contains(targetText, ignoreCase = true)) {
            if (node.isClickable) {
                return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            var parent = node.parent
            while (parent != null) {
                if (parent.isClickable) {
                    return parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                parent = parent.parent
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (scanAndClickText(child, targetText)) {
                return true
            }
        }
        return false
    }

    /**
     * Injects text into the currently focused edit text node.
     */
    fun inputFocusedText(text: String): Boolean {
        val rootNode = rootInActiveWindow ?: return false
        val focusedNode = findFocusedNode(rootNode)
        if (focusedNode != null) {
            val arguments = Bundle()
            arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            val success = focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
            if (success) {
                Log.d("AurexAccessibility", "Injected text into focused input field: $text")
                return true
            }
        }
        return false
    }

    private fun findFocusedNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isFocused) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findFocusedNode(child)
            if (result != null) return result
        }
        return null
    }

    /**
     * Performs a vertical scroll.
     */
    fun scroll(scrollDown: Boolean): Boolean {
        val rootNode = rootInActiveWindow ?: return false
        return scanAndScroll(rootNode, scrollDown)
    }

    private fun scanAndScroll(node: AccessibilityNodeInfo, scrollDown: Boolean): Boolean {
        if (node.isScrollable) {
            val action = if (scrollDown) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            val success = node.performAction(action)
            if (success) {
                Log.d("AurexAccessibility", "Performed scroll action on node: ${node.className}")
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (scanAndScroll(child, scrollDown)) {
                return true
            }
        }
        return false
    }

    /**
     * Reads all text content currently visible on screen.
     */
    fun extractScreenText(): String {
        val rootNode = rootInActiveWindow ?: return "No active window or accessibility permission not enabled."
        val sb = java.lang.StringBuilder()
        collectText(rootNode, sb)
        return sb.toString().trim()
    }

    private fun collectText(node: AccessibilityNodeInfo, sb: java.lang.StringBuilder) {
        if (node.text != null && node.text.toString().isNotBlank()) {
            sb.append(node.text).append(" | ")
        }
        if (node.contentDescription != null && node.contentDescription.toString().isNotBlank()) {
            sb.append(node.contentDescription).append(" | ")
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectText(child, sb)
        }
    }
}

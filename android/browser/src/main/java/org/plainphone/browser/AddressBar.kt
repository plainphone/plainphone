// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

object Browsers {
    const val FIREFOX = "org.mozilla.firefox"
    private const val SAMSUNG = "com.sec.android.app.sbrowser"
    private val fields = mapOf(
        "com.vivaldi.browser" to listOf("url_bar"),
        "com.android.chrome" to listOf("url_bar"),
        FIREFOX to listOf("mozac_browser_toolbar_url_view"),
        SAMSUNG to listOf("location_bar_edit_text", "custom_tab_toolbar_url_bar_text"),
    )
    val all get() = fields.keys

    /**
     * The top of the window an event came from. Starting from the event means no other app's window is
     * fetched. From Android 13 only the node and those above it are; older versions may add some around it.
     */
    fun top(event: AccessibilityEvent): AccessibilityNodeInfo? {
        if (event.packageName?.toString() !in all) return null
        var node = (if (Build.VERSION.SDK_INT >= 33) event.getSource(AccessibilityNodeInfo.FLAG_PREFETCH_ANCESTORS)
            else event.source) ?: return null
        repeat(200) {
            node = (if (Build.VERSION.SDK_INT >= 33) node.getParent(AccessibilityNodeInfo.FLAG_PREFETCH_ANCESTORS)
                else node.parent) ?: return node.takeIf { it.packageName?.toString() in all }
        }
        return null
    }

    /**
     * What the address bar shows. Only the address field itself is read, never the page, and not while
     * the user is typing in it.
     */
    fun address(root: AccessibilityNodeInfo, pkg: String): String? {
        for (id in fields[pkg].orEmpty()) {
            val node = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").orEmpty().firstOrNull() ?: continue
            return node.takeUnless { it.isFocused || it.isPassword }?.text?.toString()
        }
        if (pkg != FIREFOX) return null
        val bar = root.findAccessibilityNodeInfosByViewId("$pkg:id/composable_toolbar").orEmpty().firstOrNull()
        return bar?.find("ADDRESSBAR_URL_BOX", 8)?.let { it.contentDescription ?: it.text }?.toString()
    }

    /** Compose puts test tags in the view id, but Android cannot search for them. */
    private fun AccessibilityNodeInfo.find(tag: String, depth: Int): AccessibilityNodeInfo? {
        if (viewIdResourceName == tag) return this
        if (depth == 0) return null
        for (i in 0 until childCount) {
            val child = if (Build.VERSION.SDK_INT >= 33) getChild(i, 0) else getChild(i)
            child?.find(tag, depth - 1)?.let { return it }
        }
        return null
    }
}

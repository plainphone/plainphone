// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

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
        for (i in 0 until childCount) getChild(i)?.find(tag, depth - 1)?.let { return it }
        return null
    }
}

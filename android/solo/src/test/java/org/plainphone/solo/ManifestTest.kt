// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class ManifestTest {
    private val manifest = run {
        // The unit-test APK adds instrumentation-only queries and REORDER_TASKS.
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(requireNotNull(System.getProperty("solo.manifest")))).documentElement
    }

    private fun Element.children() = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
    private fun Element.name() = getAttribute("android:name")

    @Test fun limitedPermissionsAndComponents() {
        val allowed = setOf("PACKAGE_USAGE_STATS", "SYSTEM_ALERT_WINDOW", "FOREGROUND_SERVICE",
            "FOREGROUND_SERVICE_SPECIAL_USE", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED", "EXPAND_STATUS_BAR")
        manifest.children().filter { it.tagName.startsWith("uses-permission") }.forEach {
            assertTrue(it.name(), it.name() in allowed.map { name -> "android.permission.$name" } +
                "com.android.alarm.permission.SET_ALARM")
        }
        val app = manifest.children().single { it.tagName == "application" }
        assertEquals("false", app.getAttribute("android:allowBackup"))
        val service = app.children().single { it.tagName == "service" }
        assertEquals("org.plainphone.solo.watch.PauseService", service.name())
        assertEquals("specialUse", service.getAttribute("android:foregroundServiceType"))
        val subtype = service.children().single { it.tagName == "property" }
        assertEquals("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE", subtype.name())
        assertEquals("Shows a pause screen when the user opens an app they chose to pause or reaches a daily time limit they set",
            subtype.getAttribute("android:value"))
        val alias = app.children().single { it.tagName == "activity-alias" }
        assertEquals("false", alias.getAttribute("android:enabled"))
        val pause = app.children().single { it.name().endsWith(".PauseActivity") }
        assertEquals("false", pause.getAttribute("android:exported"))
        assertEquals("true", pause.getAttribute("android:excludeFromRecents"))
        app.children().filter { it.tagName in listOf("service", "receiver") }.forEach {
            assertFalse(it.getAttribute("android:permission").startsWith("android.permission.BIND_"))
            assertTrue(it.getElementsByTagName("action").let { actions ->
                (0 until actions.length).none { i ->
                    (actions.item(i) as Element).name().contains(Regex("AccessibilityService|VpnService|DEVICE_ADMIN|NotificationListener"))
                }
            })
        }
        File("src/main/java").walkTopDown().filter { it.extension == "kt" }.forEach {
            assertFalse(it.readText().contains(Regex("ROLE_(DIALER|SMS|CALL_SCREENING|CALL_REDIRECTION)|android.role.(DIALER|SMS|CALL_)")))
        }
    }

    @Test fun limitedVisibility() {
        val allowed = setOf(
            "android.intent.action.MAIN android.intent.category.LAUNCHER",
            "android.intent.action.MAIN android.intent.category.HOME",
            "android.intent.action.DIAL", "android.intent.action.SENDTO smsto",
            "android.intent.action.SENDTO mailto", "android.media.action.STILL_IMAGE_CAMERA",
        )
        manifest.children().filter { it.tagName == "queries" }.flatMap { it.children() }.forEach { intent ->
            assertEquals("intent", intent.tagName)
            val signature = intent.children().sortedBy { it.tagName }.joinToString(" ") {
                when (it.tagName) {
                    "data" -> it.getAttribute("android:scheme")
                    "action", "category" -> it.name()
                    else -> error(it.tagName)
                }
            }
            assertTrue(signature, signature in allowed)
        }
    }

    @Test fun pauseHandlesDisplayChangesInPlace() {
        val pause = manifest.children().single { it.tagName == "application" }.children()
            .single { it.name().endsWith(".PauseActivity") }
        val handled = pause.getAttribute("android:configChanges").split('|')
        assertTrue(handled.containsAll(listOf("orientation", "screenSize", "smallestScreenSize",
            "screenLayout", "uiMode", "keyboard", "keyboardHidden", "density", "fontScale")))
    }

    @Test fun theKeyboardNeverPushesAScreenUp() {
        manifest.children().single { it.tagName == "application" }.children().filter { it.tagName == "activity" && "plainphone" in it.name() }
            .also { assertEquals(4, it.size) }.forEach {
            assertEquals(it.name(), "adjustResize", it.getAttribute("android:windowSoftInputMode"))
        }
    }

    @Test fun widgetResolvesBothColoursInHostTheme() {
        val summary = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/layout/widget.xml")).getElementsByTagName("TextView").item(0) as Element
        assertEquals("@color/paper", summary.getAttribute("android:background"))
        assertEquals("@color/ink", summary.getAttribute("android:textColor"))
    }
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.Application
import android.app.AppOpsManager
import android.os.Process
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.input.ImeAction
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.*
import org.plainphone.solo.rules.*
import org.plainphone.solo.ui.*
import org.plainphone.solo.watch.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w393dp-h852dp-xhdpi")
class HomeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun singleSearchResultOpens() {
        var opened = ""
        val list = listOf(App("maps", "Maps"), App("notes", "Notes"))
        compose.setContent {
            SoloTheme { HomeScreen(list, emptyList(), LocalDateTime.now(), null, { opened = it.pkg }, {}) }
        }
        compose.onNodeWithText("Choose apps").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("map")
        compose.onNode(hasImeAction(ImeAction.Search)).performImeAction()
        assertEquals("maps", opened)
    }

    @Test fun bothBroadcastsRespectTheSavedSwitchWithAllGrants() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED,
        )
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        assertTrue(app.access())
        val shadow = shadowOf(app)
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            for (enabled in listOf(true, false)) {
                Store(app).save(Rules(enabled, setOf("news"), setup = true))
                RestartReceiver().onReceive(app, Intent(action))
                val started = shadow.nextStartedService
                val stopped = shadow.nextStoppedService
                assertEquals(action, PauseService::class.java.name, (if (enabled) started else stopped)?.component?.className)
                assertNull(action, if (enabled) stopped else started)
            }
        }
    }

    @Test fun switchOffPersistsThroughBothBroadcasts() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = Store(app)
        val before = Rules(true, setOf("news"), home = true, setup = true, favourites = listOf("weather"))
        store.save(before)
        app.syncHome(before)
        fun state() = app.packageManager.getComponentEnabledSetting(app.homeAlias())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state())
        OffReceiver().onReceive(app, Intent())
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            RestartReceiver().onReceive(app, Intent(action))
            assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state())
            assertEquals(before.copy(enabled = false), store.read())
            assertEquals(PauseService::class.java.name, shadowOf(app).nextStoppedService.component?.className)
            assertNull(shadowOf(app).nextStartedService)
        }
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED,
        )
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        assertTrue(app.access())
        val on = store.read().copy(enabled = true)
        store.save(on)
        app.syncSolo()
        assertEquals(PauseService::class.java.name, shadowOf(app).nextStartedService.component?.className)
        assertEquals(before, store.read())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state())
    }

    @Test fun homeShortcutsLaunchInSeparateTasksAndSearchSitsBelowApps() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        android.provider.Settings.System.putString(app.contentResolver,
            android.provider.Settings.System.TIME_12_24, "24")
        compose.setContent {
            SoloTheme { HomeScreen(listOf(App("maps", "Maps")), listOf("maps"),
                LocalDateTime.of(2026, 11, 17, 15, 45), null, {}, {}) }
        }
        compose.onNodeWithText("15:45").assertIsDisplayed()
        assertTrue(compose.onNodeWithText("Maps").fetchSemanticsNode().boundsInRoot.bottom <
            compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot.top)
        for (label in listOf("Phone", "Camera", "Messages")) {
            compose.onNodeWithText(label).performClick()
            assertTrue(shadowOf(app).nextStartedActivity.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        }
    }

    @Test @Config(qualifiers = "da-rDK-w360dp-h640dp-xhdpi")
    fun danishDateHasOrdinal() {
        compose.setContent {
            SoloTheme { HomeScreen(emptyList(), emptyList(), LocalDateTime.of(2026, 11, 17, 9, 41), null, {}, {}) }
        }
        compose.onNodeWithText("tirsdag 17. november").assertIsDisplayed()
    }

    @Test fun homeRoleIsRequestedForResultAndCancellationOffersSettings() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val role = app.getSystemService(android.app.role.RoleManager::class.java)!!
        org.robolectric.shadows.ShadowRoleManager.addRoleHolder(
            android.app.role.RoleManager.ROLE_HOME, "other.home", Process.myUserHandle())
        assertTrue(role.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME))
        Store(app).save(Rules(setup = true))
        var host: android.app.Activity? = null
        compose.setContent {
            host = androidx.activity.compose.LocalActivity.current
            SoloTheme { SettingsScreen(0, choose = true) }
        }
        compose.onNode(hasText("Calm home screen") and isToggleable()).performClick()
        val activity = shadowOf(requireNotNull(host))
        val launch = activity.nextStartedActivityForResult
        assertTrue(launch.requestCode >= 0)
        compose.runOnIdle { activity.receiveResult(launch.intent, android.app.Activity.RESULT_CANCELED, null) }
        compose.onNodeWithText("Home settings").performScrollTo().performClick()
        assertEquals(android.provider.Settings.ACTION_HOME_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test fun packageChangeInvalidatesCachedHandlers() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val first = app.neverPause()
        assertSame(first, app.neverPause())
        app.sendBroadcast(Intent(Intent.ACTION_PACKAGE_CHANGED, android.net.Uri.parse("package:news")))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotSame(first, app.neverPause())
    }

    @Test fun homeActivationExplainsEffectOnPausing() {
        compose.setContent { SoloTheme { Page { HomeSettings(emptyList(), Rules(), {}) } } }
        compose.onNodeWithText("Turning this on also turns on pauses.").assertExists()
    }

    @Test fun onlySystemCamerasAreProtectedAndNeverSocialApps() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = shadowOf(app.packageManager)
        val intent = Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        for (pkg in listOf("photo.a", "photo.b", "photo.store", "com.snapchat.android")) {
            val component = android.content.ComponentName(pkg, "Camera")
            pm.addActivityIfNotPresent(component)
            pm.addIntentFilterForActivity(component, android.content.IntentFilter(intent.action).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
            })
            if (pkg != "photo.store") pm.getInternalMutablePackageInfo(pkg).applicationInfo!!.run {
                flags = flags or android.content.pm.ApplicationInfo.FLAG_SYSTEM
            }
        }
        val resolved = app.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(resolved.map { it.activityInfo.packageName }.containsAll(listOf("photo.a", "photo.b")))
        val never = app.neverPause()
        assertTrue("photo.a" in never && "photo.b" in never)
        assertFalse("photo.store" in never || "com.snapchat.android" in never || "notes" in never)
    }

    @Test fun homePressClearsSearch() {
        val presses = androidx.compose.runtime.mutableIntStateOf(0)
        compose.setContent {
            SoloTheme { HomeScreen(emptyList(), emptyList(), LocalDateTime.now(), null, {}, {}, presses.intValue) }
        }
        compose.onNode(hasSetTextAction()).performTextInput("draft")
        compose.runOnIdle { presses.intValue++ }
        compose.onNodeWithText("Choose apps").assertIsDisplayed()
    }
}

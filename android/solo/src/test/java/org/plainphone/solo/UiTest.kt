// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.Application
import android.content.Context
import android.app.AppOpsManager
import android.os.Process
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.pause.Pause
import org.plainphone.solo.rules.*
import org.plainphone.solo.ui.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Scrolls only when the node sits in a list, as the setup keeps its main button in place. */
internal fun SemanticsNodeInteraction.reach() = apply {
    val inList = generateSequence(fetchSemanticsNode().parent) { it.parent }
        .any { androidx.compose.ui.semantics.SemanticsActions.ScrollBy in it.config }
    if (inList) performScrollTo()
    assertIsDisplayed()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w393dp-h852dp-xhdpi")
class UiTest {
    @get:Rule val compose = createComposeRule()

    @org.junit.Before fun missingPermissions() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        org.robolectric.Shadows.shadowOf(ctx.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName, AppOpsManager.MODE_IGNORED)
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
    }

    @Test fun setupCanSkipEveryGrantAndTurnOff() {
        val store = Store(ApplicationProvider.getApplicationContext<Context>())
        store.save(Rules(picked = setOf("news")))
        compose.setContent { SoloTheme { SettingsScreen(0) } }
        compose.waitUntil(10000) {
            compose.onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(3) { compose.onNodeWithText("Continue").reach().performClick() }
        repeat(3) { compose.onNodeWithText("Not now").reach().performClick() }
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        compose.onNodeWithText("On").performClick()
        compose.onNode(hasText("Off") and isToggleable()).assertIsDisplayed()
        assertTrue(store.read().setup)
        assertFalse(store.read().enabled)
    }

    @Test fun notificationOffAlsoUpdatesAnOpenDashboard() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Store(context).save(Rules(enabled = true, setup = true))
        compose.setContent { SoloTheme { SettingsScreen(0) } }
        compose.onNodeWithText("On").assertIsDisplayed()
        compose.runOnIdle {
            org.plainphone.solo.watch.OffReceiver().onReceive(context, android.content.Intent())
        }
        compose.onNode(hasText("Off") and isToggleable()).assertIsDisplayed()
        compose.onNodeWithText("The pause").performScrollTo().performClick()
        compose.onNodeWithText("Ask me why").performScrollTo().performClick()
        assertFalse(Store(context).read().enabled)
    }

    @Test fun batteryTipOpensSolosOwnSettings() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        compose.setContent {
            SoloTheme { Page { Dashboard(Rules(enabled = true), true, true, true, {}, {}, {}) } }
        }
        compose.onNodeWithText("OnePlus, Oppo, Xiaomi", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("App settings").performScrollTo().performClick()
        val details = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, details.action)
        assertEquals("package:${app.packageName}", details.dataString)
    }

    @Test fun aboutOpensPrivacyAndSourceInBrowser() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Store(app).save(Rules(setup = true))
        compose.setContent { SoloTheme { SettingsScreen(0) } }
        compose.onNodeWithText("About and privacy").performScrollTo().performClick()
        for ((text, url) in listOf(
            "Privacy policy" to "https://plainphone.org/privacy/",
            "Source code" to "https://github.com/plainphone/plainphone",
        )) {
            compose.onNodeWithText(text).performScrollTo().performClick()
            val browser = shadowOf(app).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, browser.action)
            assertEquals(url, browser.dataString)
            assertNull(browser.component)
        }
    }

    @Test fun pauseNeedsBothTimeAndReason() {
        compose.mainClock.autoAdvance = false
        var opened = false
        compose.setContent {
            SoloTheme { Pause("News", Rules(seconds = 5, ask = true), 3, true, {}) { opened = true } }
        }
        compose.mainClock.advanceTimeBy(100)
        val button = compose.onNodeWithText("Open for 5 minutes")
        compose.onNodeWithText("Open in 5 s").assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(5100)
        button.assertIsNotEnabled()
        compose.onNodeWithText("0").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("Read")
        compose.mainClock.advanceTimeByFrame()
        button.assertIsEnabled().performClick()
        assertTrue(opened)
    }

    @Test fun usageIsExplainedEveryTimeFromDashboardAndTimePage() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Store(app).save(Rules(picked = setOf("news"), setup = true))
        compose.setContent { SoloTheme { SettingsScreen(0) } }
        fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        tap("Allow usage access to continue")
        assertNull(shadowOf(app).nextStartedActivity)
        compose.onNodeWithText("even when Plainphone is closed", substring = true).assertExists()
        tap("Not now")
        tap("Screen time")
        tap("Tap to set up")
        assertNull(shadowOf(app).nextStartedActivity)
        tap("Agree and continue")
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test fun onlyAHomeScreenAsksForNoAccess() {
        val store = Store(ApplicationProvider.getApplicationContext<Context>())
        compose.setContent { SoloTheme { SettingsScreen(0) } }
        compose.waitUntil(10000) {
            compose.onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(2) { compose.onNodeWithText("Continue").reach().performClick() }
        compose.onNodeWithText("You can change your choices at any time.").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Paused apps").assertExists()
        compose.onNodeWithText("Continue").reach().performClick()
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        assertTrue(store.read().setup)
        compose.onNodeWithText("Allow usage access to continue").assertDoesNotExist()
        // The first app with a limit brings the question.
        compose.runOnIdle { store.save(store.read().copy(limits = mapOf("news" to 15))) }
        compose.onNodeWithText("Allow usage access to continue").assertExists()
    }

    @Test fun oneAccessLeadsToTheNext() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Store(app).save(Rules(enabled = true, picked = setOf("news"), setup = true))
        var refresh by mutableIntStateOf(0)
        compose.setContent { SoloTheme { SettingsScreen(refresh, access = true) } }
        compose.onNodeWithText("Agree and continue").assertExists()
        compose.onNodeWithText("Usage access").assertExists()
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        compose.runOnIdle { refresh++ }
        compose.onNodeWithText("Display over other apps").assertExists()
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        shadowOf(app.getSystemService(android.app.NotificationManager::class.java)!!).setNotificationsEnabled(false)
        compose.runOnIdle { refresh++ }
        compose.onNodeWithText("This is optional.", substring = true).assertExists()
        compose.onNodeWithText("Not now").reach().performClick()
        compose.onNodeWithText("On").assertExists()
    }

    @Test fun setupWaitsForPermissionResult() {
        Store(ApplicationProvider.getApplicationContext<Context>()).save(Rules(picked = setOf("news")))
        compose.setContent { SoloTheme { SettingsScreen(0) } }
        compose.waitUntil(10000) {
            compose.onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(3) { compose.onNodeWithText("Continue").reach().performClick() }
        compose.onNodeWithText("Agree and continue").reach().performClick()
        compose.onNodeWithText("Usage access").assertExists()
        compose.onNodeWithText("Not now").reach().performClick()
        compose.onNodeWithText("Display over other apps").assertExists()
    }

    @Test fun oneUnlockIsSingular() {
        val day = org.plainphone.solo.time.Day(3, 1)
        compose.setContent {
            SoloTheme { Page { Dashboard(Rules(true, setOf("a")), true, true, false, {}, {}, {}, day) } }
        }
        compose.onNodeWithText("1 unlock").assertExists()
    }

    @Test fun outsideTheScheduleSaysNoPauseInsteadOfZeroApps() {
        val rules = Rules(true, setOf("a", "b"), mode = Mode.TIMES, windows = emptyList())
        compose.setContent { SoloTheme { Page { Dashboard(rules, true, true, false, {}, {}, {}) } } }
        compose.onNodeWithText("On. No pause right now.").assertExists()
    }

    @Test fun dashboardHasCurrentSettingsAndNamedSwitch() {
        compose.setContent {
            SoloTheme { Page { Dashboard(Rules(true, setOf("a", "b")), true, true, false, {}, {}, {}) } }
        }
        compose.onNodeWithText("On. 2 apps are paused.").assertExists()
        compose.onNode(hasContentDescription("Plainphone Launcher") and isToggleable()).assertIsOn()
        for (text in listOf("2 apps", "Always", "Wait 10 s, open 5 min.", "Off")) {
            compose.onNodeWithText(text).assertExists()
        }
    }

    @Test fun showsCallWarningAndEmptySchedule() {
        compose.setContent {
            SoloTheme { Page {
                Picker(listOf(App("com.whatsapp", "Chat", calls = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>().usedForCalls("com.whatsapp")), App("notes", "Notes")), Rules(), {})
                Schedule(Rules(mode = Mode.TIMES), {})
            } }
        }
        compose.onNodeWithText("Also used for calls. Plainphone tries not to interrupt a call.").assertExists()
        compose.onNodeWithText("No pauses until you add a time.").assertExists()
    }

    @Test fun restoresDraftAfterRotation() {
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent { SoloTheme { Page { Message() } } }
        compose.onNode(hasSetTextAction()).performTextInput("A draft")
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("A draft").assertExists()
    }

    @Test fun firstOpeningUsesSingularAndBottomActions() {
        compose.setContent { SoloTheme { Pause("News", Rules(), 1, true, {}) {} } }
        compose.onNodeWithText("First time today").assertExists()
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(compose.onNodeWithText("Not now").fetchSemanticsNode().boundsInRoot.bottom >
            root.height * 0.8f)
    }

    @Test fun screenTimeUsesHoursAndShortChartLabels() {
        val date = java.time.LocalDate.now()
        val report = org.plainphone.solo.time.Report(date,
            (0L..6L).associate { date.minusDays(it) to org.plainphone.solo.time.Day(86 - it, 3) },
            listOf("News" to 61L))
        compose.setContent { SoloTheme { Page { org.plainphone.solo.time.TimeScreen(report) } } }
        compose.onNodeWithText("1 h 26 min").assertExists()
        compose.onNodeWithText("1 h 1 min").assertExists()
        compose.onNodeWithText("1:26", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Unlocks").assertExists()
    }

    @Test fun introExplainsTheAppListAndSubpageHasBackArrow() {
        compose.setContent { SoloTheme { SettingsScreen(0) } }
        compose.onNodeWithText("reads the list of your apps", substring = true).assertExists()
        compose.waitUntil(10000) {
            compose.onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("reads the list of your apps", substring = true).assertExists()
    }

    @Test fun recreationKeepsWaitAndReason() {
        val state = org.plainphone.solo.pause.WaitState()
        var generation by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(generation) {
                SoloTheme { Pause("News", Rules(seconds = 5, ask = true), 1, true, {}, state) {} }
            }
        }
        compose.mainClock.advanceTimeBy(2500)
        compose.onNode(hasSetTextAction()).performTextInput("Read")
        generation++
        compose.mainClock.advanceTimeBy(2700)
        compose.onNodeWithText("Read").assertExists()
        compose.onNodeWithText("Open for 5 minutes").assertIsEnabled()
    }
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import android.app.AppOpsManager
import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.media.AudioManager
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.pause.*
import org.plainphone.solo.home.Look
import org.plainphone.solo.home.LookStore
import org.plainphone.solo.rules.*
import org.plainphone.solo.ui.*
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowUsageStatsManager

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w393dp-h852dp-xhdpi")
class LimitTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val main = shadowOf(Looper.getMainLooper())
    private val store = Store(app)
    private val zone = TimeZone.getDefault()

    // Not picked for a pause, and outside every window.
    private val rules = Rules(true, setOf("other"), Mode.TIMES, limits = mapOf("news" to 15), setup = true)

    @Before fun grantAndKeepAwayFromMidnight() {
        val hours = 12 - Instant.now().atZone(ZoneOffset.UTC).hour
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%+d".format(hours)))
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        ShadowSettings.setCanDrawOverlays(true)
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 1)
        store.save(rules)
    }

    @After fun restoreZone() = TimeZone.setDefault(zone)

    private lateinit var service: PauseService

    private fun inFrontFor(minutes: Long, work: () -> Unit) {
        shadowOf(app.getSystemService(UsageStatsManager::class.java)!!).addEvent(
            ShadowUsageStatsManager.EventBuilder.buildEvent().setPackage("news").setClass("Reader")
                .setTimeStamp(System.currentTimeMillis() - minutes * 60_000).setEventType(Event.ACTIVITY_RESUMED).build())
        val service = Robolectric.buildService(PauseService::class.java).create()
        this.service = service.get()
        try {
            service.startCommand(0, 1)
            work()
        } finally { service.destroy() }
    }

    private fun tick(times: Int, done: () -> Boolean = { false }): Boolean {
        repeat(times) {
            service.settle(main)
            if (done()) return true
            main.idleFor(Duration.ofMillis(500))
        }
        return done()
    }

    private fun PauseActivity.suggestions(): List<String> {
        fun find(view: View): ViewRootForTest? = view as? ViewRootForTest
            ?: (view as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
        fun texts(node: SemanticsNode): List<String> =
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::texts)
        return texts(find(window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).filter { it.startsWith("Instead") }
    }

    @Test fun usedLimitShowsThePauseOutsideTheScheduleAndExtraMinutesEndIt() = inFrontFor(20) {
        LookStore(app).save(Look(instead = listOf("read", "walk")))
        assertTrue(tick(100) { PauseService.requested == "news" })
        assertEquals(15, PauseService.limit)
        val intent = shadowOf(app).nextStartedActivity
        assertEquals("news", intent.getStringExtra("target"))
        val pause = Robolectric.buildActivity(PauseActivity::class.java, intent).setup()
        try {
            assertSame(pause.get(), PauseActivity.current)
            val first = pause.get().suggestions().single()
            assertTrue(first, first in listOf("Instead: read", "Instead: walk"))
            pause.recreate()
            assertEquals("A turn of the phone keeps it", first, pause.get().suggestions().single())
            store.open("news", 15)
            assertTrue("An ordinary opening ends at the limit", app.canPause("news"))
            store.open("news", EXTRA, extra = true)
            assertFalse(app.canPause("news"))
            org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMinutes(5))
            assertTrue(app.canPause("news"))
        } finally { pause.pause().stop().destroy() }
    }

    @Test fun fallbackSaysTheSameAndGivesExtraMinutes() = inFrontFor(20) {
        LookStore(app).save(Look(instead = listOf("read")))
        // No pause screen is ever built here, so Solo falls back to the overlay.
        fun windows() = WindowInspector.getGlobalWindowViews().filterIsInstance<ScrollView>()
        fun texts() = windows().single().getChildAt(0).let { it as LinearLayout }
            .let { layout -> (0 until layout.childCount).map(layout::getChildAt).filterIsInstance<TextView>() }
        assertTrue(tick(100) { windows().isNotEmpty() })
        assertEquals("You have used your 15 minutes in news today", texts().first().text.toString())
        assertEquals(1, texts().count { it.text.toString() == "Instead: read" })
        assertTrue(tick(40) { texts().any { it.text.toString() == "5 more minutes" && it.isEnabled } })
        texts().single { it.text.toString() == "5 more minutes" }.performClick()
        assertTrue(store.isOpen("news", extra = true))
        assertFalse(tick(20) { windows().isNotEmpty() })
    }

    @Test fun usedLimitKeepsEveryExistingSafeguard() = inFrontFor(20) {
        assertTrue(tick(100) { PauseService.requested == "news" })
        assertTrue(app.canPause("news"))
        val lock = shadowOf(app.getSystemService(KeyguardManager::class.java)!!)
        lock.setKeyguardLocked(true)
        assertFalse(app.canPause("news"))
        lock.setKeyguardLocked(false)
        store.save(rules.copy(enabled = false))
        assertFalse(app.canPause("news"))
        store.save(rules)
        val audio = app.getSystemService(AudioManager::class.java)!!
        for (mode in listOf(AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE)) {
            audio.mode = mode
            assertFalse("mode $mode", app.canPause("news"))
        }
    }

    @Test fun anAppUnderSmallErrandsNeverPauses() {
        val both = rules.copy(picked = setOf("news", "other"), mode = Mode.ALWAYS)
        store.save(both)
        inFrontFor(20) {
            assertTrue(tick(100) { PauseService.requested == "news" })
            assertTrue(app.canPause("news"))
            LookStore(app).save(Look(errands = listOf("news")))
            assertFalse(app.canPause("news"))
        }
        inFrontFor(20) { assertFalse(tick(60) { PauseService.requested != null }) }
    }

    @Test fun callKeepsTheLimitAway() {
        app.getSystemService(AudioManager::class.java)!!.mode = AudioManager.MODE_IN_COMMUNICATION
        inFrontFor(20) {
            assertFalse(tick(60) { PauseService.requested != null })
            assertNull(shadowOf(app).nextStartedActivity)
        }
    }

    @Test fun warnsQuietlyOnceBeforeTheLimit() = inFrontFor(11) {
        val manager = app.getSystemService(NotificationManager::class.java)!!
        assertTrue(tick(100) { shadowOf(manager).getNotification(3) != null })
        val notice = shadowOf(manager).getNotification(3)
        assertEquals("4 minutes left in news today", notice.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(notice.channelId).importance)
        assertNull(shadowOf(app).nextStartedActivity)
        manager.cancel(3)
        assertFalse(tick(40) { shadowOf(manager).getNotification(3) != null })
    }

    @Test fun limitsAloneKeepTheWatcherRunning() {
        app.syncSolo(Rules(true, limits = mapOf("news" to 15), setup = true))
        assertEquals(PauseService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
        app.syncSolo(Rules(false, limits = mapOf("news" to 15), setup = true))
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun pauseSaysWhatIsUsedAndNeedsNoReason() {
        compose.mainClock.autoAdvance = false
        var opened = false
        val shown = Rules(seconds = 5, minutes = 15, ask = true).forPause(30)
        assertEquals(5, shown.minutes)
        compose.setContent { SoloTheme { Pause("News", shown, 3, true, {}, limit = 30) { opened = true } } }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("You have used your 30 minutes in News today").assertExists()
        compose.onNodeWithText("Take a moment").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Not now").assertIsEnabled()
        compose.mainClock.advanceTimeBy(5100)
        compose.onNodeWithText("5 more minutes").assertIsEnabled().performClick()
        assertTrue(opened)
    }

    @Test fun limitIsFoundChosenAndRemoved() {
        var saved by mutableStateOf(Rules())
        val list = listOf(App("dialer", "Phone", essential = true), App("news", "News"), App("maps", "Maps"))
        compose.setContent { SoloTheme { Page { LimitPicker(list, saved) { saved = it } } } }
        compose.onNodeWithText("Phone").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("new")
        compose.onNodeWithText("Maps").assertDoesNotExist()
        compose.onNode(hasText("News") and hasClickAction()).performClick()
        compose.onNode(hasText("None") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("90 min") and isSelectable()).performScrollTo().performClick()
        assertEquals(mapOf("news" to 90), saved.limits)
        compose.onNode(hasText("News") and hasText("90 min")).assertExists()
        compose.onNode(hasText("None") and isSelectable()).performScrollTo().performClick()
        assertEquals(emptyMap<String, Int>(), saved.limits)
    }
}

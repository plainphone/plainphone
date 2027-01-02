// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import android.app.Application
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.Store
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [PauseServiceTest.UsageProbe::class])
class PauseServiceTest {
    @Implements(UsageStatsManager::class)
    class UsageProbe {
        companion object { lateinit var read: CountDownLatch }

        @Implementation
        fun queryEvents(begin: Long, end: Long): UsageEvents? {
            read.countDown()
            return null
        }
    }

    @Test fun unlockWithoutBroadcast() = unlock(false)
    @Test fun userPresentBeforeUnlock() = unlock(true)

    private fun unlock(earlyBroadcast: Boolean) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED,
        )
        ShadowSettings.setCanDrawOverlays(true)
        Store(app).save(Rules(true, setOf("news"), setup = true))
        val lock = shadowOf(app.getSystemService(KeyguardManager::class.java)!!)
        val power = app.getSystemService(PowerManager::class.java)!!
        val main = shadowOf(Looper.getMainLooper())
        UsageProbe.read = CountDownLatch(1)
        assertTrue(power.isInteractive)
        lock.setKeyguardLocked(true)
        val service = Robolectric.buildService(PauseService::class.java).create()
        try {
            service.startCommand(0, 1)
            if (earlyBroadcast) app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
            main.idleFor(Duration.ofSeconds(2))
            assertEquals(1L, UsageProbe.read.count)
            lock.setKeyguardLocked(false)
            main.idleFor(Duration.ofMillis(999))
            assertEquals(1L, UsageProbe.read.count)
            main.idleFor(Duration.ofMillis(1))
            assertTrue("No usage read after unlock", UsageProbe.read.await(2, TimeUnit.SECONDS))
        } finally {
            service.destroy()
        }
    }

    private fun granted(): Application {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED,
        )
        ShadowSettings.setCanDrawOverlays(true)
        Store(app).save(Rules(true, setOf("news"), setup = true))
        UsageProbe.read = CountDownLatch(1)
        return app
    }

    @Test fun promotionFailureReportsStoppedInsteadOfMissingAccess() {
        val app = granted()
        val service = Robolectric.buildService(PauseService::class.java).create()
        try {
            shadowOf(service.get()).setThrowInStartForeground(SecurityException())
            service.startCommand(0, 1)
            val manager = app.getSystemService(android.app.NotificationManager::class.java)!!
            val notice = shadowOf(manager).getNotification(2)
            assertEquals("Pauses stopped. Open Plainphone to start them again.",
                notice?.extras?.getString(android.app.Notification.EXTRA_TITLE))
        } finally { service.destroy() }
    }

    @Test fun promotesEvenWhenSwitchWasTurnedOffDuringStart() {
        val app = granted()
        Store(app).save(Rules())
        val service = Robolectric.buildService(PauseService::class.java).create()
        try {
            service.startCommand(0, 1)
            assertEquals(WATCH_ID, shadowOf(service.get()).lastForegroundNotificationId)
        } finally { service.destroy() }
    }

    @Test fun widgetRetriesStoppedWatcher() {
        val app = granted()
        org.plainphone.solo.time.SoloWidget().onUpdate(app,
            android.appwidget.AppWidgetManager.getInstance(app), intArrayOf(1))
        assertEquals(PauseService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
    }

    @Test fun homeReadsOnceUntilCacheExpires() {
        val app = granted()
        UsageProbe.read = CountDownLatch(2)
        org.plainphone.solo.time.Usage.load(app, fresh = true)
        org.plainphone.solo.time.Usage.load(app)
        assertEquals(1L, UsageProbe.read.count)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        org.plainphone.solo.time.Usage.load(app)
        assertEquals(0L, UsageProbe.read.count)
    }

    @Test fun callPlaybackBlocksEvenInNormalMode() {
        val app = granted()
        val audio = app.getSystemService(android.media.AudioManager::class.java)!!
        for (usage in listOf(1, 2, 3, 6)) {
            shadowOf(audio).setActivePlaybackConfigurationsFor(listOf(
                android.media.AudioAttributes.Builder().setUsage(usage).build()))
            assertEquals("usage $usage", usage == 1, app.audioMode() == 0)
        }
    }

    @Test fun fallbackHasNamedWindowAndExplainsWait() {
        val app = granted()
        val overlay = org.plainphone.solo.pause.PauseOverlay(app)
        try {
            overlay.show("news")
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(overlay.visible)
            val root = android.view.inspector.WindowInspector.getGlobalWindowViews()
                .filterIsInstance<android.widget.ScrollView>().single()
            assertEquals("Take a moment", (root.layoutParams as android.view.WindowManager.LayoutParams).title)
            val layout = root.getChildAt(0) as android.widget.LinearLayout
            val buttons = (0 until layout.childCount).map { layout.getChildAt(it) }.filterIsInstance<android.widget.Button>()
            assertEquals("Open in 10 s", buttons.first().text.toString())
            assertEquals("Not now", buttons.last().text.toString())
            assertFalse(buttons.first().isEnabled)
            assertTrue(buttons.last().isEnabled)
        } finally { overlay.hide() }
    }
}

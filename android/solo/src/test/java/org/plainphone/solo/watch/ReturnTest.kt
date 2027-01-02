// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import android.os.Process
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.Store
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowUsageStatsManager

/** The running service, from an opening that runs out while another app is in front. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReturnTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val main = shadowOf(Looper.getMainLooper())
    private val store = Store(app)
    private val zone = TimeZone.getDefault()

    @Before fun grantAndKeepAwayFromMidnight() {
        val hours = 12 - Instant.now().atZone(ZoneOffset.UTC).hour
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%+d".format(hours)))
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        ShadowSettings.setCanDrawOverlays(true)
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 1)
    }

    @After fun restoreZone() = TimeZone.setDefault(zone)

    private fun front(pkg: String, ago: Long = 0) = shadowOf(app.getSystemService(UsageStatsManager::class.java)!!)
        .addEvent(ShadowUsageStatsManager.EventBuilder.buildEvent().setPackage(pkg).setClass("Main")
            .setTimeStamp(System.currentTimeMillis() - ago).setEventType(Event.ACTIVITY_RESUMED).build())

    private lateinit var worker: ExecutorService

    private fun watch(): ServiceController<PauseService> = Robolectric.buildService(PauseService::class.java).create().also {
        worker = PauseService::class.java.getDeclaredField("worker").apply { isAccessible = true }.get(it.get()) as ExecutorService
    }

    /** Half a second at a time. Waits for the service's own thread, so a slow machine sees the same as a fast one. */
    private fun tick(times: Int = 8, done: () -> Boolean = { false }): Boolean {
        repeat(times) {
            // A pause takes two turns: one to see the app and one to confirm it.
            repeat(2) {
                main.idle()
                worker.submit { }.get(30, TimeUnit.SECONDS)
            }
            main.idle()
            if (done()) return true
            main.idleFor(Duration.ofMillis(500))
        }
        return done()
    }

    private fun paused() = PauseService.requested == "news"

    /** Opens news, leaves it with about [left] seconds to go and comes back [away] seconds later. */
    private fun trip(away: Long, left: Long = 20, meanwhile: () -> Unit = {}, back: () -> Unit) {
        store.save(Rules(true, setOf("news"), setup = true))
        store.open("news", 5)
        front("news")
        val service = watch()
        try {
            service.startCommand(0, 1)
            tick { PauseService.running }
            assertFalse(tick { paused() })
            ShadowSystemClock.advanceBy(Duration.ofSeconds(292 - left))
            assertFalse(tick(4) { paused() })
            front("notes")
            tick(4)
            meanwhile()
            ShadowSystemClock.advanceBy(Duration.ofSeconds(away))
            tick(1)
            front("news")
            back()
        } finally { service.destroy() }
    }

    @Test fun shortTripPastExpiryIsQuietAndThenThePauseComes() = trip(30) {
        assertFalse("No pause on return", tick(20) { paused() })
        assertFalse(store.isOpen("news"))
        ShadowSystemClock.advanceBy(Duration.ofSeconds(60))
        assertTrue("The pause still comes", tick(40) { paused() })
    }

    // Back within a minute of expiry, but away for longer than one.
    @Test fun longTripBringsThePause() = trip(80, left = 50) { assertTrue(tick(40) { paused() }) }

    @Test fun shortLockInTheAppIsQuiet() = lock(30) { assertFalse(tick(20) { paused() }) }

    @Test fun longLockInTheAppIsNot() = lock(80, left = 50) { assertTrue(tick(40) { paused() }) }

    /** Locks the phone with news in front and about [left] seconds to go. Android reports news a moment after unlock. */
    private fun lock(away: Long, left: Long = 20, back: () -> Unit) {
        store.save(Rules(true, setOf("news"), setup = true))
        store.open("news", 5)
        front("news")
        val service = watch()
        try {
            service.startCommand(0, 1)
            assertFalse(tick { paused() })
            ShadowSystemClock.advanceBy(Duration.ofSeconds(292 - left))
            tick(4)
            assertTrue(store.isOpen("news"))
            app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            main.idle()
            ShadowSystemClock.advanceBy(Duration.ofSeconds(away))
            app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
            assertFalse(tick(4) { paused() })
            front("news")
            back()
        } finally { service.destroy() }
    }

    @Test fun longCallIsQuietFromItsEnd() {
        val audio = app.getSystemService(AudioManager::class.java)!!
        trip(900, meanwhile = { audio.mode = AudioManager.MODE_IN_CALL; tick(2) }) {
            audio.mode = AudioManager.MODE_NORMAL
            assertFalse(tick(40) { paused() })
            ShadowSystemClock.advanceBy(Duration.ofSeconds(60))
            assertTrue(tick(40) { paused() })
        }
    }

    // The limit has an hour behind it, so it is used from the first read.
    @Test fun usedLimitIsNotQuiet() {
        val rules = Rules(true, setOf("news"), limits = mapOf("news" to 15), setup = true)
        store.save(rules)
        store.open("news", 5, extra = true)
        front("news", ago = 3_600_000)
        val service = watch()
        try {
            service.startCommand(0, 1)
            assertFalse(tick(20) { paused() })
            ShadowSystemClock.advanceBy(Duration.ofSeconds(270))
            tick(4)
            front("notes")
            tick(4)
            ShadowSystemClock.advanceBy(Duration.ofSeconds(30))
            tick(1)
            front("news")
            assertTrue(tick(20) { paused() })
            assertEquals(15, PauseService.limit)
        } finally { service.destroy() }
    }
}

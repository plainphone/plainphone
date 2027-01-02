// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import android.app.Application
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Looper
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.pause.PauseActivity
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.Store
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowUsageStatsManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [LaunchTest.Stream::class])
class LaunchTest {
    @Implements(UsageStatsManager::class)
    class Stream : ShadowUsageStatsManager() {
        companion object {
            @Volatile var verified = false
            var switchApp = false
        }

        @Implementation
        public override fun queryEvents(begin: Long, end: Long): UsageEvents {
            val check = end - begin in 10_000L..15_000L
            if (check && switchApp) addEvent(EventBuilder.buildEvent().setTimeStamp(end - 1)
                .setEventType(UsageEvents.Event.ACTIVITY_RESUMED).setPackage("other").setClass("Inbox").build())
            val result = super.queryEvents(begin, end)
            if (check) verified = true
            return result
        }
    }

    private fun launch(switchApp: Boolean) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        ShadowSettings.setCanDrawOverlays(true)
        Store(app).save(Rules(true, setOf("news"), setup = true))
        Stream.verified = false
        Stream.switchApp = switchApp
        shadowOf(app.getSystemService(UsageStatsManager::class.java)!!).addEvent(
            ShadowUsageStatsManager.EventBuilder.buildEvent().setTimeStamp(System.currentTimeMillis() - 1500)
                .setEventType(UsageEvents.Event.ACTIVITY_RESUMED).setPackage("news").setClass("Reader").build())
        val service = Robolectric.buildService(PauseService::class.java).create()
        try {
            service.startCommand(0, 1)
            val main = shadowOf(Looper.getMainLooper())
            val stop = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while ((!Stream.verified || (!switchApp && PauseService.requested == null)) && System.nanoTime() < stop) {
                main.idle()
                Thread.yield()
            }
            main.idle()
            assertTrue("No second foreground read", Stream.verified)
            val intent = shadowOf(app).nextStartedActivity
            if (switchApp) {
                assertNull(intent)
                assertNull(PauseService.requested)
                return
            }
            assertEquals("news", intent.getStringExtra("target"))
            val pause = Robolectric.buildActivity(PauseActivity::class.java, intent).setup()
            try {
                assertSame(pause.get(), PauseActivity.current)
                val audio = service.get().getSystemService(AudioManager::class.java)!!
                shadowOf(audio).setActivePlaybackConfigurationsFor(listOf(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()), true)
                main.idle()
                assertTrue(pause.get().isFinishing)
                assertNull(PauseService.requested)
            } finally { pause.pause().stop().destroy() }
        } finally { service.destroy() }
    }

    @Test fun takeoverAtFinalReadCancelsLaunch() = launch(true)
    @Test fun playbackCallbackClosesPauseBeforeNextTick() = launch(false)
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import android.app.AppOpsManager
import android.app.Application
import android.app.KeyguardManager
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.os.Looper
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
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
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowUsageStatsManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UnlockTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val main = shadowOf(Looper.getMainLooper())

    // Android resumes the front app before it reports the keyguard as gone.
    @Test fun appResumedJustBeforeUnlockStillGetsAPause() =
        assertEquals(PauseActivity::class.java.name, unlockInto("news")?.component?.className)

    @Test fun unlockIntoAnotherAppGetsNoPause() = assertNull(unlockInto("notes"))

    private fun unlockInto(pkg: String): Intent? {
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED,
        )
        ShadowSettings.setCanDrawOverlays(true)
        Store(app).save(Rules(true, setOf("news"), setup = true))
        val usage = app.getSystemService(UsageStatsManager::class.java)!!
        val lock = shadowOf(app.getSystemService(KeyguardManager::class.java)!!)
        fun event(type: Int, name: String) = shadowOf(usage).addEvent(
            ShadowUsageStatsManager.EventBuilder.buildEvent().setTimeStamp(System.currentTimeMillis())
                .setPackage(name).setClass("Main").setEventType(type).build(),
        )
        event(Event.ACTIVITY_RESUMED, "news")
        Thread.sleep(5)
        event(Event.KEYGUARD_SHOWN, "android")
        lock.setKeyguardLocked(true)
        val service = Robolectric.buildService(PauseService::class.java).create()
        try {
            service.startCommand(0, 1)
            main.idle()
            Thread.sleep(5)
            event(Event.ACTIVITY_RESUMED, pkg)
            Thread.sleep(5)
            main.idleFor(Duration.ofSeconds(1))
            lock.setKeyguardLocked(false)
            main.idleFor(Duration.ofSeconds(1))
            repeat(100) {
                main.idle()
                shadowOf(app).nextStartedActivity?.let { return it }
                Thread.sleep(10)
            }
            return null
        } finally {
            service.destroy()
        }
    }
}

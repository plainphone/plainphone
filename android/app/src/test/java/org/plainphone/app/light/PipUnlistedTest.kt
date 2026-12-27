// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.light

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.os.Process
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder
import org.robolectric.util.ReflectionHelpers

/**
 * Android 10 can stop listing a floating window the moment System UI's close menu goes away, 3.5 s
 * after the window floated in, while the app plays on in it. In emulator runs 51953685423,
 * 51953028459, 51759529426, 51009470196 and 51009410337 every dismiss was refused, then the guard
 * logged "pip: no window" and took the player for gone, while Android's activity manager still had it
 * pinned and visible 37 s later. In run 50874161920 the window stayed listed, and the last re-check
 * closed it by starting the player again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [29],
    shadows = [GuardServiceTest.ServiceShadow::class, GuardServiceTest.WindowShadow::class, PipRootDismissTest.NodeShadow::class],
)
class PipUnlistedTest {
    private val player = "org.plainphone.fixture"
    private lateinit var service: GuardService
    private lateinit var shadow: GuardServiceTest.ServiceShadow
    private val looper get() = shadowOf(Looper.getMainLooper())

    @Before fun setUp() {
        PipRootDismissTest.NodeShadow.performed.clear()
        PipRootDismissTest.NodeShadow.onRootAction = { false }
        service = Robolectric.buildService(GuardService::class.java).create().get()
        usageAccess(AppOpsManager.MODE_IGNORED) // Robolectric allows it when it was never set.
        service.getSharedPreferences("plainphone_light_setup", Context.MODE_PRIVATE).edit().putBoolean("complete", true).apply()
        LightSetup.agreeToDisclosure(service, LightSetup.Step.GUARD)
        shadow = Shadow.extract(service)
        val launcher = ComponentName(player, "$player.PlayerActivity")
        shadowOf(service.packageManager).apply {
            addActivityIfNotPresent(launcher)
            addIntentFilterForActivity(launcher, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        looper.idleFor(Duration.ofSeconds(10))
    }

    private fun sealedNode(pkg: String, windowId: Int) = AccessibilityNodeInfo.obtain().apply {
        packageName = pkg
        ReflectionHelpers.setField(this, "mWindowId", windowId)
        ReflectionHelpers.setField(this, "mConnectionId", 7)
        ReflectionHelpers.setField(this, "mSealed", true)
    }

    private fun window(rootPkg: String?, id: Int, pip: Boolean = true) = AccessibilityWindowInfo.obtain().also {
        Shadow.extract<GuardServiceTest.WindowShadow>(it).apply {
            rootNode = rootPkg?.let { p -> sealedNode(p, id) }
            this.pip = pip
            windowId = id
        }
    }

    private fun show(vararg windows: AccessibilityWindowInfo) {
        shadow.windowList = windows.toList()
        service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED))
    }

    private fun block(vararg pkgs: String) {
        service.getSharedPreferences("plainphone_light", Context.MODE_PRIVATE).edit().putStringSet("blocked", pkgs.toSet()).commit()
        looper.idle()
    }

    /** The player floats, is blocked, and System UI refuses each dismiss while its menu shows. */
    private fun blockFloatingPlayer() {
        shadow.root = sealedNode(service.packageName, 4)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected") // watches the plan
        service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = player })
        show(window(player, 9, pip = false))
        show(window(PipGuard.SYSTEM_UI, 12))
        block(player)
        looper.idleFor(Duration.ofSeconds(3))
        assertEquals("not started while the window is listed", 0, playerStarts())
    }

    /** The player in front, as Android reports it after an expand. */
    private fun playerInFront() =
        service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = player })

    private fun playerStarts() = generateSequence { shadowOf(service.application).nextStartedActivity }
        .count { it.component?.packageName == player }

    private fun usageAccess(mode: Int) = shadowOf(service.getSystemService(AppOpsManager::class.java))
        .setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), service.packageName, mode)

    private fun usageEvent(type: Int) {
        looper.idleFor(Duration.ofMillis(10)) // Events come back in time order.
        usageAccess(AppOpsManager.MODE_ALLOWED)
        shadowOf(service.getSystemService(UsageStatsManager::class.java)).addEvent(
            EventBuilder.buildEvent().setPackage(player).setClass("PlayerActivity")
                .setTimeStamp(System.currentTimeMillis() - 100).setEventType(type).build(),
        )
    }

    @Test fun `a blocked player that Android stops listing is brought back under its stop screen`() {
        blockFloatingPlayer()
        show() // System UI's menu closes, and no pinned window is listed any more.
        looper.idleFor(Duration.ofSeconds(7))
        assertEquals("started once, which closes the floating window", 1, playerStarts())
        playerInFront()
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals("not again", 0, playerStarts())
    }

    @Test fun `the start waits until Android no longer holds back starts after Home`() {
        blockFloatingPlayer() // The stop screen pressed Home 3 s ago.
        assertTrue(AccessibilityService.GLOBAL_ACTION_HOME in shadow.globalActions)
        show()
        looper.idleFor(Duration.ofMillis(2_100)) // 5.1 s after Home, at the edge of the 5 s hold.
        assertEquals("Android would drop it without an error", 0, playerStarts())
        looper.idleFor(Duration.ofSeconds(2))
        assertEquals(1, playerStarts())
    }

    @Test fun `a start that Android held back is repeated, but not forever`() {
        blockFloatingPlayer()
        show()
        looper.idleFor(Duration.ofSeconds(7))
        assertEquals(1, playerStarts())
        looper.idleFor(Duration.ofSeconds(120))
        assertEquals("two more, and then given up", 2, playerStarts())
    }

    @Test fun `a player that came to the front by its usage events is not started again`() {
        blockFloatingPlayer()
        usageEvent(UsageEvents.Event.ACTIVITY_PAUSED)
        show()
        looper.idleFor(Duration.ofSeconds(5))
        assertEquals(1, playerStarts())
        usageEvent(UsageEvents.Event.ACTIVITY_RESUMED)
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals(0, playerStarts())
    }

    @Test fun `a window that leaves the list because it was expanded is not a lost one`() {
        blockFloatingPlayer()
        looper.idleFor(Duration.ofSeconds(14)) // The last re-check starts the player; the dismisses were all refused.
        assertEquals(1, playerStarts())
        show()
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals(0, playerStarts())
    }

    /**
     * With two launchers and no default, Home opens Android's chooser (package "android"). It lies beneath the
     * player, so its window event can come before the pinned window does. In emulator run 51958900304 the guard
     * took it for the floating app ("com.android.systemui#13@1 as android") and left the player floating.
     */
    @Test fun `Android's launcher chooser is not taken for the floating app`() {
        shadow.root = sealedNode(service.packageName, 4)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected") // watches the plan
        playerInFront()
        service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = "android" })
        show(window(PipGuard.SYSTEM_UI, 12))
        block(player)
        looper.idleFor(Duration.ofSeconds(17)) // The last re-check starts the floating app, 15.5 s after the first dismiss.
        assertEquals(1, playerStarts())
    }

    @Test fun `a player that floats again after it was expanded, and is lost again, is brought back again`() {
        blockFloatingPlayer()
        looper.idleFor(Duration.ofSeconds(14)) // The last re-check starts the player.
        assertEquals(1, playerStarts())
        usageEvent(UsageEvents.Event.ACTIVITY_RESUMED)
        usageEvent(UsageEvents.Event.ACTIVITY_PAUSED)
        show()
        looper.idleFor(Duration.ofSeconds(20))
        assertEquals("not at once", 0, playerStarts())
        looper.idleFor(Duration.ofSeconds(12))
        assertEquals(1, playerStarts())
    }

    @Test fun `a player that was expanded and covered is not started again with usage access`() {
        blockFloatingPlayer()
        looper.idleFor(Duration.ofSeconds(14))
        assertEquals(1, playerStarts())
        usageEvent(UsageEvents.Event.ACTIVITY_RESUMED)
        usageEvent(UsageEvents.Event.ACTIVITY_PAUSED)
        usageEvent(UsageEvents.Event.ACTIVITY_STOPPED)
        show()
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals(0, playerStarts())
    }

    @Test fun `without usage access the guard gives up after a minute`() {
        blockFloatingPlayer()
        show()
        repeat(13) { // Home every 5 s holds the start back; with no default launcher it opens the chooser.
            service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = "android" })
            looper.idleFor(Duration.ofSeconds(5))
        }
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals("the child can have closed it long ago", 0, playerStarts())
    }

    @Test @Config(sdk = [30])
    fun `only Android 10 loses a floating window like this`() {
        blockFloatingPlayer()
        show()
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals(0, playerStarts())
    }

    @Test fun `a player that floats unlisted with usage access is brought back too`() {
        blockFloatingPlayer()
        usageEvent(UsageEvents.Event.ACTIVITY_PAUSED)
        show()
        looper.idleFor(Duration.ofSeconds(5))
        assertEquals(1, playerStarts())
    }

    @Test fun `a player whose floating window was closed is not started again`() {
        blockFloatingPlayer()
        usageEvent(UsageEvents.Event.ACTIVITY_STOPPED)
        show()
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals(0, playerStarts())
    }

    @Test fun `a player that is allowed again is left alone`() {
        blockFloatingPlayer()
        show()
        block()
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals(0, playerStarts())
    }

    @Test fun `a window that is listed again is not taken for a lost one`() {
        blockFloatingPlayer()
        show()
        looper.idleFor(Duration.ofSeconds(1))
        show(window(PipGuard.SYSTEM_UI, 12))
        // Its stop screen pressed Home again, so a lost window would be started 6 s from now. The last
        // re-check of a listed window starts it too, but only after 15.5 s.
        looper.idleFor(Duration.ofSeconds(9))
        assertEquals(0, playerStarts())
    }
}

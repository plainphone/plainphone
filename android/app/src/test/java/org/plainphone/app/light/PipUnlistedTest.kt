// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.light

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
        service.getSharedPreferences("plainphone_light_setup", Context.MODE_PRIVATE).edit().putBoolean("complete", true).apply()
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

    private fun playerStarts() = generateSequence { shadowOf(service.application).nextStartedActivity }
        .count { it.component?.packageName == player }

    private fun usageEvent(type: Int) {
        shadowOf(service.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), service.packageName, AppOpsManager.MODE_ALLOWED,
        )
        shadowOf(service.getSystemService(UsageStatsManager::class.java)).addEvent(
            EventBuilder.buildEvent().setPackage(player).setClass("PlayerActivity")
                .setTimeStamp(System.currentTimeMillis() - 100).setEventType(type).build(),
        )
    }

    @Test fun `a blocked player that Android stops listing is brought back under its stop screen`() {
        blockFloatingPlayer()
        show() // System UI's menu closes, and no pinned window is listed any more.
        looper.idleFor(Duration.ofSeconds(5))
        assertEquals("started once, which closes the floating window", 1, playerStarts())
        looper.idleFor(Duration.ofSeconds(70))
        assertEquals("not again", 0, playerStarts())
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
        looper.idleFor(Duration.ofSeconds(3))
        // The last re-check of a listed window starts it, but only after 15.5 s.
        assertEquals(0, playerStarts())
    }
}

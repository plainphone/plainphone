// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Notices when a chosen website is open in a known browser, and shows the pause.
 * The address is compared and forgotten. Nothing is logged, stored or sent.
 */
class SiteService : AccessibilityService() {
    companion object {
        private const val SOLO_MS = 2000L
        var running: SiteService? by mutableStateOf(null)
            private set
    }

    private val main = Handler(Looper.getMainLooper())
    private val choices by lazy { Choices(this) }
    private var solo: Solo? = null
    private var soloRead = Long.MIN_VALUE
    private var window: AccessibilityNodeInfo? = null
    private var stopListening: (() -> Unit)? = null
    private var soon = false
    private val look = Runnable {
        soon = false
        check()
    }

    override fun onServiceConnected() {
        running = this
        stopListening?.invoke()
        stopListening = onCallChange {
            callBlocks()
            planAfterCall()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (choices.consent != true || event.packageName?.toString() !in Browsers.all) return
        if (window?.windowId != event.windowId) window = Browsers.top(event) ?: return
        if (soon) return
        plan(150)
        soon = true
    }

    /** One look later, in place of any other. It waits while the phone sleeps and never wakes it. */
    fun plan(millis: Long) {
        if (soon) return
        main.removeCallbacks(look)
        main.postDelayed(look, millis)
    }

    private fun planAfterCall() = Calls.quietLeft().let { if (it > 0) plan(it) }

    private fun check() {
        val top = window ?: return
        if (choices.consent != true || PauseActivity.showing || !getSystemService(PowerManager::class.java)!!.isInteractive) return
        // Android refuses when the window is gone or no longer in front.
        val pkg = if (top.refresh()) top.packageName?.toString() else null
        val shown = pkg?.let { Browsers.address(top, it) }
        if (shown == null) {
            window = null
            return
        }
        val host = host(shown) ?: return
        val own = choices.own
        val site = Sites.at(host, own) ?: return
        val open = Openings.left(site.name)
        if (open > 0) return plan(open)
        if (callBlocks()) return planAfterCall()
        // Solo is only asked when the address could matter.
        val rules = solo() ?: return
        // When the whole browser has a pause, Solo already shows it.
        if (pkg in rules.picked || !site.chosen(rules.picked, own)) return
        if (!rules.now) {
            // No sooner than the next time Solo is asked.
            if (rules.next > 0) plan(rules.next.coerceAtLeast(SOLO_MS))
            return
        }
        PauseActivity.request = PauseActivity.Request(site.name, rules)
        runCatching { startActivity(Intent(this, PauseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun solo(): Solo? {
        val now = SystemClock.elapsedRealtime()
        if (soloRead == Long.MIN_VALUE || now - soloRead >= SOLO_MS) {
            solo = Solo.read(this)
            soloRead = now
        }
        return solo
    }

    override fun onInterrupt() = Unit

    private fun gone() {
        main.removeCallbacks(look)
        soon = false
        window = null
        stopListening?.invoke()
        stopListening = null
        if (running === this) running = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        gone()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        gone()
        super.onDestroy()
    }
}

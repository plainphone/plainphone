// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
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
    private var waiting: String? = null
    private val look = Runnable {
        waiting?.let { pkg ->
            waiting = null
            check(pkg)
        }
    }

    override fun onServiceConnected() { running = this }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in Browsers.all || waiting != null) return
        waiting = pkg
        main.postDelayed(look, 150)
    }

    private fun check(pkg: String) {
        if (choices.consent != true || PauseActivity.showing) return
        val root = rootInActiveWindow?.takeIf { it.packageName == pkg } ?: return
        val host = Browsers.address(root, pkg)?.let(::host) ?: return
        val own = choices.own
        // Solo is only asked when the address could matter.
        if (own.none { host == it || host.endsWith(".$it") } && Sites.known.none { it.covers(host) }) return
        val rules = solo() ?: return
        // When the whole browser has a pause, Solo already shows it.
        if (!rules.now || pkg in rules.picked) return
        val site = Sites.paused(rules.picked, own).find { it.covers(host) } ?: return
        if (Openings.isOpen(site.name) || inCall()) return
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

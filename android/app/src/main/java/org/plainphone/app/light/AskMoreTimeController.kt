// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.light

import android.content.Context
import android.util.Log
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import org.plainphone.app.ConfigStore
import org.plainphone.app.home.HomeActivity
import org.plainphone.app.sync.PlainphoneApi
import org.plainphone.app.sync.SyncScheduler
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.sync.TimeLimits
import org.plainphone.app.time.MoreTime
import org.plainphone.app.time.MoreTimeOutbox
import org.plainphone.app.time.TimeGuard
import org.plainphone.app.time.TrustedClock

/**
 * The stop screen's side of asking for more time for [pkg]. Blocking: call off the main thread.
 * The ask is saved before anything is sent, so going offline never loses it; the sync loop sends
 * what this could not.
 */
internal class AskMoreTimeController(context: Context, private val pkg: String) {
    private val app = context.applicationContext
    private val store = SyncStore(app)

    /** The current state, after sending saved asks and fetching answers. Null: no ask on this screen. */
    fun state(online: Boolean = true): MoreTime.Ui? {
        val rules = store.rules() ?: return null
        if (!rules.askMoreTimeEnabled || rules.profile != "child") return null
        val snap = TimeGuard.snapshot(app) ?: return null
        // Which day it is and when the ask was made: the trusted time (time/TrustedClock.kt).
        val time = TrustedClock.of(app).now()
        val now = time.instant
        val today = now.atZone(rules.timezone).toLocalDate()
        if (online) exchange(today)
        val target = MoreTime.target(snap.evaluation, pkg) { store.moreTime.latest(it, today) } ?: return null
        val ui = MoreTime.ui(
            store.moreTime.latest(target, today), today, now.toEpochMilli(),
            snap.limits.capMinutes(target, today), snap.evaluation.remainingFor(pkg),
        ) { ms -> HomeActivity.timeText(app, time.onWallClock(Instant.ofEpochMilli(ms)).atZone(ZoneId.systemDefault()).toLocalTime()) }
        return if (ui == MoreTime.Ui.Offer && needsNameYes(target)) MoreTime.Ui.OfferNamingApp else ui
    }

    /**
     * Saves the ask for whatever is used up, tries to send it at once, and returns the new state.
     *
     * @param nameAgreed the child tapped Send on [MoreTime.Ui.ComposingNamingApp], which says what is sent
     */
    fun ask(reason: String, nameAgreed: Boolean = false): MoreTime.Ui? {
        val rules = store.rules() ?: return null
        // Switched off (or no parent to ask) since the screen was drawn: save nothing.
        if (!rules.askMoreTimeEnabled || rules.profile != "child") return null
        val snap = TimeGuard.snapshot(app) ?: return null
        val time = TrustedClock.of(app).now()
        val today = time.instant.atZone(rules.timezone).toLocalDate()
        val target = MoreTime.target(snap.evaluation, pkg) { null } ?: return state(online = false)
        // The answer changed, or the app's own limit ran out, since the screen was drawn: say it first.
        if (needsNameYes(target) && !nameAgreed) return state(online = false)
        store.moreTime.ask(target, today, reason, time.ms, snap.limits.capMinutes(target, today), nameAgreed)
        if (!exchange(today)) runCatching { SyncScheduler.now(app, "ask for more time") }
        return state(online = false)
    }

    /** Asking for [target] names an app, and there is no yes to sharing app data (Play edition). */
    private fun needsNameYes(target: String) = target != TimeLimits.TOTAL && AppDataConsent.shared(app) == false

    /** Sends saved asks and fetches answers. False when the server could not be reached. */
    private fun exchange(today: java.time.LocalDate): Boolean {
        val token = store.deviceToken() ?: return false
        val api = PlainphoneApi(ConfigStore(app).load().serverUrl, app)
        return try {
            MoreTimeOutbox.send(store.moreTime, api, token, today)
            MoreTimeOutbox.refresh(store.moreTime, api, token, today)
            true
        } catch (e: IOException) {
            Log.i(TAG, "ask for more time: offline (${e.message})")
            false
        }
    }

    private companion object {
        const val TAG = "Plainphone"
    }
}

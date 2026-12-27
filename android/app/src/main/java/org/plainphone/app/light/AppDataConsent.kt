// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.light

import android.annotation.SuppressLint
import android.content.Context
import org.plainphone.app.distribution.Distribution
import org.plainphone.app.sync.SyncScheduler
import org.plainphone.app.sync.SyncStore

/**
 * The child's own answer to whether the list of apps and the minutes of use may leave the phone
 * (Play edition, docs/play/play-edition.md#apps-and-screen-time). It is separate from the guard and
 * from pairing. Only a yes to the current text counts: no answer, Not now, an older text and a yes
 * that was taken back all mean that nothing is collected for the sync or sent.
 * Enforced in one place, [org.plainphone.app.sync.PlainphoneApi]. Cleared on release.
 */
object AppDataConsent {
    private const val PREFS = "plainphone_light_setup" // Released with the rest of the setup answers.
    private const val VERSION = "appDataVersion"
    private const val SHARED = "appDataShared"

    /** Null in the edition that does not ask. */
    fun shared(context: Context): Boolean? {
        val disclosure = Distribution.APP_DATA ?: return null
        val saved = prefs(context)
        return saved.getInt(VERSION, 0) >= disclosure.version && saved.getBoolean(SHARED, false)
    }

    /** Nobody has answered the text as it reads now. */
    fun unanswered(context: Context): Boolean {
        val disclosure = Distribution.APP_DATA ?: return false
        return prefs(context).getInt(VERSION, 0) < disclosure.version
    }

    /** A yes, Not now, or a yes taken back. The parent hears of it with the next sync. */
    @SuppressLint("ApplySharedPref") // The phone can restart right after the answer.
    fun answer(context: Context, share: Boolean) {
        val disclosure = Distribution.APP_DATA ?: return
        prefs(context).edit().putInt(VERSION, disclosure.version).putBoolean(SHARED, share).commit()
        val store = SyncStore(context)
        // The server's list may be old by now, so a later yes sends it again.
        store.forgetReportedApps()
        SyncScheduler.appDataAnswered(context)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

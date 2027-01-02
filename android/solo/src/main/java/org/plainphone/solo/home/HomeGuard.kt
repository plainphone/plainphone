// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import org.plainphone.solo.rules.Store

/**
 * A home screen that cannot draw would leave the phone unusable. After [MAX] starts in a row
 * without a picture it switches itself off, and Android goes back to the phone's own home screen.
 */
object HomeGuard {
    const val MAX = 3

    private fun prefs(context: Context) = context.getSharedPreferences("home_guard", Context.MODE_PRIVATE)

    /** False when the home screen has let go; the caller must finish without drawing. */
    @SuppressLint("ApplySharedPref") // Must be on disk before a crash in the same start can lose it.
    fun starting(context: Context): Boolean {
        val failed = prefs(context).getInt("starts", 0)
        if (failed >= MAX) {
            val store = Store(context)
            val rules = store.read().copy(home = false)
            store.save(rules)
            context.syncHome(rules)
            prefs(context).edit(commit = true) { putInt("starts", 0).putBoolean("gave_up", true) }
            return false
        }
        prefs(context).edit(commit = true) { putInt("starts", failed + 1) }
        return true
    }

    fun drawn(context: Context) = prefs(context).edit { putInt("starts", 0).putBoolean("gave_up", false) }

    fun gaveUp(context: Context) = prefs(context).getBoolean("gave_up", false)
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import org.plainphone.solo.rules.Store

/**
 * A home screen that keeps crashing would leave the phone unusable. After [MAX] starts close together
 * that never [settled] it switches itself off, and Android goes back to the phone's own home screen.
 * Widgets are left out one start earlier, and stay out until the user changes or retries them.
 */
object HomeGuard {
    const val MAX = 3
    const val WIDGET_MAX = MAX - 1
    private const val CLOSE = 3 * 60_000L

    private fun prefs(context: Context) = context.getSharedPreferences("home_guard", Context.MODE_PRIVATE)

    /** False when the home screen has let go; the caller must finish without drawing. */
    @SuppressLint("ApplySharedPref") // Must be on disk before a crash in the same start can lose it.
    fun starting(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val recent = now - prefs(context).getLong("started", 0) in 0..CLOSE
        // Android stops the home screen to replace it. That is no crash, and a new version gets a fresh chance.
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        if (!recent || installed != prefs(context).getLong("installed", 0)) settled(context)
        val failed = prefs(context).getInt("starts", 0)
        if (failed >= MAX) {
            val store = Store(context)
            val rules = store.read().copy(home = false)
            store.save(rules)
            context.syncHome(rules)
            prefs(context).edit(commit = true) { putInt("starts", 0).putBoolean("gave_up", true) }
            return false
        }
        prefs(context).edit(commit = true) { putInt("starts", failed + 1).putLong("started", now).putLong("installed", installed) }
        return true
    }

    /** False when the last starts with widgets all ended before [settled]. */
    @SuppressLint("ApplySharedPref")
    fun widgets(context: Context): Boolean {
        if (widgetsOff(context)) return false
        val failed = prefs(context).getInt("widget_starts", 0)
        val off = failed >= WIDGET_MAX
        prefs(context).edit(commit = true) {
            putInt("widget_starts", if (off) 0 else failed + 1).putBoolean("widgets_off", off)
        }
        return !off
    }

    /** The home screen has been up for a while, or the user left it without a crash. */
    fun settled(context: Context) {
        val p = prefs(context)
        if (p.getInt("starts", 0) != 0 || p.getInt("widget_starts", 0) != 0) {
            p.edit { putInt("starts", 0).putInt("widget_starts", 0) }
        }
    }

    fun widgetsOff(context: Context) = prefs(context).getBoolean("widgets_off", false)

    fun allowWidgets(context: Context) = prefs(context).edit { putInt("widget_starts", 0).putBoolean("widgets_off", false) }

    fun clear(context: Context) = prefs(context).edit { putBoolean("gave_up", false) }

    fun gaveUp(context: Context) = prefs(context).getBoolean("gave_up", false)
}

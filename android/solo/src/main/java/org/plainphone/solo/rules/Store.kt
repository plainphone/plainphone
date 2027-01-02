// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import android.content.Context
import androidx.core.content.edit
import android.os.SystemClock
import android.provider.Settings
import java.time.DayOfWeek
import org.json.JSONArray
import org.json.JSONObject

private fun JSONArray.strings() = List(length()) { get(it) as String }

class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("solo", Context.MODE_PRIVATE)

    fun observe(change: (Rules) -> Unit): () -> Unit {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "rules") change(read())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun read(): Rules = runCatching {
        val o = JSONObject(prefs.getString("rules", null) ?: return Rules())
        fun array(key: String) = if (o.has(key)) o.getJSONArray(key) else JSONArray()
        val defaults = Rules()
        val windows = array("windows")
        Rules(
            enabled = (o.opt("enabled") ?: defaults.enabled) as Boolean,
            picked = array("picked").strings().toSet(),
            mode = Mode.valueOf((o.opt("mode") ?: defaults.mode.name) as String),
            windows = List(windows.length()) { i ->
                val w = windows.getJSONObject(i)
                Window(w.get("start") as Int, w.get("end") as Int,
                    w.getJSONArray("days").strings().map(DayOfWeek::valueOf).toSet())
            },
            seconds = (o.opt("seconds") ?: defaults.seconds) as Int,
            minutes = (o.opt("minutes") ?: defaults.minutes) as Int,
            ask = (o.opt("ask") ?: defaults.ask) as Boolean,
            setup = (o.opt("setup") ?: defaults.setup) as Boolean,
            home = (o.opt("home") ?: defaults.home) as Boolean,
            favourites = array("favourites").strings(),
            showTime = (o.opt("showTime") ?: defaults.showTime) as Boolean,
            tipDismissed = (o.opt("tipDismissed") ?: defaults.tipDismissed) as Boolean,
        )
    }.getOrDefault(Rules())

    fun save(r: Rules) {
        val json = JSONObject().put("enabled", r.enabled).put("picked", JSONArray(r.picked))
            .put("mode", r.mode.name).put("seconds", r.seconds).put("minutes", r.minutes)
            .put("ask", r.ask).put("setup", r.setup).put("home", r.home)
            .put("favourites", JSONArray(r.favourites)).put("showTime", r.showTime)
            .put("tipDismissed", r.tipDismissed).put("windows", JSONArray(r.windows.map { w ->
                JSONObject().put("start", w.start).put("end", w.end)
                    .put("days", JSONArray(w.days.map { it.name }))
            }))
        prefs.edit { putString("rules", json.toString()) }
    }

    private fun boot() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    fun open(pkg: String, minutes: Int) {
        val json = JSONObject().put("boot", boot()).put("start", SystemClock.elapsedRealtime())
            .put("minutes", minutes)
        prefs.edit { putString("open.$pkg", json.toString()) }
    }

    fun isOpen(pkg: String): Boolean = runCatching {
        val json = JSONObject(prefs.getString("open.$pkg", null) ?: return false)
        Opening(json.getInt("boot"), json.getLong("start"), json.getInt("minutes"))
            .active(boot(), SystemClock.elapsedRealtime())
    }.getOrDefault(false)
}

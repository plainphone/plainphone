// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import android.content.Context
import androidx.core.content.edit
import android.os.SystemClock
import android.provider.Settings
import java.time.DayOfWeek
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.plainphone.solo.home.LookStore

private fun JSONArray.strings() = List(length()) { get(it) as String }

class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("solo", Context.MODE_PRIVATE)

    fun observe(change: (Rules) -> Unit): () -> Unit {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "rules") change(read())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        // The errands are kept with the look of the home screen.
        val look = LookStore(context).observe { change(read()) }
        return {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            look()
        }
    }

    fun read(): Rules = (prefs.getString("rules", null)?.let(::parse) ?: Rules())
        .copy(errands = LookStore(context).read().free)

    fun save(r: Rules) = prefs.edit { putString("rules", json(r).toString()) }

    companion object {
        fun parse(text: String): Rules? = runCatching {
            val o = JSONObject(text)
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
                limits = limits(o.optJSONObject("limits")),
            )
        }.getOrNull()

        // A limit that cannot be read is dropped. It must not take the other rules with it.
        private fun limits(o: JSONObject?) = buildMap<String, Int> {
            o?.keys()?.forEach { pkg -> (o.opt(pkg) as? Int)?.takeIf { it in LIMITS }?.let { put(pkg, it) } }
        }

        fun json(r: Rules): JSONObject = JSONObject().put("enabled", r.enabled).put("picked", JSONArray(r.picked))
                .put("mode", r.mode.name).put("seconds", r.seconds).put("minutes", r.minutes)
                .put("ask", r.ask).put("setup", r.setup).put("home", r.home)
                .put("favourites", JSONArray(r.favourites)).put("showTime", r.showTime)
                .put("tipDismissed", r.tipDismissed)
                .put("limits", JSONObject(r.limits)).put("windows", JSONArray(r.windows.map { w ->
                    JSONObject().put("start", w.start).put("end", w.end)
                        .put("days", JSONArray(w.days.map { it.name }))
                }))
    }

    private fun boot() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    /** [extra] is time beyond the daily limit. An ordinary opening ends at the limit. */
    fun open(pkg: String, minutes: Int, extra: Boolean = false) {
        val json = JSONObject().put("boot", boot()).put("start", SystemClock.elapsedRealtime())
            .put("minutes", minutes).put("extra", extra)
        prefs.edit { putString("open.$pkg", json.toString()) }
    }

    fun isOpen(pkg: String, extra: Boolean = false) = openUntil(pkg, extra) != null

    /** When the running opening ends in elapsed time, or null without one. */
    fun openUntil(pkg: String, extra: Boolean = false): Long? = runCatching {
        val json = JSONObject(prefs.getString("open.$pkg", null) ?: return null)
        Opening(json.getInt("boot"), json.getLong("start"), json.getInt("minutes"))
            .takeIf { (!extra || json.optBoolean("extra")) && it.active(boot(), SystemClock.elapsedRealtime()) }?.end
    }.getOrNull()

    private fun warnings(date: LocalDate) = if (prefs.getString("warned.day", null) != date.toString()) emptySet()
        else prefs.getStringSet("warned", null).orEmpty()

    fun warned(pkg: String, date: LocalDate) = pkg in warnings(date)

    /** One warning per app and day. Earlier days are forgotten. */
    fun markWarned(pkg: String, date: LocalDate) {
        val warned = warnings(date) + pkg
        prefs.edit { putString("warned.day", date.toString()).putStringSet("warned", warned) }
    }
}

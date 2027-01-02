// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.time

import android.app.usage.UsageEvents.Event as AndroidEvent
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import java.time.LocalDate
import java.time.ZonedDateTime
import org.json.JSONObject
import org.plainphone.solo.rules.homes
import org.plainphone.solo.watch.usageAccess

/** Time in front per app over the last two weeks. Only used to order search results. */
fun Context.recentUse(): Map<String, Long> = runCatching {
    if (!usageAccess()) return emptyMap()
    val now = System.currentTimeMillis()
    getSystemService(UsageStatsManager::class.java)!!.queryAndAggregateUsageStats(now - 14 * 86_400_000L, now)
        .mapValues { it.value.totalTimeInForeground }
}.getOrDefault(emptyMap())

object Usage {
    private var cached: Report? = null
    private var expires = 0L

    private fun read(context: Context, start: Long, now: ZonedDateTime): Report? {
        val end = now.toInstant().toEpochMilli()
        val stream = context.getSystemService(UsageStatsManager::class.java)!!.queryEvents(start, end)
            ?: return null
        val raw = AndroidEvent()
        val events = buildList {
            while (stream.getNextEvent(raw)) {
                val kind = when (raw.eventType) {
                    AndroidEvent.ACTIVITY_RESUMED -> Kind.RESUME
                    AndroidEvent.ACTIVITY_PAUSED -> Kind.PAUSE
                    AndroidEvent.ACTIVITY_STOPPED -> Kind.STOP
                    AndroidEvent.KEYGUARD_HIDDEN -> Kind.UNLOCK
                    AndroidEvent.SCREEN_NON_INTERACTIVE, AndroidEvent.KEYGUARD_SHOWN,
                    AndroidEvent.DEVICE_SHUTDOWN, AndroidEvent.DEVICE_STARTUP -> Kind.CUT
                    else -> continue
                }
                add(Event(raw.timeStamp, kind, raw.packageName.orEmpty(), raw.className.orEmpty()))
            }
        }
        return timeline(events, start, end, now.zone, context.homes() + context.packageName + "com.android.systemui")
    }

    /** Today's use for the limits. Like the screen-time page it reads from a day early, for apps open at midnight. */
    fun today(context: Context): Report? = runCatching {
        if (!context.usageAccess()) return null
        val now = ZonedDateTime.now()
        read(context, now.toLocalDate().minusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli(), now)
    }.getOrNull()

    @Synchronized
    fun load(context: Context, fresh: Boolean = false): Report {
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val empty = Report(today, emptyMap(), emptyList())
        if (!context.usageAccess()) {
            cached = null
            return empty
        }
        val elapsed = SystemClock.elapsedRealtime()
        if (!fresh && elapsed < expires) cached?.takeIf { it.today == today }?.let { return it }
        val prefs = context.getSharedPreferences("history", 0)
        val saved = runCatching {
            val json = JSONObject(prefs.getString("days", "{}")!!)
            json.keys().asSequence().associate { key ->
                val day = json.getJSONObject(key)
                LocalDate.parse(key) to Day(day.getLong("minutes"), day.getInt("unlocks"))
            }
        }.getOrDefault(emptyMap())
        val result = runCatching {
            val seeded = prefs.getString("seeded", null) in listOf(today.toString(), today.minusDays(1).toString())
            val start = today.minusDays(if (seeded) 1 else 7).atStartOfDay(now.zone).toInstant().toEpochMilli()
            read(context, start, now) ?: empty
        }.getOrDefault(empty)
        // The extra day seeds intervals across the first displayed midnight.
        val history = combine(saved, result.days.filterKeys { it >= today.minusDays(6) }, today)
        val json = JSONObject()
        history.forEach { (date, day) ->
            json.put(date.toString(), JSONObject().put("minutes", day.minutes).put("unlocks", day.unlocks))
        }
        prefs.edit {
            putString("days", json.toString())
            if (result.days.isNotEmpty()) putString("seeded", today.toString())
        }
        expires = elapsed + 300_000
        return result.copy(days = result.days + history).also { cached = it }
    }
}

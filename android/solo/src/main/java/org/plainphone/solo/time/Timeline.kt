// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Kind { RESUME, PAUSE, UNLOCK, STOP, CUT }
data class Event(val at: Long, val kind: Kind, val pkg: String = "", val activity: String = "")
data class Day(val minutes: Long, val unlocks: Int)
data class Report(val today: LocalDate, val days: Map<LocalDate, Day>, val top: List<Pair<String, Long>>,
    /** Today's time in front in milliseconds. */
    val apps: Map<String, Long> = emptyMap())

fun combine(saved: Map<LocalDate, Day>, fresh: Map<LocalDate, Day>, today: LocalDate): Map<LocalDate, Day> {
    val days = saved.filterKeys { it >= today.minusDays(30) && it < today }.toMutableMap()
    for ((date, day) in fresh) {
        if (date >= today || date < today.minusDays(30)) continue
        val old = days[date]
        days[date] = if (old == null) day else Day(maxOf(old.minutes, day.minutes), maxOf(old.unlocks, day.unlocks))
    }
    return days
}

fun timeline(events: List<Event>, start: Long, end: Long, zone: ZoneId, excluded: Set<String>): Report {
    fun date(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = date(end)
    val used = mutableMapOf<LocalDate, Long>()
    val unlocks = mutableMapOf<LocalDate, Int>()
    val apps = mutableMapOf<String, Long>()
    val active = mutableSetOf<Pair<String, String>>()
    val ordered = events.filter { it.at in start..end }.sortedBy { it.at }

    // A first pause can close a foreground interval that began before the query.
    val seen = mutableSetOf<Pair<String, String>>()
    for (e in ordered) {
        if (e.kind == Kind.CUT || e.kind == Kind.UNLOCK) break
        val key = e.pkg to e.activity
        if (seen.add(key) && e.kind == Kind.PAUSE && e.pkg !in excluded) active.add(key)
    }

    // Retention may have deleted several complete days before the first event.
    var cursor = ordered.firstOrNull()?.at ?: start
    val pendingStops = mutableMapOf<Pair<String, String>, Int>()
    fun advance(until: Long) {
        while (active.isNotEmpty() && cursor < until) {
            val day = date(cursor)
            val midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val stop = minOf(until, midnight)
            val length = stop - cursor
            used[day] = (used[day] ?: 0) + length
            if (day == today) active.map { it.first }.distinct().forEach { pkg ->
                apps[pkg] = (apps[pkg] ?: 0) + length
            }
            cursor = stop
        }
        cursor = until
    }

    for (e in ordered) {
        advance(e.at)
        val day = date(e.at)
        used.putIfAbsent(day, 0)
        val key = e.pkg to e.activity
        when (e.kind) {
            Kind.STOP -> {
                // A previous instance can stop after its replacement has resumed.
                val pending = pendingStops[key] ?: 0
                if (pending == 0) active.remove(key) else pendingStops[key] = pending - 1
            }
            Kind.CUT -> {
                active.clear()
                pendingStops.clear()
            }
            Kind.UNLOCK -> unlocks[day] = (unlocks[day] ?: 0) + 1
            Kind.RESUME -> if (e.pkg !in excluded) active.add(key)
            Kind.PAUSE -> {
                active.remove(key)
                pendingStops[key] = (pendingStops[key] ?: 0) + 1
            }
        }
    }
    advance(end)
    return Report(today, used.mapValues { (date, ms) -> Day(ms / 60_000, unlocks[date] ?: 0) },
        apps.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value / 60_000 }, apps)
}

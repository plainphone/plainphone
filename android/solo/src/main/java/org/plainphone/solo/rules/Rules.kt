// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime

enum class Mode { ALWAYS, TIMES }

data class Window(val start: Int, val end: Int, val days: Set<DayOfWeek>) {
    init { require(start in 0..1439 && end in 0..1439) }

    fun contains(now: ZonedDateTime): Boolean {
        val minute = now.hour * 60 + now.minute
        val day = now.dayOfWeek
        return if (end > start) day in days && minute in start until end
        else (day in days && minute >= start) || (day.minus(1) in days && minute < end)
    }
}

data class Opening(val boot: Int, val start: Long, val minutes: Int) {
    init { require(start >= 0 && minutes in listOf(5, 10, 15)) }
    val end get() = start + minutes * 60_000L
    fun active(currentBoot: Int, elapsed: Long) =
        boot >= 0 && currentBoot == boot && elapsed >= start && elapsed - start < minutes * 60_000L
}

data class Rules(
    val enabled: Boolean = false,
    val picked: Set<String> = emptySet(),
    val mode: Mode = Mode.ALWAYS,
    val windows: List<Window> = emptyList(),
    val seconds: Int = 10,
    val minutes: Int = 5,
    val ask: Boolean = false,
    val setup: Boolean = false,
    val home: Boolean = false,
    val favourites: List<String> = emptyList(),
    val showTime: Boolean = true,
    val tipDismissed: Boolean = false,
    val limits: Map<String, Int> = emptyMap(),
    /** Apps under small errands. They come from the look on every read and are not saved here. */
    val errands: Set<String> = emptySet(),
) {
    init {
        require(seconds in listOf(5, 10, 20, 30) && minutes in listOf(5, 10, 15))
        require(favourites.size <= 8 && limits.values.all { it in LIMITS })
    }

    /** An app to pause or limit. Without one there is no use for usage access or display over other apps. */
    val watching get() = paused.isNotEmpty() || limited.isNotEmpty()

    /** Whether there is anything to watch for. */
    val active get() = enabled && watching

    /** The picked and limited apps without those under small errands. */
    val paused get() = picked - errands
    val limited get() = limits.keys - errands

    fun inSchedule(now: ZonedDateTime) = mode == Mode.ALWAYS || windows.any { it.contains(now) }

    /** Milliseconds until the next chosen time begins, or null without one. */
    fun untilSchedule(now: ZonedDateTime): Long? = if (mode == Mode.ALWAYS) null else (0L..7L).flatMap { day ->
        windows.filter { now.dayOfWeek.plus(day) in it.days }
            .map { now.toLocalDate().plusDays(day).atTime(it.start / 60, it.start % 60).atZone(now.zone) }
    }.map { Duration.between(now, it).toMillis() }.filter { it > 0 }.minOrNull()

    fun isPaused(pkg: String, now: ZonedDateTime, never: NeverPause = NeverPause()) =
        enabled && pkg in paused && pkg !in never && inSchedule(now)
}

object Social {
    val defaults = setOf(
        "com.facebook.katana", "com.facebook.lite", "com.instagram.android", "com.instagram.barcelona",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.snapchat.android",
        "com.twitter.android", "com.reddit.frontpage", "com.linkedin.android", "com.pinterest",
        "com.tumblr", "com.bereal.ft", "xyz.blueskyweb.app",
    )
    val offered = defaults + "com.google.android.youtube"
}

class NeverPause(private val system: Set<String>? = emptySet()) {
    operator fun contains(pkg: String) = system == null || pkg in system || pkg in fixed ||
        pkg.endsWith(".permissioncontroller") || pkg.endsWith(".packageinstaller") ||
        pkg.endsWith(".emergencydialer") || pkg.endsWith(".telephony") || pkg.endsWith(".telecom")

    private companion object {
        val fixed = setOf(
            "org.plainphone.solo", "android", "com.android.settings", "com.android.systemui",
            "com.android.phone", "com.android.providers.telephony", "com.android.server.telecom",
            "com.android.telephony", "com.android.incallui", "com.android.emergency",
            "com.android.emergencydialer", "com.google.android.apps.safetyhub",
            "com.android.cellbroadcastreceiver", "com.google.android.cellbroadcastreceiver",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller", "com.samsung.android.incallui",
            "com.sec.android.app.emergencylauncher", "com.samsung.android.emergency",
        )
    }
}

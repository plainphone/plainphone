// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import java.time.DayOfWeek.*
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    private val now = ZonedDateTime.parse("2026-03-29T01:30+01:00[Europe/Copenhagen]")
    private val rules = Rules(true, setOf("picked", "com.android.settings", "keyboard"))

    @Test fun onlyPickedAndSafe() {
        assertTrue(rules.isPaused("picked", now))
        assertFalse(rules.isPaused("other", now))
        assertFalse(rules.isPaused("com.android.settings", now))
        assertFalse(rules.isPaused("keyboard", now, NeverPause(setOf("keyboard"))))
        listOf("org.plainphone.solo", "com.android.systemui", "com.android.phone",
            "com.android.emergency", "com.android.packageinstaller", "com.android.permissioncontroller",
            "com.android.server.telecom").forEach { assertTrue(it in NeverPause()) }
        assertFalse(rules.isPaused("picked", now, NeverPause(null)))
        assertEquals(14, Social.defaults.size)
        assertEquals(setOf("com.google.android.youtube"), Social.offered - Social.defaults)
    }

    @Test fun overnightBelongsToStartDay() {
        val r = rules.copy(mode = Mode.TIMES, windows = listOf(Window(1380, 120, setOf(SATURDAY))))
        assertTrue(r.isPaused("picked", now.minusMinutes(150)))
        assertTrue(r.isPaused("picked", now))
        assertFalse(r.isPaused("picked", now.plusMinutes(30)))
        assertFalse(r.isPaused("picked", now.plusDays(1)))
        val full = Window(90, 90, setOf(SUNDAY))
        assertTrue(full.contains(now))
        assertFalse(full.contains(now.plusDays(1)))
    }

    @Test fun daylightSavingUsesLocalMinutes() {
        val w = Window(120, 180, setOf(SUNDAY))
        assertFalse(w.contains(now.plusMinutes(30)))
        val fall = now.plusWeeks(30).plusHours(1)
        assertTrue(w.contains(fall))
        assertTrue(w.contains(fall.plusHours(1)))
        assertFalse(w.contains(fall.plusHours(2)))
    }

    @Test fun knowsWhenTheNextTimeBegins() {
        fun until(vararg windows: Window) = rules.copy(mode = Mode.TIMES, windows = windows.toList()).untilSchedule(now)
        assertNull(rules.untilSchedule(now))
        assertNull(until())
        // 01:30 to 04:00 is ninety minutes on the night summer time begins.
        assertEquals(90 * 60_000L, until(Window(240, 300, setOf(SUNDAY)), Window(300, 360, setOf(SUNDAY))))
        assertEquals((7 * 24 - 1) * 3_600_000L - 30 * 60_000L, until(Window(60, 80, setOf(SUNDAY))))
    }

    @Test fun openingIgnoresWallClockAndEndsOnReboot() {
        val o = Opening(2, 100, 5)
        assertTrue(o.active(2, 300099))
        assertFalse(o.active(2, 300100))
        assertFalse(o.active(2, 99))
        assertFalse(o.active(3, 101))
        assertTrue(o.active(2, 101))
    }
}

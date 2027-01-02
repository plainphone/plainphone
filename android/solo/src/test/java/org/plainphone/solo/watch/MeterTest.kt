// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.plainphone.solo.rules.*
import org.plainphone.solo.time.Report

class MeterTest {
    private val today = LocalDate.of(2027, 1, 2)
    private val rules = Rules(enabled = true, limits = mapOf("app" to 30))
    private val meter = Meter()
    private fun report(minutes: Double, day: LocalDate = today) =
        Report(day, emptyMap(), emptyList(), mapOf("app" to (minutes * 60_000).toLong()))

    /** Ticks with the app in front until a read is wanted. Returns the time of it. */
    private fun next(from: Long): Long {
        var at = from
        while (at < from + 3_600_000) {
            meter.tick("app", at)
            if (meter.stale(rules, today, at)) return at
            at += 5_000
        }
        error("Never read")
    }

    @Test fun minutesLeftAreRoundedUpAndOnlyForAppsWithALimit() {
        fun left(ms: Long, r: Rules = rules) = limitLeft(r, mapOf("app" to ms), "app")
        assertEquals(30, limitLeft(rules, emptyMap(), "app"))
        assertEquals(1, left(30 * 60_000L - 1))
        assertEquals(0, left(30 * 60_000L))
        assertEquals(0, left(99 * 60_000L))
        assertNull(left(0, rules.copy(enabled = false)))
        assertNull(limitLeft(rules, emptyMap(), "other"))
        for (pkg in listOf("com.android.settings", "com.android.phone", "org.plainphone.solo")) {
            assertNull(limitLeft(rules.copy(limits = mapOf(pkg to 5)), mapOf(pkg to 9_999_999L), pkg))
        }
    }

    @Test fun readsOnceADayAndOtherwiseOnlyForTheAppInFront() {
        assertTrue(meter.stale(rules, today, 0))
        meter.update(report(0.0), 0)
        for (at in 0L..7_200_000L step 5_000) {
            meter.tick("other", at)
            assertFalse(meter.stale(rules, today, at))
        }
        assertFalse(Meter().stale(Rules(enabled = true, picked = setOf("app")), today, 0))
        assertFalse(Meter().stale(rules.copy(enabled = false), today, 0))
    }

    @Test fun readsEveryFiveMinutesAndWhenAnAnswerIsDue() {
        meter.update(report(10.0), 0)
        assertEquals(300_000, next(0))
        meter.update(report(23.0), 300_000)
        assertEquals(420_000, next(300_000))
        meter.update(report(25.0), 420_000)
        assertEquals(5, meter.left(rules, "app", today))
        assertEquals(720_000, next(420_000))
    }

    @Test fun onlyARealReadUsesUpTheLimit() {
        meter.update(report(29.0), 0)
        val due = next(0)
        assertEquals(60_000, due)
        assertEquals(1, meter.left(rules, "app", today))
        // Android has counted less than expected, so Solo waits before asking again.
        meter.update(report(29.9), due)
        assertEquals(1, meter.left(rules, "app", today))
        assertEquals(due + 30_000, next(due))
        meter.update(report(30.0), due + 30_000)
        assertEquals(0, meter.left(rules, "app", today))
        assertTrue(meter.anyUsed(rules, today))
        assertFalse(meter.stale(rules, today, due + 900_000))
        assertEquals(15, meter.left(rules.copy(limits = mapOf("app" to 45)), "app", today))
    }

    @Test fun midnightClearsTheLimitAndAFailedReadNeverSetsIt() {
        val tomorrow = today.plusDays(1)
        meter.update(report(40.0), 0)
        assertEquals(0, meter.left(rules, "app", today))
        assertNull(meter.left(rules, "app", tomorrow))
        assertFalse(meter.anyUsed(rules, tomorrow))
        assertTrue(meter.stale(rules, tomorrow, 30_000))
        meter.update(null, 30_000)
        assertNull(meter.left(rules, "app", tomorrow))
        assertFalse(meter.stale(rules, tomorrow, 59_999))
        assertTrue(meter.stale(rules, tomorrow, 60_000))
        meter.update(report(0.0, tomorrow), 60_000)
        assertEquals(30, meter.left(rules, "app", tomorrow))
    }

    @Test fun lockedTimeIsNotAdded() {
        meter.update(report(28.0), 0)
        meter.tick("app", 0)
        meter.leave()
        meter.tick("app", 200_000)
        assertEquals(2, meter.guess(rules, "app"))
        assertFalse(meter.stale(rules, today, 200_000))
    }
}

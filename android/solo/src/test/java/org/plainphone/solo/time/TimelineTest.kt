// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.time

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test
import org.plainphone.solo.time.Kind.*

class TimelineTest {
    private val zone = ZoneId.of("Europe/Copenhagen")
    private val date = LocalDate.of(2026, 3, 29)
    private fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun event(minute: Int, kind: Kind, pkg: String = "a", activity: String = "") =
        Event(start(date) + minute * 60_000L, kind, pkg, activity)

    private fun count(vararg events: Event) = timeline(events.toList(), start(date),
        start(date) + 60 * 60_000, zone, setOf("home", "solo", "system"))

    @Test fun splitAcrossMidnightAndIncludeOpenEnd() {
        val report = timeline(listOf(event(-5, RESUME), event(1, UNLOCK)), start(date) - 600000,
            start(date) + 120000, zone, emptySet())
        assertEquals(Day(5, 0), report.days[date.minusDays(1)])
        assertEquals(Day(2, 1), report.days[date])
    }

    @Test fun countUnionAndPerPackageOnce() {
        val report = count(event(0, RESUME, "home"), event(1, RESUME), event(2, RESUME, "a", "second"),
            event(3, RESUME, "b"), event(4, PAUSE), event(5, PAUSE, "a", "second"), event(6, CUT),
            event(9, UNLOCK), event(10, RESUME, "solo"))
        assertEquals(Day(5, 1), report.days[date])
        assertEquals(listOf("a" to 4L, "b" to 3L), report.top)
    }

    @Test fun startOpenThenRebootAndUnlock() {
        val report = count(event(4, PAUSE), event(5, RESUME), event(11, CUT), event(15, CUT),
            event(20, UNLOCK), event(50, RESUME))
        assertEquals(Day(16, 1), report.days[date])
        assertTrue(count().days.isEmpty())
    }

    @Test fun shortAndLongLocalDays() {
        for ((day, hours) in listOf(date to 23L, date.plusWeeks(30) to 25L)) {
            val report = timeline(listOf(Event(start(day), RESUME, "app")), start(day),
                start(day.plusDays(1)), zone, emptySet())
            assertEquals(hours * 60, report.days[day]?.minutes)
        }
    }

    @Test fun truncatedLeadingPauseCannotFillMissingDays() {
        val report = timeline(listOf(event(5, PAUSE)), start(date.minusDays(6)),
            start(date) + 3600000, zone, emptySet())
        assertEquals(mapOf(date to Day(0, 0)), report.days)
    }

    @Test fun partialHistoryCannotReplaceBetterData() {
        val old = mapOf(date.minusDays(1) to Day(45, 10), date.minusDays(31) to Day(99, 99))
        val fresh = mapOf(date.minusDays(1) to Day(3, 11), date to Day(20, 5))
        assertEquals(mapOf(date.minusDays(1) to Day(45, 11)), combine(old, fresh, date))
    }

    @Test fun crashEndsUseButOldInstanceStoppingDoesNotEndReplacement() {
        val report = count(event(0, RESUME), event(3, PAUSE), event(5, RESUME),
            event(6, STOP), event(11, STOP), event(12, RESUME, "home"))
        assertEquals(Day(9, 0), report.days[date])
        assertEquals(listOf("a" to 9L), report.top)
    }
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import org.junit.Assert.*
import org.junit.Test

class GraceTest {
    private val watch = Watch()
    private val end = 300_000L
    private var stamp = 0L

    private fun come(pkg: String = "app", activity: String = "Main") = Resume(++stamp, pkg, activity)
    private fun go(pkg: String = "app", activity: String = "Main") = Resume(++stamp, pkg, activity, paused = true)

    /** One round of the watcher, with an opening of "app" that runs out at [end]. */
    private fun poll(elapsed: Long, vararg events: Resume, mode: Int = 0, end: Long = this.end): Action {
        fun open(pkg: String) = end.takeIf { pkg == "app" && elapsed < it }
        val action = watch.decide(events.toList(), elapsed, true, true, true, mode, false) {
            it == "app" && open(it) == null && !watch.grace.quiet(it, elapsed)
        }
        val front = watch.top?.takeIf(watch::eligible)
        watch.grace.tick(front, front?.let(::open), elapsed)
        return action
    }

    @Test fun openingSurvivesAnyTripThatEndsBeforeIt() {
        poll(0, come())
        poll(1000, go(), come("other"))
        assertEquals(Action.NONE, poll(end - 1, come()))
        assertEquals("The pause still comes at expiry in front", Action.LAUNCH, poll(end))
    }

    @Test fun shortTripPastExpiryGivesAMinuteAfterItAndNoMore() {
        poll(0, come())
        poll(end - 10_000, go(), come("other"))
        assertEquals(Action.NONE, poll(end + 20_000, come()))
        assertEquals(Action.NONE, poll(end + GRACE))
        assertEquals(Action.LAUNCH, poll(end + GRACE + 1))
    }

    @Test fun exactlyAMinuteAwayIsShortAndLongerIsNot() {
        for ((away, action) in listOf(GRACE to Action.NONE, GRACE + 1 to Action.LAUNCH)) {
            watch.grace.forget("app")
            watch.reset()
            poll(0, come())
            poll(end - 10_000, go())
            assertEquals("$away", action, poll(end - 10_000 + away, come()))
        }
    }

    @Test fun moreTripsDoNotMoveTheEnd() {
        poll(0, come())
        poll(end - 1000, go())
        for (at in 10_000L..50_000L step 10_000) {
            assertEquals(Action.NONE, poll(end + at, come()))
            poll(end + at + 5000, go())
        }
        assertEquals(Action.LAUNCH, poll(end + GRACE + 1, come()))
        poll(end + GRACE + 1000, go())
        assertEquals("Used once", Action.LAUNCH, poll(end + GRACE + 2000, come()))
    }

    @Test fun aNewOpeningCanBeQuietAgain() {
        poll(0, come())
        poll(end - 1000, go())
        poll(end + 1000, come())
        assertEquals(Action.LAUNCH, poll(end + GRACE + 1))
        watch.closed("app", stamp)
        val next = end * 3
        poll(end * 2, come(), end = next)
        poll(next - 1000, go(), end = next)
        assertEquals(Action.NONE, poll(next + 1000, come(), end = next))
        assertEquals(Action.LAUNCH, poll(next + GRACE + 1, end = next))
    }

    @Test fun twoAppsAreKeptApart() {
        val grace = Grace()
        grace.tick("a", end, 0)
        grace.tick("b", end, end - 1000)
        grace.tick("a", null, end + 1000)
        assertTrue(grace.quiet("a", end + GRACE) && grace.quiet("b", end + GRACE))
        assertFalse(grace.quiet("a", end + GRACE + 1) || grace.quiet("b", end + GRACE + 1))
        assertFalse(grace.quiet("c", end))
    }

    @Test fun callCountsFromItsEnd() {
        poll(0, come())
        poll(end - 1000, go(), come("phone"), mode = 2)
        poll(end * 3, mode = 2)
        val over = end * 4
        assertEquals(Action.NONE, poll(over))
        assertEquals(Action.NONE, poll(over + 50_000, go("phone"), come()))
        assertEquals(Action.NONE, poll(over + GRACE))
        assertEquals(Action.LAUNCH, poll(over + GRACE + 1))
    }

    @Test fun returningTooLateAfterACallBringsThePause() {
        poll(0, come())
        poll(end - 1000, go(), come("phone"), mode = 2)
        poll(end * 4)
        assertEquals(Action.LAUNCH, poll(end * 4 + GRACE + 1, come()))
    }

    @Test fun callOverBeforeExpiryAlsoCountsFromItsEnd() {
        poll(0, come())
        poll(1000, go(), come("phone"), mode = 2)
        poll(end - 1000)
        assertEquals(Action.NONE, poll(end - 1000 + GRACE, come()))
        assertEquals(Action.LAUNCH, poll(end + GRACE + 1))
    }

    @Test fun callWithTheAppStillInFrontGivesTheSameMinuteOnce() {
        poll(0, come())
        poll(end - 1000, mode = 1)
        poll(end + 1000, mode = 2)
        assertEquals(Action.NONE, poll(end * 2))
        assertEquals(Action.NONE, poll(end * 2 + 30_000, mode = 2))
        assertEquals(Action.NONE, poll(end * 2 + 40_000))
        assertEquals(Action.LAUNCH, poll(end * 2 + GRACE + 1))
    }

    @Test fun callInsideTheAppCounts() {
        poll(0, come())
        poll(end - 1000, go(), come(activity = "VideoCallActivity"))
        poll(end * 2, go(activity = "VideoCallActivity"), come())
        assertEquals(Action.NONE, poll(end * 2 + GRACE))
        assertEquals(Action.LAUNCH, poll(end * 2 + GRACE + 1))
    }

    @Test fun callTakenElsewhereOrAfterExpiryGivesNothing() {
        poll(0, come())
        poll(1000, go())
        poll(1000 + GRACE + 1, mode = 2)
        poll(end * 2)
        assertEquals(Action.LAUNCH, poll(end * 2 + 10_000, come()))

        val grace = Grace()
        grace.tick("app", end, 0)
        grace.tick(null, null, end - 1)
        grace.call(true, end)
        grace.call(false, end * 2)
        assertFalse(grace.quiet("app", end * 2))
    }

    @Test fun notNowGivesNoQuiet() {
        poll(0, come())
        assertEquals(Action.LAUNCH, poll(end))
        watch.closed("app", stamp)
        poll(end + 500, come("home"))
        assertEquals(Action.LAUNCH, poll(end + 5000, come()))
    }

    // A used limit can bring the pause while an ordinary opening is still running.
    @Test fun notNowAlsoEndsTheQuietOfARunningOpening() {
        poll(0, come())
        watch.closed("app", stamp)
        poll(end - 1000, come("home"))
        assertEquals(Action.LAUNCH, poll(end + 1000, come()))
    }

    @Test fun lockedScreenCountsAsAway() {
        for ((away, action) in listOf(GRACE to Action.NONE, GRACE + 1 to Action.LAUNCH)) {
            watch.grace.forget("app")
            poll(0, come())
            watch.grace.tick(null, null, end - 1000)
            watch.reset(stamp)
            watch.grace.tick(null, null, end + 5000)
            assertEquals("$away", action, poll(end - 1000 + away, come()))
        }
    }

    @Test fun changedClockNeitherExtendsNorEndsIt() {
        for (shift in listOf(-86_400_000L, 86_400_000L)) {
            watch.grace.forget("app")
            watch.reset()
            stamp = 100_000_000
            poll(0, come())
            poll(end - 1000, go())
            stamp += shift
            watch.reset(stamp)
            assertEquals(Action.NONE, poll(end + 1000, come()))
            assertEquals(Action.LAUNCH, poll(end + GRACE + 1))
        }
    }

    @Test fun restartGivesNothing() {
        poll(0, come())
        poll(end - 1000, go())
        val fresh = Watch()
        assertFalse(fresh.grace.quiet("app", end + 1000))
        // After a reboot the clock starts over and the saved opening no longer counts.
        fresh.grace.tick("app", null, 1000)
        assertFalse(fresh.grace.quiet("app", 1000))
    }
}

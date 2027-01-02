// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import org.junit.Assert.*
import org.junit.Test

class WatchTest {
    private val watch = Watch()
    private val app = Resume(100, "app")
    private fun read(
        time: Long, events: List<Resume> = emptyList(), active: Boolean = true, granted: Boolean = true,
        awake: Boolean = true, mode: Int = 0, visible: Boolean = false, open: Boolean = false,
    ) = watch.decide(events, time, active, granted, awake, mode, visible) { it == "app" && !open }

    @Test fun retryAndOverlayOnlyOnce() {
        assertEquals(Action.LAUNCH, read(0, listOf(app)))
        assertEquals(Action.NONE, read(500, listOf(app)))
        assertEquals(Action.NONE, read(1000, listOf(Resume(99, "late"))))
        assertEquals(Action.LAUNCH, read(1500))
        assertEquals(Action.OVERLAY, read(3000))
        assertEquals(Action.NONE, read(5000, visible = true))
        assertEquals(Action.DISMISS, read(5100, listOf(Resume(101, "other")), visible = true))
        assertEquals(Action.NONE, read(5200, listOf(app)))
    }

    @Test fun notNowWaitsForHomeEvenWithLateAndRepeatedEvents() {
        assertEquals(Action.LAUNCH, read(0, listOf(app)))
        assertEquals(Action.NONE, read(500, visible = true))
        watch.closed("app", 200)
        assertEquals(Action.NONE, read(700))
        assertEquals(Action.NONE, read(800, listOf(app, Resume(190, "app"), Resume(200, "app", "other"))))
        assertEquals(Action.NONE, read(900, listOf(Resume(201, "home"))))
        assertEquals(Action.NONE, read(3600))
        assertEquals(Action.LAUNCH, read(3700, listOf(Resume(202, "app"))))
    }

    @Test fun decliningOneAppDoesNotHideAnother() {
        assertEquals(Action.LAUNCH, read(0, listOf(app)))
        watch.closed("app", 200)
        assertEquals(Action.LAUNCH, watch.decide(listOf(Resume(201, "other")), 700,
            true, true, true, 0, false) { true })
        assertEquals("other", watch.top)
    }

    @Test fun delayedDeclinedEventStillDismissesAnUnrelatedPauseDuringACall() {
        assertEquals(Action.LAUNCH, read(0, listOf(app)))
        watch.closed("app", 200)
        assertEquals(Action.LAUNCH, watch.decide(listOf(Resume(150, "other")), 700,
            true, true, true, 0, false) { true })
        assertEquals(Action.DISMISS, read(800, listOf(Resume(190, "app")), mode = 2, visible = true))
        assertEquals(Action.NONE, read(900))
    }

    @Test fun resettingCursorDoesNotResurrectClosedPause() {
        assertEquals(Action.LAUNCH, read(0, listOf(app)))
        watch.closed("app", 200)
        watch.reset()
        assertEquals(Action.NONE, read(700, listOf(Resume(50, "app"))))
        assertEquals(Action.NONE, read(3600))
    }

    @Test fun immediateReopenDoesNotNeedAHomeEvent() {
        assertEquals(Action.LAUNCH, read(0, listOf(app)))
        watch.closed("app", 200)
        assertEquals(Action.NONE, read(610, listOf(app)))
        assertEquals(Action.LAUNCH, read(620, listOf(Resume(201, "app"))))
    }

    @Test fun declinedOverlayNeedsFreshResumeEvenIfHomeFails() {
        assertEquals(Action.LAUNCH, read(0, listOf(app)))
        assertEquals(Action.LAUNCH, read(1500))
        assertEquals(Action.OVERLAY, read(3000))
        watch.closed("app", 4000)
        assertEquals(Action.NONE, read(6499))
        assertEquals(Action.NONE, read(6500))
    }

    @Test fun openExpiresEvenWithoutNewEvents() {
        assertEquals(Action.NONE, read(1, listOf(app), open = true))
        assertEquals(Action.LAUNCH, read(300001))
        assertEquals(Action.NONE, read(302001, visible = true))
        assertEquals(Action.DISMISS, read(303001, visible = true, open = true))
    }

    @Test fun allNonNormalAudioModesDismissAndBlock() {
        for (mode in (-2..8).filter { it != 0 }) {
            val other = Watch()
            fun tick(mode: Int) = other.decide(listOf(app), 0, true, true, true, mode, mode != 0) { true }
            assertEquals(Action.LAUNCH, tick(0))
            assertEquals(Action.DISMISS, tick(mode))
            assertEquals(Action.NONE, other.decide(emptyList(), 100, true, true, true, mode, false) { true })
        }
    }

    @Test fun noReadsWhenOffLockedOrMissingAccess() {
        assertNull(watch.interval(false, true, true, true))
        assertNull(watch.interval(true, true, false, true))
        assertNull(watch.interval(true, false, true, true))
        assertEquals(5000L, watch.interval(true, true, true, false))
        assertEquals(500L, watch.interval(true, true, true, true))
        assertEquals(Action.STOP, read(0, listOf(app), active = false))
        assertEquals(Action.STOP, read(0, listOf(app), granted = false))
        assertEquals(Action.DISMISS, read(0, listOf(app), awake = false))
        assertNull(watch.top)
    }

    @Test fun pausedAppCannotTriggerAtExpiryOrDuringLaunchRetry() {
        read(0, listOf(app), open = true)
        read(100, listOf(app.copy(time = 101, paused = true)), open = true)
        assertNull(watch.top)
        assertEquals(Action.NONE, read(300000))
        assertEquals(Action.LAUNCH, read(300500, listOf(Resume(102, "app"))))
        read(301000, listOf(Resume(103, "app", paused = true)))
        assertEquals(Action.DISMISS, read(303000))
    }

    @Test fun leavingVisiblePauseEvenWithoutEventsRequiresNewResume() {
        read(0, listOf(app))
        read(100, visible = true)
        assertEquals(Action.NONE, read(200))
        assertEquals(Action.NONE, read(10000, listOf(app)))
        assertEquals(Action.LAUNCH, read(10500, listOf(Resume(110, "app"))))
    }

    @Test fun onlyMatchingClassPauseClearsForeground() {
        read(0, listOf(Resume(100, "app", "A"), Resume(110, "app", "B"),
            Resume(120, "app", "A", true)), open = true)
        assertEquals("app", watch.top)
        read(1, listOf(Resume(130, "app", "B", true)), open = true)
        assertNull(watch.top)
    }

    @Test fun failedOverlayCanRetryAfterBackoff() {
        read(0, listOf(app))
        read(1500)
        read(3000)
        assertEquals(Action.NONE, read(4000))
        assertEquals(Action.LAUNCH, read(8500))
    }

    @Test fun callActivitiesAreExcludedByWordNotSubstring() {
        for (name in listOf("VideoCallActivity", "VoIPActivity", "WebRTCActivity",
            "IncomingActivity", "RingingScreen", "InCallUI", "RTCIncomingCallActivity",
            "CallbackActivity", "RecallActivity", "Locally", "MainActivity")) {
            val action = Watch().decide(listOf(Resume(1, "app", "org.call.chat.$name")),
                0, true, true, true, 0, false) { true }
            assertEquals(name, if (name.startsWith("Callback") || name in listOf("RecallActivity",
                "Locally", "MainActivity")) Action.LAUNCH else Action.NONE, action)
        }
    }

    @Test fun quietStartsWhenCallEnds() {
        read(1, listOf(app), mode = 2)
        assertEquals(Action.NONE, read(10000, listOf(Resume(200, "app"))))
        assertEquals(Action.NONE, read(14999))
        assertEquals(Action.LAUNCH, read(15000))
    }

    @Test fun ownActivityCanCoverButOverlayCannotCoverPausedTarget() {
        read(0, listOf(app))
        val pause = app.copy(time = 120, paused = true)
        assertEquals(Action.NONE, read(500, listOf(pause), visible = true))
        assertEquals(Action.DISMISS, watch.decide(emptyList(), 600, true, true, true, 0, true, true) { true })
    }

    @Test fun grantingOverlayKeepsOnlyAnUninterruptedOpening() {
        read(0, listOf(app))
        watch.closed("app", 150, opening = true)
        assertEquals(Action.NONE, read(200, open = true))
        assertEquals(Action.LAUNCH, read(300200))
    }

    @Test fun shortTakeoverCannotLeaveOldTargetCovered() {
        read(0, listOf(app))
        read(100, visible = true)
        val takeover = listOf(Resume(101, "other"), Resume(102, "other", paused = true))
        assertEquals(Action.DISMISS, read(200, takeover, visible = true))
    }

    @Test fun returningFromSilentCallAlsoGetsQuietPeriod() {
        assertEquals(Action.NONE, read(0, listOf(app.copy(activity = "VideoCallActivity"))))
        assertEquals(Action.NONE, read(500, listOf(Resume(200, "app", "ChatActivity"))))
        assertEquals(Action.NONE, read(5499))
        assertEquals(Action.LAUNCH, read(5500))
    }

    @Test fun delayedResumeCannotOutliveAlreadySeenPause() {
        val ended = Resume(200, "app", "Chat", paused = true)
        read(0, listOf(ended))
        assertEquals(Action.NONE, read(500, listOf(Resume(150, "app", "Chat"), ended)))
        assertNull(watch.top)
        assertEquals(Action.LAUNCH, read(1000, listOf(Resume(201, "app", "Chat"))))
    }

    @Test fun clockRollbackAllowsNewResumeAfterResetButRejectsOldEvents() {
        read(0, listOf(app))
        watch.closed("app", 200)
        watch.reset(50)
        assertEquals(Action.NONE, read(10, listOf(Resume(49, "app"))))
        assertEquals(Action.LAUNCH, read(20, listOf(Resume(51, "app"))))
    }
}

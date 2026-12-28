// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.distribution

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.plainphone.app.light.AppDataConsent
import org.plainphone.app.light.LightSetup
import org.plainphone.app.sync.Sync
import org.plainphone.app.sync.SyncRunner
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.time.TrustedClock

/**
 * Not tests of their own: `scripts/e2e-play-app-data.py` uses them to put the emulator in a state and
 * reads what reaches its local server. Everything here is made up.
 */
class PlayAppDataSeed {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** A new phone at the question, not paired yet. */
    @Test fun newPhone() {
        // `adb reverse` leads this port to the script's server.
        LightSetup.savePin(context, "123456", server = "http://127.0.0.1:8099")
        LightSetup.saveProfile(context, "child")
        settle()
    }

    /** Paired, with the same first sync as setup runs right after pairing. */
    @Test fun pair() {
        SyncStore(context).savePaired("7f1c2b9e-0000-4000-8000-000000000001", "not-a-real-token")
        assertTrue(Sync.runner(context).run("initial light setup") is SyncRunner.Outcome.Synced)
        settle()
    }

    /** Set up with 0.1.22, which shared from pairing on and never asked. */
    @Test fun phoneInUse() {
        newPhone()
        SyncStore(context).savePaired("7f1c2b9e-0000-4000-8000-000000000001", "not-a-real-token")
        finishSetup()
        assertEquals(true, AppDataConsent.unanswered(context))
    }

    @Test fun finishSetup() {
        for (step in listOf(LightSetup.Step.RUNNING, LightSetup.Step.LOCATION, LightSetup.Step.ALWAYS_ON)) LightSetup.skip(context, step)
        LightSetup.markComplete(context)
        settle()
    }

    /** What a changed app and the status interval do, so the next sync has a reason to send everything. */
    @Test fun somethingToReport() {
        val store = SyncStore(context)
        store.forgetReportedApps() // An unchanged list is not sent twice.
        store.statusHash = null
        settle()
    }

    /** An ask for the made-up app as 0.1.22 saved it: without a yes, waiting for a connection. */
    @Test fun askWaiting() {
        val store = SyncStore(context)
        val time = TrustedClock.of(context).now()
        val zone = checkNotNull(store.rules()).timezone
        store.moreTime.ask("org.example.madeup", time.instant.atZone(zone).toLocalDate(), "made up", time.ms, 0)
        settle()
    }

    /** Instrumentation ends the process right after a test; settings are written with a delay. */
    private fun settle() {
        for (name in listOf("plainphone_light_setup", "plainphone_sync")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().commit()
        }
        Thread.sleep(1_000)
    }
}

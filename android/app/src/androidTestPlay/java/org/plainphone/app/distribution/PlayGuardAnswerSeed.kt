// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.distribution

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.plainphone.app.light.LightSetup
import org.plainphone.app.sync.SyncStore

/**
 * Not a test of its own: `scripts/e2e-play-guard-answer.py` uses it to turn the emulator into a phone
 * set up with version 0.1.22, which said yes to the first text about the guard.
 */
class PlayGuardAnswerSeed {
    @Test fun phoneInUse() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // An address nothing answers on: the pairing is made up.
        LightSetup.savePin(context, "123456", server = "https://127.0.0.1:9")
        SyncStore(context).savePaired("emulator", "not-a-real-token")
        LightSetup.saveProfile(context, "child")
        for (step in listOf(LightSetup.Step.RUNNING, LightSetup.Step.LOCATION, LightSetup.Step.ALWAYS_ON)) {
            LightSetup.skip(context, step)
        }
        LightSetup.markComplete(context)
        // Not the question here (PlayAppDataSeed).
        org.plainphone.app.light.AppDataConsent.answer(context, share = false)
        // Instrumentation ends the process right after this.
        context.getSharedPreferences("plainphone_light_setup", Context.MODE_PRIVATE).edit()
            .putBoolean("disclosure_GUARD", true).commit()
        assertEquals(LightSetup.Step.GUARD, LightSetup.next(context))
    }
}

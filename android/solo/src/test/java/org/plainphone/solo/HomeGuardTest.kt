// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.*
import org.plainphone.solo.rules.*
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real home screen, started as Android starts it after a crash: no stop and no destroy in between. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeGuardTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun on() = Store(app).save(Rules(true, home = true, setup = true))

    private fun start() = Robolectric.buildActivity(HomeActivity::class.java).setup()

    @Test fun crashesAfterTheFirstPictureStillCount() {
        repeat(HomeGuard.MAX) { assertFalse(start().get().isFinishing) }
        assertTrue(start().get().isFinishing)
        assertFalse(Store(app).read().home)
        assertTrue(HomeGuard.gaveUp(app))
    }

    @Test fun turningThePhoneIsNoCrash() {
        val home = start()
        repeat(HomeGuard.MAX * 2) { home.recreate() }
        assertFalse(home.get().isFinishing)
        assertTrue(Store(app).read().home)
    }

    @Test fun anUpdateGetsAFreshChance() {
        val info = org.robolectric.Shadows.shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName)
        for (update in 1L..6L) {
            info.lastUpdateTime = update
            assertFalse(start().get().isFinishing)
        }
        repeat(HomeGuard.MAX - 1) { assertFalse(start().get().isFinishing) }
        assertTrue(start().get().isFinishing)
    }

    @Test fun leavingForAnAppIsNoCrash() {
        repeat(HomeGuard.MAX * 2) { start().pause().stop() }
        assertTrue(Store(app).read().home)
    }
}

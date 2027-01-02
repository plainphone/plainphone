// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RulesProviderTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val provider = Robolectric.buildContentProvider(RulesProvider::class.java).create("org.plainphone.solo.rules").get()

    private val ours = Signature("aa")
    private val other = Signature("bb")

    @Suppress("DEPRECATION")
    private fun ask(pkg: String?, signature: Signature, method: String = "now") = run {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).signatures = arrayOf(ours)
        if (pkg != null) {
            shadowOf(app.packageManager).installPackage(PackageInfo().apply {
                packageName = pkg
                signatures = arrayOf(signature)
                applicationInfo = android.content.pm.ApplicationInfo().also { it.packageName = pkg }
            })
        }
        shadowOf(provider).setCallingPackage(pkg)
        provider.call(method, null, null)
    }

    @Test fun onlyTheBrowserAppWithTheSameSignatureGetsAnAnswer() {
        Store(app).save(Rules(true, setOf("com.instagram.android"), seconds = 20, minutes = 15, ask = true))
        assertNull(ask(null, ours))
        assertNull(ask("com.example.other", ours))
        assertNull(ask(BROWSER, other))
        assertNull(ask(BROWSER, ours, "save"))
        val answer = requireNotNull(ask(BROWSER, ours))
        assertTrue(answer.getBoolean("on") && answer.getBoolean("now") && answer.getBoolean("ask"))
        assertArrayEquals(arrayOf("com.instagram.android"), answer.getStringArray("picked"))
        assertEquals(20 to 15, answer.getInt("seconds") to answer.getInt("minutes"))
    }

    @Test fun theBrowserIsNotToldAboutSmallErrands() {
        Store(app).save(Rules(true, setOf("news", "pay")))
        org.plainphone.solo.home.LookStore(app).save(org.plainphone.solo.home.Look(errands = listOf("pay")))
        assertArrayEquals(arrayOf("news"), requireNotNull(ask(BROWSER, ours)).getStringArray("picked"))
    }

    @Test fun noPauseOutsideTheChosenTimesOrWhenOff() {
        for (rules in listOf(Rules(false, setOf("a")), Rules(true, setOf("a"), mode = Mode.TIMES))) {
            Store(app).save(rules)
            val answer = requireNotNull(ask(BROWSER, ours))
            assertFalse(answer.getBoolean("now"))
            assertEquals(rules.enabled, answer.getBoolean("on"))
            assertFalse(answer.containsKey("next"))
        }
        val later = java.time.ZonedDateTime.now().plusHours(2)
        val start = later.hour * 60 + later.minute
        Store(app).save(Rules(true, setOf("a"), mode = Mode.TIMES,
            windows = listOf(Window(start, (start + 1) % 1440, setOf(later.dayOfWeek)))))
        assertTrue(requireNotNull(ask(BROWSER, ours)).getLong("next") in 1..3 * 3_600_000L)
    }
}

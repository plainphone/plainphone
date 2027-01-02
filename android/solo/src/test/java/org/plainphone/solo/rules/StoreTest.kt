// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.DayOfWeek
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoreTest {
    @Test fun roundTripAndCorruption() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = Store(ctx)
        val r = Rules(true, Social.defaults, Mode.TIMES, listOf(Window(90, 12, setOf(DayOfWeek.MONDAY))))
        store.save(r)
        assertEquals(r, store.read())
        ctx.getSharedPreferences("solo", 0).edit().putString("rules", "{oops").putInt("open.a", 3).apply()
        assertEquals(Rules(), store.read())
        assertFalse(store.isOpen("a"))
    }

    @Test fun missingFieldsDefaultWithoutDiscardingExistingSettings() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("solo", 0)
        prefs.edit().putString("rules", """{"setup":true,"picked":["app"],"minutes":15}""").apply()
        assertEquals(Rules(setup = true, picked = setOf("app"), minutes = 15), Store(ctx).read())
        prefs.edit().putString("rules", """{"enabled":true,"picked":["app"],"seconds":"5"}""").apply()
        assertEquals(Rules(), Store(ctx).read())
    }

    @Test fun aBrokenLimitIsDroppedAndTheOtherRulesStay() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("solo", 0)
        val store = Store(ctx)
        val kept = Rules(enabled = true, setup = true, picked = setOf("app"), limits = mapOf("news" to 30))
        store.save(kept)
        assertEquals(kept, store.read())
        fun read(limits: String): Rules {
            prefs.edit().putString("rules", """{"enabled":true,"setup":true,"picked":["app"],"limits":$limits}""").apply()
            return store.read()
        }
        assertEquals(kept, read("""{"news":30,"a":"30","b":4,"c":481,"d":null,"e":7.5,"f":[]}"""))
        for (broken in listOf("[]", "3", "null", "{}")) assertEquals(broken, kept.copy(limits = emptyMap()), read(broken))
    }

    @Test fun onlyExtraMinutesGoBeyondTheLimit() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = Store(ctx)
        android.provider.Settings.Global.putInt(ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 1)
        store.open("app", 15)
        assertTrue(store.isOpen("app"))
        assertFalse(store.isOpen("app", extra = true))
        store.open("app", 5, extra = true)
        assertTrue(store.isOpen("app") && store.isOpen("app", extra = true))
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(5))
        assertFalse(store.isOpen("app") || store.isOpen("app", extra = true))
    }

    @Test fun oneWarningPerAppAndDay() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val day = java.time.LocalDate.of(2027, 1, 2)
        Store(ctx).markWarned("a", day)
        Store(ctx).markWarned("b", day)
        assertTrue(Store(ctx).warned("a", day) && Store(ctx).warned("b", day))
        assertFalse(Store(ctx).warned("c", day))
        assertFalse(Store(ctx).warned("a", day.plusDays(1)))
        Store(ctx).markWarned("c", day.plusDays(1))
        assertFalse(Store(ctx).warned("a", day.plusDays(1)))
    }

    @Test fun callWarningsUseVisibleServiceMetadataAndKnownPackages() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val pm = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        for (pkg in listOf("com.facebook.orca", "com.whatsapp", "com.microsoft.teams",
            "org.thoughtcrime.securesms", "org.telegram.messenger", "com.discord", "com.Slack")) {
            assertTrue(pkg, ctx.usedForCalls(pkg))
        }
        for (selfManaged in listOf(false, true)) {
            val pkg = "test.call$selfManaged"
            val info = android.content.pm.PackageInfo().apply {
                packageName = pkg
                applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg }
                if (selfManaged) requestedPermissions = arrayOf(android.Manifest.permission.MANAGE_OWN_CALLS)
                services = arrayOf(android.content.pm.ServiceInfo().apply {
                    name = "Voice"
                    packageName = pkg
                    if (selfManaged) permission = android.Manifest.permission.BIND_TELECOM_CONNECTION_SERVICE
                    else org.robolectric.util.ReflectionHelpers.setField(this, "mForegroundServiceType",
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL)
                })
            }
            pm.installPackage(info)
            assertTrue(pkg, ctx.usedForCalls(pkg))
        }
        assertFalse(ctx.usedForCalls("org.example.notes"))
    }
}

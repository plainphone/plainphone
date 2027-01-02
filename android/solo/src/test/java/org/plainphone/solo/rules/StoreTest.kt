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

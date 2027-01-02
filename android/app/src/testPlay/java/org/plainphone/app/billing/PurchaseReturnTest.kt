// SPDX-License-Identifier: Apache-2.0
package org.plainphone.app.billing

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.MainActivity
import org.plainphone.app.light.LightSetupActivity
import org.plainphone.app.sync.DeviceBilling
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The buyer leaves for the bank's app and comes back by Plainphone's icon. */
@RunWith(RobolectricTestRunner::class)
class PurchaseReturnTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val icon = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java)
    private val link = Intent(Intent.ACTION_VIEW, Uri.parse("plainphone://setup?token=x")).setClass(context, MainActivity::class.java)

    @After fun closeSheet() {
        Stores.purchaseOpen = false
    }

    /** The screen that [intent] opens on top of the running app, or null when what was open comes back. */
    private fun opens(intent: Intent, taskRoot: Boolean = false): String? {
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent)
        shadowOf(controller.get()).setIsTaskRoot(taskRoot)
        return controller.create().use {
            assertThat(it.get().isFinishing).isTrue()
            shadowOf(it.get()).nextStartedActivity?.component?.className
        }
    }

    @Test fun theIconBringsBackAnOpenPurchaseSheet() {
        Stores.purchaseOpen = true
        assertThat(opens(icon)).isNull()
    }

    @Test fun everythingElseOpensAsBefore() {
        val setup = LightSetupActivity::class.java.name
        assertThat(opens(icon)).isEqualTo(setup)
        Stores.purchaseOpen = true
        assertThat(opens(link)).isEqualTo(setup)
        assertThat(opens(icon, taskRoot = true)).isEqualTo(setup)
    }

    @Test fun theSheetCountsAsOpenOnlyDuringThePurchase() = runBlocking {
        val free = DeviceBilling("free", null, "family")
        val checkout = PlayCheckout(free, {}, { free })
        var during = false
        checkout.purchase { during = Stores.purchaseOpen }
        assertThat(during).isTrue()
        assertThat(Stores.purchaseOpen).isFalse()
        runCatching { checkout.purchase { error("cancelled") } }
        assertThat(Stores.purchaseOpen).isFalse()
    }
}

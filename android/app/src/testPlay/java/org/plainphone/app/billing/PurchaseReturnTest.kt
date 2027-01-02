// SPDX-License-Identifier: Apache-2.0
package org.plainphone.app.billing

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.android.billingclient.api.ProxyBillingActivity
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.MainActivity
import org.plainphone.app.MaintenanceActivity
import org.plainphone.app.light.LightSetupActivity
import org.plainphone.app.ui.PhoneActivity
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/** The buyer leaves for the bank's app and comes back by Plainphone's icon. */
@RunWith(RobolectricTestRunner::class)
class PurchaseReturnTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val buy = Intent(context, ProxyBillingActivity::class.java)
        .putExtra("BUY_INTENT", PendingIntent.getActivity(context, 0, Intent("play"), PendingIntent.FLAG_IMMUTABLE))
    private val home = LightSetupActivity::class.java.name // Home's place on a phone that is not set up.
    private val tasks = mutableMapOf<Activity, Int>()
    private val open = mutableListOf<ActivityController<*>>()

    @Before fun tasks() {
        PurchaseSheet.taskOf = { tasks[it] ?: nextTask }
    }

    @After fun close() {
        open.forEach { runCatching { it.destroy() } }
        PurchaseSheet.taskOf = { it.taskId }
    }

    private var nextTask = MAIN

    private fun <T : Activity> start(type: Class<T>, task: Int = MAIN, intent: Intent = Intent(context, type), state: Bundle? = null): ActivityController<T> {
        nextTask = task
        val controller = Robolectric.buildActivity(type, intent)
        tasks[controller.get()] = task
        open += controller
        return controller.create(state)
    }

    private fun sheet(task: Int = MAIN, state: Bundle? = null) = start(ProxyBillingActivity::class.java, task, buy, state)

    /** What the icon opens, or null when it brings back what was in front. */
    private fun icon(intent: Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java)): String? {
        val main = start(MainActivity::class.java, intent = intent).get()
        assertThat(main.isFinishing).isTrue()
        return shadowOf(main).nextStartedActivity?.component?.className
    }

    @Test fun theIconBringsBackTheSheetThatIsInFront() {
        start(MaintenanceActivity::class.java)
        sheet()
        assertThat(icon()).isNull()
        assertThat(icon()).isNull()
    }

    @Test fun theIconOpensHomeWithoutAPurchase() {
        assertThat(icon()).isEqualTo(home)
        sheet().destroy()
        assertThat(icon()).isEqualTo(home)
        sheet().get().finish()
        assertThat(icon()).isEqualTo(home)
    }

    @Test fun theIconOpensHomeWhenPhoneIsOnTopOfTheSheet() {
        sheet()
        start(PhoneActivity::class.java)
        assertThat(icon()).isEqualTo(home)
    }

    @Test fun theIconOpensHomeWhenTheSheetIsInAnotherTask() {
        start(PhoneActivity::class.java)
        start(MaintenanceActivity::class.java, BLOCKED)
        sheet(BLOCKED)
        assertThat(icon()).isEqualTo(home)
    }

    @Test fun theIconBringsBackTheSheetAfterMaintenanceIsTurnedOrClosed() {
        val parent = start(MaintenanceActivity::class.java)
        sheet()
        parent.destroy()
        val turned = start(MaintenanceActivity::class.java, state = Bundle())
        assertThat(icon()).isNull()
        turned.destroy()
        assertThat(icon()).isNull()
    }

    /** Android restores the sheet after a restart of the app, but what is in front is not known. */
    @Test fun theIconOpensHomeAfterTheAppIsStartedAnew() {
        sheet(state = Bundle())
        assertThat(icon()).isEqualTo(home)
    }

    @Test fun playsOwnMessagesAreNoPurchase() {
        start(ProxyBillingActivity::class.java, intent = Intent(buy).apply { removeExtra("BUY_INTENT") }
            .putExtra("IN_APP_MESSAGE_INTENT", PendingIntent.getActivity(context, 0, Intent("play"), PendingIntent.FLAG_IMMUTABLE)))
        assertThat(icon()).isEqualTo(home)
    }

    @Test fun aSetupLinkStillOpensSetup() {
        sheet()
        assertThat(icon(Intent(Intent.ACTION_VIEW, Uri.parse("plainphone://setup?token=x")).setClass(context, MainActivity::class.java)))
            .isEqualTo(LightSetupActivity::class.java.name)
    }

    @Test fun theParentsScreenIsGoneWhenTheIconBringsBackTheSheet() {
        val parent = start(MaintenanceActivity::class.java).get()
        sheet()
        icon()
        assertThat(parent.isFinishing).isTrue()
    }

    @Test fun theParentsScreenClosesWhenItLeavesTheScreenDuringAPurchase() {
        val before = start(MaintenanceActivity::class.java).start().stop().get()
        assertThat(before.isFinishing).isFalse()
        val parent = start(MaintenanceActivity::class.java).start()
        sheet()
        assertThat(parent.get().isFinishing).isFalse()
        parent.stop()
        assertThat(parent.get().isFinishing).isTrue()
    }

    private companion object {
        const val MAIN = 1
        const val BLOCKED = 2
    }
}

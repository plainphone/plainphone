// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.billing

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import com.android.billingclient.api.ProxyBillingActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.plainphone.app.MaintenanceActivity
import org.plainphone.app.light.BlockedActivity
import org.plainphone.app.light.HomeActivity
import org.plainphone.app.ui.PhoneActivity

/**
 * Plainphone's icon during a purchase, with Android's real tasks. Run by `scripts/e2e-play-app-data.py` on a phone
 * that is set up. The emulator has no Google Play, so a screen of Android's settings stands in for the sheet:
 * Play Billing's own activity opens it the way it opens Play. No purchase is made.
 */
class PurchaseReturnFlow {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    private fun front(): String = Regex("""ResumedActivity[=:] ?ActivityRecord\{\S+ \S+ (\S+)""")
        .find(shell("dumpsys activity activities"))?.groupValues?.get(1).orEmpty()

    private fun expectFront(what: String, screen: String) {
        val deadline = SystemClock.elapsedRealtime() + 30_000
        while (!front().contains(screen) && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(500)
        SystemClock.sleep(1_500) // It also has to stay there.
        val front = front()
        assertTrue("$what: expected $screen in front, was $front", front.contains(screen))
    }

    private fun start(from: Context, intent: Intent): Activity {
        val monitor = instrumentation.addMonitor(checkNotNull(intent.component).className, null, false)
        instrumentation.runOnMainSync { from.startActivity(intent) }
        return checkNotNull(instrumentation.waitForMonitorWithTimeout(monitor, 30_000)) { "${intent.component} did not open" }
    }

    /** From the parent's screen to the sheet, and then away by the phone's Home button. */
    private fun buyAndLeave(from: Activity): Activity {
        val parent = start(from, Intent(context, MaintenanceActivity::class.java))
        val play = PendingIntent.getActivity(context, 0, Intent(Settings.ACTION_DATE_SETTINGS), PendingIntent.FLAG_IMMUTABLE)
        val sheet = start(parent, Intent(context, ProxyBillingActivity::class.java).putExtra("BUY_INTENT", play))
        assertEquals(parent.taskId, sheet.taskId)
        expectFront("the sheet", SHEET)
        leave()
        return parent
    }

    private fun leave() {
        shell("input keyevent KEYCODE_HOME")
        SystemClock.sleep(3_000)
    }

    private fun tapIcon(screen: String) {
        shell("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n ${context.packageName}/$screen")
    }

    private fun home(): Activity = start(context, HomeActivity.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    @Test fun iconDuringAPurchase() {
        val parent = buyAndLeave(home())
        tapIcon(ICON)
        expectFront("the icon with the sheet in front", SHEET)
        assertTrue("the parent's screen is still open under the sheet", parent.isFinishing || parent.isDestroyed)
        shell("input keyevent KEYCODE_BACK")
        expectFront("the sheet is closed", HOME)

        buyAndLeave(home())
        tapIcon(".ui.PhoneActivity")
        expectFront("Phone's own icon", ".ui.PhoneActivity")
        leave()
        tapIcon(ICON)
        expectFront("the icon with Phone on top of the sheet", HOME)

        start(home(), PhoneActivity.favouritesIntent(context))
        val blocked = start(context, Intent(context, BlockedActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("package", "org.example.madeup").putExtra("reason", "TIME_USED_UP"))
        buyAndLeave(blocked)
        tapIcon(ICON)
        expectFront("the icon with the sheet in the stop screen's task", HOME)
    }

    private companion object {
        const val ICON = ".MainActivity"
        const val HOME = ".light.HomeActivity"
        const val SHEET = "com.android.settings/"
    }
}

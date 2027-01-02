// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.billing

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.android.billingclient.api.ProxyBillingActivity
import org.plainphone.app.MainActivity
import org.plainphone.app.MaintenanceActivity

/**
 * Knows whether Google Play's purchase sheet is in front in a task, so that Plainphone's icon can bring it back
 * after a trip to the bank's app. In every doubt the answer is no: the icon then opens Home, which has SOS.
 *
 * It follows Play Billing's own activity, which is there from the tap on a price until Play has answered.
 */
internal object PurchaseSheet : Application.ActivityLifecycleCallbacks {
    /** Replaced in unit tests, where every activity has the same task id. */
    internal var taskOf: (Activity) -> Int = { it.taskId }

    private var sheet: Activity? = null
    /** Another Plainphone screen was opened on top of the sheet, such as Phone by its own icon. */
    private var covered = false
    private val maintenance = mutableSetOf<Activity>()

    /** Is the sheet right below [icon], the activity the icon just started? Closes the parent's screen under it. */
    fun isInFrontOf(icon: Activity): Boolean {
        val open = sheet ?: return false
        if (covered || open.isFinishing || taskOf(open) != taskOf(icon)) return false
        closeMaintenance()
        return true
    }

    /** The child may hold the phone when the sheet closes. The purchase lives on in Play and in the store library. */
    private fun closeMaintenance() {
        val task = taskOf(sheet ?: return)
        maintenance.filter { taskOf(it) == task }.forEach(Activity::finish)
    }

    // A saved state means that Android made an old screen anew, so nothing was opened now.
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is MaintenanceActivity) maintenance += activity
        if (savedInstanceState != null) return
        // The same activity also shows Play's messages, without this extra.
        if (activity is ProxyBillingActivity && activity.intent.hasExtra("BUY_INTENT")) {
            sheet = activity
            covered = false
        } else if (activity !is MainActivity && sheet?.let(taskOf) == taskOf(activity)) {
            covered = true
        }
    }

    override fun onActivityStopped(activity: Activity) {
        if (activity in maintenance && !activity.isChangingConfigurations && sheet?.let(taskOf) == taskOf(activity)) activity.finish()
    }

    override fun onActivityDestroyed(activity: Activity) {
        maintenance -= activity
        if (activity === sheet) sheet = null
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}

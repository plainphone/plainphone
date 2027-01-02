// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.billing

import android.content.Context

/** The `github` flavor (GitHub Releases, F-Droid): no app store, so no paid offers are shown. */
@Suppress("UNUSED_PARAMETER")
object Stores {
    fun participates(context: Context, server: String) = false
    fun rememberInstallation(context: Context) = Unit
    fun watchPurchases(app: android.app.Application) = Unit
    fun purchaseInFrontOf(icon: android.app.Activity) = false
    fun showPlan(activity: android.app.Activity, column: android.widget.LinearLayout): kotlinx.coroutines.Job? = null

    const val available = false

    /** No store here, so the pairing screen never mentions a paid plan. */
    val pairingLimitText: Int? = null

    @Suppress("UNUSED_PARAMETER")
    fun billing(context: Context): StoreBilling? = null
}

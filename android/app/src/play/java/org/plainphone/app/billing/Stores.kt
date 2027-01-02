// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.billing

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.revenuecat.purchases.DeviceIdentifierCollectionMode
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PurchaseParams
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import com.revenuecat.purchases.PurchasesTransactionException
import com.revenuecat.purchases.awaitLogIn
import com.revenuecat.purchases.awaitOfferings
import com.revenuecat.purchases.awaitPurchase
import com.revenuecat.purchases.awaitRestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.plainphone.app.BuildConfig
import org.plainphone.app.ConfigStore
import org.plainphone.app.MaintenanceStyle
import org.plainphone.app.PolicyConfig
import org.plainphone.app.R
import org.plainphone.app.sync.DeviceBilling
import org.plainphone.app.sync.PlainphoneApi
import org.plainphone.app.sync.SyncStore

internal fun offerLabel(identifier: String, product: String): Int? = when (identifier to product) {
    "\$rc_monthly" to "plus_household:monthly" -> R.string.plus_monthly
    "\$rc_annual" to "plus_household:yearly" -> R.string.plus_yearly
    else -> null
}

internal class PlayCheckout(
    displayed: DeviceBilling,
    private val login: suspend (String) -> Unit,
    private val plan: suspend () -> DeviceBilling,
) {
    private val family = requireNotNull(displayed.accountId)

    suspend fun purchase(buy: suspend () -> Unit) {
        login(family)
        val current = plan()
        check(current.accountId == family)
        if (current.plan == "plus") return
        check(current.plan == "free")
        Stores.purchaseOpen = true
        try {
            buy()
        } finally {
            Stores.purchaseOpen = false
        }
    }
}

object Stores {
    // The old one-time early unlock has no store in the subscription edition.
    const val available = false

    /** Google Play's purchase sheet is up, maybe behind the bank's app. */
    @Volatile var purchaseOpen = false
        internal set

    /** Shown under the pairing code when the plan refused this phone. It points to the parent app and sells nothing. */
    val pairingLimitText: Int? = R.string.plan_pairing_limit

    @Suppress("UNUSED_PARAMETER")
    fun billing(context: Context): StoreBilling? = null

    private val lock = Mutex()

    internal fun participates(server: String, key: String, existing: Boolean) =
        server == PolicyConfig.DEFAULT_SERVER_URL && key.isNotBlank() && !existing

    fun participates(context: Context, server: String) = participates(
        server, BuildConfig.REVENUECAT_KEY, context.getSharedPreferences("plus", Context.MODE_PRIVATE).getBoolean("existing", true),
    )

    fun rememberInstallation(context: Context) {
        val prefs = context.getSharedPreferences("plus", Context.MODE_PRIVATE)
        if (!prefs.contains("existing")) {
            prefs.edit().putBoolean("existing", SyncStore(context).hasStoredPairing).apply()
        }
    }

    /** Only reached after a parent entered a non-default PIN. Never prompt on the child's home screen. */
    fun showPlan(activity: Activity, column: LinearLayout): Job? {
        val key = BuildConfig.REVENUECAT_KEY
        val server = ConfigStore(activity).load().serverUrl
        if (!participates(activity, server)) return null
        val token = SyncStore(activity).deviceToken() ?: return null
        val api = PlainphoneApi(server, activity.applicationContext)
        val style = MaintenanceStyle(activity)
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        column.addView(box)
        val scope = MainScope()
        val message = style.body(TextView(activity)).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        fun line(res: Int) = box.addView(style.body(TextView(activity)).apply { setText(res) })
        fun button(label: String, action: () -> Unit) {
            box.addView(style.button(Button(activity)).apply {
                text = label
                setOnClickListener { action() }
            })
        }
        fun enabled(value: Boolean) {
            for (i in 0 until box.childCount) box.getChildAt(i).isEnabled = value
        }
        suspend fun plan() = withContext(Dispatchers.IO) { api.deviceBilling(token) }
        fun active() {
            box.removeAllViews()
            line(R.string.plus_active)
        }
        scope.launch {
            try {
                val current = plan()
                val family = current.accountId ?: return@launch
                if (current.plan == "plus") active()
                if (current.plan != "free" && current.plan != "plus") return@launch
                fun checkPairing() {
                    check(SyncStore(activity).deviceToken() == token && ConfigStore(activity).load().serverUrl == server)
                }
                suspend fun login(id: String) {
                    checkPairing()
                    if (!Purchases.isConfigured) {
                        Purchases.configure(PurchasesConfiguration.Builder(activity.applicationContext, key)
                            .appUserID(id)
                            .deviceIdentifierCollectionMode(DeviceIdentifierCollectionMode.MANUAL_ONLY)
                            .build())
                    }
                    Purchases.sharedInstance.awaitLogIn(id)
                }
                val checkout = PlayCheckout(current, ::login, ::plan)
                suspend fun <T> store(action: suspend (Purchases) -> T): T = lock.withLock {
                    login(family)
                    action(Purchases.sharedInstance)
                }
                fun submit(pkg: Package?) {
                    enabled(false)
                    message.setText(R.string.plus_busy)
                    scope.launch {
                        try {
                            val found = if (pkg == null) {
                                store { it.awaitRestore().entitlements.active.containsKey("plus") }
                            } else lock.withLock {
                                checkout.purchase {
                                    checkPairing()
                                    Purchases.sharedInstance.awaitPurchase(PurchaseParams.Builder(activity, pkg).build())
                                }
                                true
                            }
                            if (!found) message.setText(R.string.plus_empty)
                            else {
                                message.setText(R.string.plus_waiting)
                                if (plan().plan == "plus") active()
                                else {
                                    box.removeAllViews()
                                    box.addView(message)
                                    button(activity.getString(R.string.plus_refresh)) {
                                        scope.launch {
                                            try {
                                                if (plan().plan == "plus") active()
                                            } catch (_: java.io.IOException) { message.setText(R.string.plus_failed) }
                                        }
                                    }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (e is PurchasesTransactionException && e.userCancelled) message.text = ""
                            else message.setText(R.string.plus_failed)
                        } finally {
                            enabled(true)
                        }
                    }
                }
                if (current.plan == "plus") {
                    store { Unit }
                    return@launch
                }
                val packages = try {
                    store { it.awaitOfferings().all["default"]?.availablePackages.orEmpty() }
                } catch (_: com.revenuecat.purchases.PurchasesException) {
                    emptyList()
                }
                current.overPhoneLimit?.let { (phones, max) ->
                    box.addView(style.body(TextView(activity)).apply {
                        text = activity.getString(R.string.plan_over_limit, phones, max)
                    })
                }
                line(R.string.plus_title)
                line(R.string.plus_renewal)
                for (pkg in packages) {
                    val label = offerLabel(pkg.identifier, pkg.product.id) ?: continue
                    button(activity.getString(label, pkg.product.price.formatted)) { submit(pkg) }
                }
                button(activity.getString(R.string.plus_restore)) { submit(null) }
                box.addView(message)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Billing is optional. Recovery and maintenance must work offline.
            }
        }
        return scope.coroutineContext[Job]
    }
}

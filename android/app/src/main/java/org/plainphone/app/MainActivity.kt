// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app

import android.app.AlertDialog
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.view.View
import java.text.DateFormat
import java.util.Date
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.plainphone.app.billing.Stores
import org.plainphone.app.contacts.ContactPolicySources
import org.plainphone.app.contacts.LocalContactPolicySource
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.light.HomeActivity
import org.plainphone.app.light.LightRelease
import org.plainphone.app.light.LightSetup
import org.plainphone.app.light.LightSetupActivity
import org.plainphone.app.provisioning.BootloaderWarning
import org.plainphone.app.provisioning.EnrollmentAccountNotice
import org.plainphone.app.ui.PairingActivity
import org.plainphone.app.update.UpdateBatteryExemption

/**
 * Status screen. Tapping the version line [TAPS_TO_MAINTENANCE] times opens the
 * PIN-protected maintenance screen.
 */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var report: TextView
    private lateinit var freePromise: TextView
    private lateinit var pairButton: Button
    private lateinit var todayButton: Button
    private lateinit var sharingLine: TextView
    private var taps = 0
    /** Roles asked for during this visit to the screen (phone app, and on Android 10 to 13 call screening and redirection). */
    private val askedRoles = mutableSetOf<String>()
    private var roleDialogOpen = false
    private var askedBattery = false
    private var batterySettingsOpen = false
    private var batteryPrompt: AlertDialog? = null
    private var started = false
    private val localBootWarning by lazy { BootloaderWarning.reportsUnlocked() }

    override fun onStart() {
        super.onStart()
        started = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        batterySettingsOpen = savedInstanceState?.getBoolean("batterySettingsOpen") == true
        askedBattery = batterySettingsOpen
        // Light mode (installed as an ordinary app): setup first, then the "Today" screen.
        if (!isDeviceOwner()) {
            // Back from the bank's app by the icon: show Google Play's sheet again, not a new Home on top of it.
            if (Stores.purchaseOpen && !isTaskRoot && intent?.action == Intent.ACTION_MAIN) {
                finish()
                return
            }
            val destination = if (LightSetup.isComplete(this) || LightRelease.needsPrivateDnsReset(this)) {
                HomeActivity.intent(this)
            } else {
                LightSetupActivity.intent(this).apply {
                    if (intent?.action == Intent.ACTION_VIEW) {
                        data = intent.data
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                }
            }
            startActivity(destination)
            finish()
            return
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        column.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
        })
        column.addView(TextView(this).apply {
            text = getString(R.string.phase_notice)
            textSize = 15f
            setPadding(0, pad / 2, 0, pad)
        })
        // Strong mode's own home: "always" location is shown here too, not only in the notification.
        sharingLine = TextView(this).apply {
            textSize = 16f
            setPadding(0, 0, 0, pad / 2)
            setOnClickListener { startActivity(org.plainphone.app.safety.SharingActivity.intent(this@MainActivity)) }
        }
        column.addView(sharingLine)
        status = TextView(this).apply { textSize = 17f }
        column.addView(status)
        pairButton = Button(this).apply {
            text = getString(R.string.pair_button)
            setOnClickListener { startActivity(PairingActivity.setupIntent(this@MainActivity)) }
        }
        column.addView(pairButton)
        todayButton = Button(this).apply {
            text = getString(R.string.today_title)
            setOnClickListener { startActivity(HomeActivity.intent(this@MainActivity)) }
        }
        column.addView(todayButton)
        report = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setPadding(0, pad, 0, pad)
            setTextIsSelectable(true)
        }
        column.addView(report)
        freePromise = TextView(this).apply {
            text = getString(R.string.free_promise)
            textSize = 14f
        }
        column.addView(freePromise)
        column.addView(TextView(this).apply {
            text = getString(R.string.version_line, BuildConfigInfo.versionName(this@MainActivity))
            textSize = 13f
            alpha = 0.6f
            setPadding(0, pad, 0, pad)
            setOnClickListener { onVersionTapped() }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private var bootWarningDialog: AlertDialog? = null
    private var setupForeground = false
    private var readyForFavourites = false
    private val enrollmentNotice by lazy { EnrollmentAccountNotice(this) { readyForFavourites } }

    override fun onResume() {
        super.onResume()
        if (!::status.isInitialized) return
        setupForeground = true
        enrollmentNotice.start()
        taps = 0
        refresh()
        if (isDeviceOwner() && BootloaderWarning.needsAcknowledgement(this)) {
            if (bootWarningDialog?.isShowing != true) {
                bootWarningDialog = BootloaderWarning.confirm(this, ::applyOnOpen)
            }
            return
        }
        applyOnOpen()
    }

    private fun applyOnOpen() {
        // Self-healing: every time the app is opened the lock is re-applied,
        // unless a parent has lifted it for maintenance.
        val justProvisioned = intent?.action == DevicePolicyManager.ACTION_PROVISIONING_SUCCESSFUL
        if (isDeviceOwner() && !Lock.isInMaintenanceWindow(this)) {
            Lock.applyAsync(this, if (justProvisioned) "provisioning successful" else "app opened") {
                runOnUiThread {
                    refresh()
                    // Android 10 to 13: the phone app (and the call screening and redirection roles) can only be set with the system dialog.
                    if (askForRole() || askForBatteryExemption()) return@runOnUiThread
                    if (setupForeground) {
                        readyForFavourites = true
                        enrollmentNotice.start()
                    }
                    // A dashboard QR is handled by EnrollWorker. Script-made QR codes need a pairing code.
                    if (started && justProvisioned && SyncStore(this).enrollToken() == null &&
                        PairingActivity.canPairWithoutPin(this)
                    ) {
                        intent = Intent(this, MainActivity::class.java)
                        startActivity(PairingActivity.setupIntent(this))
                    }
                }
            }
        }
    }

    /**
     * Shows Android's role dialog ("set as default phone app", then call screening and call
     * redirection, #24) once per role and screen visit when Device Owner cannot set it silently
     * (before Android 14). Returns true if a dialog was opened.
     */
    private fun askForRole(): Boolean {
        // The lock is applied in the background; if the user left meanwhile, do not open a dialog over another app.
        if (!started || !isDeviceOwner()) return false
        val roles = getSystemService(RoleManager::class.java) ?: return false
        val controls = AndroidHardeningControls(this)
        val role = Hardening.nextRoleToRequest(
            android.os.Build.VERSION.SDK_INT,
            Lock.applier(this).needsDialerDialog() && roles.isRoleAvailable(RoleManager.ROLE_DIALER),
            controls::roleState,
            askedRoles,
        ) ?: return false
        askedRoles += role
        roleDialogOpen = runCatching {
            @Suppress("DEPRECATION") // A plain Activity without the AndroidX result API.
            startActivityForResult(roles.createRequestRoleIntent(role), REQUEST_ROLE)
        }.isSuccess
        return roleDialogOpen
    }

    private fun askForBatteryExemption(): Boolean {
        if (!setupForeground || !started) return false
        if (batterySettingsOpen || batteryPrompt?.isShowing == true) return true
        if (askedBattery) return false
        val request = UpdateBatteryExemption.setupRequest(this) ?: return false
        askedBattery = true
        batteryPrompt = AlertDialog.Builder(this)
            .setTitle(R.string.update_battery_required)
            .setMessage(R.string.update_battery_reason)
            .setPositiveButton(R.string.update_battery_continue) { _, _ ->
                batterySettingsOpen = runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(request, REQUEST_BATTERY)
                }.onFailure { Log.w("Plainphone", "could not open battery exemption settings", it) }.isSuccess
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener {
                if (setupForeground && !batterySettingsOpen) applyOnOpen()
            }
            .show()
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("batterySettingsOpen", batterySettingsOpen)
    }

    override fun onPause() {
        setupForeground = false
        readyForFavourites = false
        if (::status.isInitialized) enrollmentNotice.stop()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        started = false
        // Ask again the next time Plainphone is opened (the activity is singleTask and survives Home),
        // but not when it is our own dialog that covers the screen.
        if (!roleDialogOpen && !batterySettingsOpen) askedRoles.clear()
        if (!batterySettingsOpen) {
            batteryPrompt?.dismiss()
            askedBattery = false
        }
    }

    @Deprecated("Plain Activity result callback.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        // onResume follows and re-applies the lock: with the role held the maker's phone apps get hidden.
        if (requestCode == REQUEST_BATTERY) batterySettingsOpen = false
        if (requestCode == REQUEST_ROLE) roleDialogOpen = false
        if (requestCode == REQUEST_ROLE) Log.i("Plainphone", "role dialog: ${if (resultCode == RESULT_OK) "accepted" else "declined"}")
    }

    private fun refresh() {
        val config = ConfigStore(this).load()
        val sync = SyncStore(this)
        val rules = sync.rules()
        freePromise.visibility = if (rules?.home?.showFreePromise == false) View.GONE else View.VISIBLE
        status.text = buildString {
            appendLine(if (isDeviceOwner()) getString(R.string.status_owner) else getString(R.string.status_not_owner))
            if (Lock.isInMaintenanceWindow(this@MainActivity)) appendLine(getString(R.string.status_maintenance))
            appendLine(getString(R.string.status_dns, Lock.lockState(this@MainActivity).dnsHost ?: config.dnsHost))
            appendLine(
                when {
                    sync.released -> getString(R.string.status_sync_released)
                    sync.removed -> getString(R.string.status_sync_removed)
                    sync.isPaired -> sync.lastSyncAtMs
                        ?.let { getString(R.string.status_sync_ok, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))) }
                        ?: getString(R.string.status_sync_never)
                    else -> getString(R.string.status_sync_unpaired)
                },
            )
            if (sync.isPaired && rules == null) appendLine(getString(R.string.status_sync_no_rules))
            val roles = getSystemService(RoleManager::class.java)
            appendLine(getString(if (roles?.isRoleHeld(RoleManager.ROLE_DIALER) == true) R.string.status_phone_role_ok else R.string.status_phone_role_missing))
            appendLine(getString(if (roles?.isRoleHeld(RoleManager.ROLE_SMS) == true) R.string.status_sms_role_ok else R.string.status_sms_role_missing))
            val contacts = ContactPolicySources.get(this@MainActivity).rules()
            // The mode on now (docs/modes.md). Its groups narrow the list, so count the whole list first.
            val mode = org.plainphone.app.sync.Modes.shown(rules, contacts.enforced, org.plainphone.app.time.TrustedClock.of(this@MainActivity).now())
            mode?.let {
                val name = org.plainphone.app.home.modeLabel(this@MainActivity, it.mode)
                appendLine(
                    it.until?.let { until ->
                        getString(R.string.status_mode_until, name, org.plainphone.app.home.HomeActivity.timeText(this@MainActivity, until))
                    } ?: getString(R.string.status_mode, name),
                )
            }
            val listed = if (mode?.contactGroups != null) rules!!.contacts.size else contacts.contacts.size
            appendLine(resources.getQuantityString(R.plurals.status_contacts, listed, listed))
            if (mode?.contactGroups != null) {
                appendLine(resources.getQuantityString(R.plurals.status_mode_contacts, contacts.contacts.size, contacts.contacts.size))
            }
            if (!contacts.enforced && !contacts.selfProfile) appendLine(getString(R.string.status_contacts_not_enforced))
            val pending = LocalContactPolicySource(this@MainActivity).pending().size
            if (pending > 0) appendLine(resources.getQuantityString(R.plurals.status_contacts_pending, pending, pending))
            if (config.usesDefaultPin) appendLine(getString(R.string.status_default_pin))
            if (localBootWarning) appendLine(getString(R.string.setup_bootloader_warning))
            // #23: the server's verdict on the boot state; only shown when it is a warning.
            org.plainphone.app.sync.AttestationRunner.lastState(this@MainActivity)
                ?.takeIf { it in setOf("unlocked", "custom-os", "failed-boot") }
                ?.let { appendLine(getString(R.string.status_attestation_warning)) }
        }
        report.text = Lock.lastReport(this)
        pairButton.visibility = if (PairingActivity.canPairWithoutPin(this)) View.VISIBLE else View.GONE
        todayButton.visibility = if (HomeActivity.hasContent(this)) View.VISIBLE else View.GONE
        val safety = org.plainphone.app.safety.SafetyStore(this)
        sharingLine.text = when {
            !safety.sharingAlways -> getString(R.string.sharing_open)
            safety.alwaysUntilMs != null ->
                getString(R.string.location_always_badge_until, org.plainphone.app.safety.Safety.dateTime(this, safety.alwaysUntilMs!!))
            else -> getString(R.string.location_always_title)
        }
        sharingLine.setTypeface(null, if (safety.sharingAlways) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun onVersionTapped() {
        taps++
        if (taps >= TAPS_TO_MAINTENANCE) {
            taps = 0
            startActivity(Intent(this, MaintenanceActivity::class.java))
        }
    }

    private fun isDeviceOwner() = getSystemService(DevicePolicyManager::class.java).isDeviceOwnerApp(packageName)

    companion object {
        const val TAPS_TO_MAINTENANCE = 7
        private const val REQUEST_ROLE = 1
        private const val REQUEST_BATTERY = 2
    }
}

internal object BuildConfigInfo {
    fun versionName(activity: Activity): String =
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "?"
}


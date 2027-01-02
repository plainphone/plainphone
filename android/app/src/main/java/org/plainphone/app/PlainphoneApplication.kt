// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import org.plainphone.app.catalog.CatalogAccounts
import org.plainphone.app.catalog.InstallWindow
import org.plainphone.app.home.HomeGuard
import org.plainphone.app.safety.Safety
import org.plainphone.app.sync.SyncScheduler
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.time.TimeTicker
import org.plainphone.app.update.AppUpdateWindow
import org.plainphone.app.update.AppUpdateWorker
import org.plainphone.app.update.SelfUpdate

/**
 * Wakes the sync when it matters: the screen turns on (rules and "Find" within a minute while
 * the phone is in use, and school time switches exactly when someone looks) and the network
 * comes back. These broadcasts only reach a running app, and Plainphone usually runs: it is the
 * phone and SMS app. The 15-minute periodic sync covers the rest.
 */
class PlainphoneApplication : Application() {
    private var lastNetworkKick = 0L
    private val phoneLanguage by lazy { PhoneLanguage(this) }

    private val syncStore by lazy { SyncStore(this) }

    private fun applyStoredPhoneLanguage() {
        runCatching {
            phoneLanguage.apply(if (syncStore.released) null else syncStore.rules()?.language)
        }.onFailure { Log.w("Plainphone", "could not apply phone language", it) }
    }

    internal fun refreshPhoneLanguage() {
        mainExecutor.execute(::applyStoredPhoneLanguage)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        phoneLanguage.onConfigurationChanged()
    }

    override fun onCreate() {
        super.onCreate()
        org.plainphone.app.billing.Stores.rememberInstallation(this)
        org.plainphone.app.billing.Stores.watchPurchases(this)
        applyStoredPhoneLanguage()
        runCatching {
            // Install window (catalog apps) and new apps: react the moment a package arrives.
            registerReceiver(
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val pkg = intent.data?.schemeSpecificPart ?: return
                        SyncStore(context).markAppsDirty()
                        val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                        // App update window: updates are counted, a new app is hidden at once.
                        if (intent.action == Intent.ACTION_PACKAGE_ADDED) AppUpdateWindow.onPackageAddedAsync(context, pkg, replacing)
                        if (intent.action != Intent.ACTION_PACKAGE_ADDED || replacing) return
                        InstallWindow.onPackageAdded(context, pkg)
                        SyncScheduler.now(context, "app installed")
                    }
                },
                IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply {
                    addAction(Intent.ACTION_PACKAGE_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_CHANGED)
                    addDataScheme("package")
                },
            )
        }.onFailure { Log.e("Plainphone", "could not watch package changes", it) }
        runCatching {
            registerReceiver(
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        SyncStore(context).markAppsDirty()
                    }
                },
                IntentFilter(Intent.ACTION_LOCALE_CHANGED),
            )
        }.onFailure { Log.e("Plainphone", "could not watch locale changes", it) }
        // Package and locale broadcasts can be missed while the process is stopped. Mark after both
        // receivers are registered, so a change between the two registrations is not lost.
        SyncStore(this).markAppsDirty()
        Lock.recoverInstallAsync(this)
        runCatching { CatalogAccounts.watchAccounts(this) }
            .onFailure { Log.w("Plainphone", "Could not watch Google accounts", it) }
        runCatching { Safety.createChannels(this) }
            .onFailure { Log.e("Plainphone", "could not set up safety notifications", it) }
        org.plainphone.app.distribution.Distribution.onStateChanged(this)
        Thread({
            runCatching { SyncScheduler.enrollIfNeeded(this) }
                .onFailure { Log.e("Plainphone", "could not schedule QR enrollment", it) }
            runCatching { SyncScheduler.ensurePeriodic(this) }
                .onFailure { Log.e("Plainphone", "could not set up periodic sync", it) }
            runCatching { SelfUpdate.onStart(this) }
                .onFailure { Log.e("Plainphone", "could not set up self-updates", it) }
            runCatching { AppUpdateWorker.schedule(this) }
                .onFailure { Log.e("Plainphone", "could not set up nightly app updates", it) }
        }, "plainphone-sync-startup").start()
        try {
            HomeGuard.onAppStart(this)
            registerReceiver(
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        Lock.applyIfNeededAsync(context, "screen on") {}
                        SyncScheduler.now(context, "screen on")
                    }
                },
                IntentFilter(Intent.ACTION_SCREEN_ON),
            )
            // Screen off: keep looking for a ring or an "Are you okay?" every 2 minutes (docs/location.md).
            registerReceiver(
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        Safety.scheduleIdlePoll(context)
                    }
                },
                IntentFilter(Intent.ACTION_SCREEN_OFF),
            )
            TimeTicker.register(this)
            org.plainphone.app.sos.SilentSos.watchPowerButton(this)
            // On startup or a host switch the lock can confirm the VPN step on the next sync.
            org.plainphone.app.light.vpn.VpnEvents.listener = { event ->
                when (event) {
                    org.plainphone.app.light.vpn.VpnEvent.Started -> SyncScheduler.vpnReady(this, "DNS filter started")
                    org.plainphone.app.light.vpn.VpnEvent.HostChanged -> SyncScheduler.vpnReady(this, "DNS resolver changed")
                    org.plainphone.app.light.vpn.VpnEvent.Stopped -> SyncScheduler.now(this, "DNS filter stopped")
                }
            }
            val dnsObserver = object : android.database.ContentObserver(android.os.Handler(mainLooper)) {
                override fun onChange(selfChange: Boolean) {
                    if (org.plainphone.app.light.Mode.isLight(this@PlainphoneApplication)) {
                        SyncScheduler.soon(this@PlainphoneApplication, 2)
                    }
                }
            }
            for (key in listOf("private_dns_mode", "private_dns_specifier")) {
                contentResolver.registerContentObserver(android.provider.Settings.Global.getUriFor(key), false, dnsObserver)
            }
            getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        // A waiting SOS goes now, not at its next backoff; never throttled.
                        runCatching { org.plainphone.app.sos.SosSender.retryPending(this@PlainphoneApplication) }
                            .onFailure { Log.e("Plainphone", "could not retry a pending SOS", it) }
                        val now = System.currentTimeMillis()
                        val lastSync = SyncStore(this@PlainphoneApplication).lastSyncAtMs ?: 0L
                        if (now - lastSync < 60_000L || now - lastNetworkKick < 60_000L) return
                        lastNetworkKick = now
                        SyncScheduler.now(this@PlainphoneApplication, "network change")
                    }
                },
            )
        } catch (e: Exception) {
            // Never let the sync hooks stop the phone app from starting.
            Log.e("Plainphone", "could not set up sync triggers", e)
        }
        runCatching { RoleWatcher.register(this) }.onFailure { Log.e("Plainphone", "could not watch the phone app role", it) }
    }
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.os.SystemClock
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

fun Context.homes() = packageManager.queryIntentActivities(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0,
).map { it.activityInfo.packageName }.toSet()

fun Context.watchPackages(receiver: BroadcastReceiver) {
    registerReceiver(receiver, IntentFilter().apply {
        addAction(Intent.ACTION_PACKAGE_ADDED)
        addAction(Intent.ACTION_PACKAGE_REMOVED)
        addAction(Intent.ACTION_PACKAGE_CHANGED)
        addDataScheme("package")
    })
}

private object Handlers : BroadcastReceiver() {
    @Volatile private var cached: NeverPause? = null
    private var expires = 0L
    private var owner = java.lang.ref.WeakReference<Context>(null)

    override fun onReceive(context: Context, intent: Intent) { cached = null }

    @Synchronized fun get(context: Context): NeverPause {
        val app = context.applicationContext
        if (owner.get() !== app) {
            app.watchPackages(this)
            owner = java.lang.ref.WeakReference(app)
            cached = null
        }
        val now = SystemClock.elapsedRealtime()
        if (now < expires) cached?.let { return it }
        expires = now + 45_000
        return context.resolveHandlers().also { cached = it }
    }
}

fun Context.neverPause() = Handlers.get(this)

private fun Context.resolveHandlers(): NeverPause = runCatching {
    val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    fun handler(action: String) = packageManager.resolveActivity(
        Intent(action), PackageManager.MATCH_DEFAULT_ONLY,
    )?.activityInfo?.packageName
    val cameras = packageManager.queryIntentActivities(
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), PackageManager.MATCH_DEFAULT_ONLY,
    ).filter { it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
        .map { it.activityInfo.packageName }
    val camera = handler(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    // Some social apps also answer the camera shortcut. They can still be paused.
    NeverPause(homes() + (cameras + listOfNotNull(camera) - Social.offered) + listOfNotNull(
        packageName, handler("android.intent.action.MANAGE_PERMISSIONS"),
        getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
        Telephony.Sms.getDefaultSmsPackage(this),
        keyboard?.let { ComponentName.unflattenFromString(it)?.packageName },
        handler(Intent.ACTION_DIAL),
        handler(Settings.ACTION_SETTINGS),
    ))
}.getOrElse { NeverPause(null) }

fun Context.label(pkg: String) = runCatching {
    packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager).toString()
}.getOrDefault(pkg)

private val messengers = setOf(
    "com.facebook.orca", "com.facebook.mlite", "com.whatsapp", "com.whatsapp.w4b",
    "com.microsoft.teams", "org.thoughtcrime.securesms", "org.telegram.messenger",
    "org.telegram.messenger.web", "org.thunderdog.challegram", "com.discord", "com.Slack",
)

fun Context.usedForCalls(pkg: String): Boolean = pkg in messengers || runCatching {
    val info = packageManager.getPackageInfo(pkg, PackageManager.GET_SERVICES or PackageManager.GET_PERMISSIONS)
    val selfManaged = Manifest.permission.MANAGE_OWN_CALLS in info.requestedPermissions.orEmpty()
    info.services.orEmpty().any { service ->
        service.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL != 0 ||
            (selfManaged && service.permission == Manifest.permission.BIND_TELECOM_CONNECTION_SERVICE)
    }
}.getOrDefault(false)

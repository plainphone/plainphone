// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import android.app.*
import android.content.*
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.AudioPlaybackConfiguration
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import org.plainphone.solo.R
import org.plainphone.solo.home.LookStore
import org.plainphone.solo.home.syncHome
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.Store
import org.plainphone.solo.ui.MainActivity

fun Context.usageAccess() = runCatching {
    getSystemService(AppOpsManager::class.java)!!.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName,
    ) == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

fun Context.access() = usageAccess() && Settings.canDrawOverlays(this)
fun Context.awake() = getSystemService(PowerManager::class.java)!!.isInteractive &&
    !getSystemService(KeyguardManager::class.java)!!.isKeyguardLocked
fun List<AudioPlaybackConfiguration>.hasCall() = any {
    when (it.audioAttributes.usage) {
        AudioAttributes.USAGE_NOTIFICATION_RINGTONE, AudioAttributes.USAGE_VOICE_COMMUNICATION,
        AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING -> true
        else -> false
    }
}

fun Context.audioMode() = runCatching {
    val audio = getSystemService(AudioManager::class.java)!!
    val mode = audio.mode
    if (mode == AudioManager.MODE_NORMAL && audio.activePlaybackConfigurations.hasCall()) -2 else mode
}.getOrDefault(-2)

private const val CHANNEL = "pause"
const val WATCH_ID = 1

fun Context.notice(active: Boolean, stopped: Boolean = false): Notification {
    val manager = getSystemService(NotificationManager::class.java)!!
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW)
            .apply { setShowBadge(false) },
    )
    val immutable = PendingIntent.FLAG_IMMUTABLE
    val intent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), immutable)
    val builder = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification)
        .setContentIntent(intent).setOngoing(active).setOnlyAlertOnce(true)
        .setContentTitle(getString(if (active) R.string.active else if (stopped) R.string.stopped else R.string.missing))
    if (active) {
        val off = PendingIntent.getBroadcast(this, 1, Intent(this, OffReceiver::class.java), immutable)
        builder.addAction(Notification.Action.Builder(null, getString(R.string.switch_off), off).build())
    }
    return builder.build()
}

/** A quiet notification that leaves by itself when the time is used. */
fun Context.limitNotice(name: String, left: Int) {
    val manager = getSystemService(NotificationManager::class.java)!!
    manager.createNotificationChannel(
        NotificationChannel("limit", getString(R.string.time_limits), NotificationManager.IMPORTANCE_LOW)
            .apply { setShowBadge(false) },
    )
    val intent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val title = resources.getQuantityString(R.plurals.limit_soon, left, left, name)
    runCatching {
        manager.notify(3, Notification.Builder(this, "limit").setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(intent).setAutoCancel(true).setTimeoutAfter(left * 60_000L).setContentTitle(title).build())
    }
}

fun Context.stoppedNotice() {
    val manager = getSystemService(NotificationManager::class.java)!!
    if (manager.areNotificationsEnabled()) runCatching { manager.notify(2, notice(false, stopped = true)) }
}

fun Context.syncSolo(rules: Rules = Store(this).read()) {
    syncHome(rules)
    val service = Intent(this, PauseService::class.java)
    val wanted = rules.copy(errands = LookStore(this).read().free).active
    val manager = getSystemService(NotificationManager::class.java)!!
    if (wanted && access()) {
        if (runCatching { startForegroundService(service) }.getOrNull() == null) stoppedNotice()
        return
    }
    stopService(service)
    if (wanted && manager.areNotificationsEnabled()) {
        runCatching { manager.notify(2, notice(false)) }
        org.plainphone.solo.time.SoloWidget.refresh(applicationContext)
    } else manager.cancel(2)
}

class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            context.syncSolo()
        }
    }
}

class OffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context)
        store.save(store.read().copy(enabled = false))
        context.syncSolo()
    }
}

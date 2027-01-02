// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.plainphone.solo.R
import org.plainphone.solo.rules.neverPause
import org.plainphone.solo.time.recentUse
import org.plainphone.solo.ui.App
import org.plainphone.solo.ui.tryStart

private const val RETRY = 3_000L

/** The last list, so the home screen can draw its apps in the first picture after a return. */
@Volatile internal var last: List<App>? = null

private fun Context.launcherApps() = getSystemService(LauncherApps::class.java)!!

private fun Context.user(app: App): UserHandle? =
    if (app.profile == null) Process.myUserHandle()
    else getSystemService(UserManager::class.java)?.getUserForSerialNumber(app.profile)

/** Every app in every open profile: a work profile and second copies of apps are profiles of their own. */
fun Context.catalog(): List<App> {
    val never = neverPause()
    val users = getSystemService(UserManager::class.java)
    return launcherApps().profiles.flatMap { user ->
        val profile = if (user == Process.myUserHandle()) null else users?.getSerialNumberForUser(user)
        val activities = runCatching { launcherApps().getActivityList(null, user) }
            // Without the phone's own apps the list is no answer, and the caller tries again.
            .getOrElse { if (profile == null) throw it else emptyList() }
        activities.groupBy { it.componentName.packageName }.flatMap { (pkg, list) ->
            // Some packages hold two apps, such as Phone and Contacts. The main one keeps the plain package name.
            val main = if (list.size == 1 || profile != null) list.first().name
                else packageManager.getLaunchIntentForPackage(pkg)?.component?.className
                    ?.takeIf { name -> list.any { it.name == name } } ?: list.first().name
            list.map { it.toApp(pkg, main, profile, pkg in never) }
        }
    }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
}

private fun LauncherActivityInfo.toApp(pkg: String, main: String, profile: Long?, essential: Boolean) =
    App(pkg, label.toString(), essential, profile = profile, activity = name, main = name == main)

fun Context.launch(app: App) {
    val user = user(app)
    val activity = app.activity
    val opened = user != null && activity != null && runCatching {
        launcherApps().startMainActivity(ComponentName(app.pkg, activity), user, null, null)
    }.isSuccess
    if (opened) return
    val plain = if (app.profile == null) packageManager.getLaunchIntentForPackage(app.pkg) else null
    if (plain != null) tryStart(plain) else Toast.makeText(this, R.string.unavailable, Toast.LENGTH_SHORT).show()
}

fun Context.showInfo(app: App) {
    val user = user(app) ?: return
    runCatching { launcherApps().startAppDetailsActivity(ComponentName(app.pkg, app.activity.orEmpty()), user, null, null) }
}

/** Null until the apps are read the first time. */
@Composable
fun homeApps(refresh: Int, names: Map<String, String>, read: (Context) -> List<App> = Context::catalog): List<App>? {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(pkg: String, user: UserHandle) { revision++ }
            override fun onPackageAdded(pkg: String, user: UserHandle) { revision++ }
            override fun onPackageChanged(pkg: String, user: UserHandle) { revision++ }
            override fun onPackagesAvailable(pkgs: Array<out String>, user: UserHandle, replacing: Boolean) { revision++ }
            override fun onPackagesUnavailable(pkgs: Array<out String>, user: UserHandle, replacing: Boolean) { revision++ }
        }
        context.launcherApps().registerCallback(callback)
        onDispose { context.launcherApps().unregisterCallback(callback) }
    }
    val list by produceState(last, revision) {
        while (true) {
            // A home screen must outlive one bad answer from Android, so the last list stays meanwhile.
            val read = withContext(Dispatchers.IO) { runCatching { read(context) }.getOrNull() }
            if (read != null) {
                last = read
                value = read
                break
            }
            delay(RETRY)
        }
    }
    val used by produceState(emptyMap<String, Long>(), refresh, revision) {
        value = withContext(Dispatchers.IO) { context.recentUse() }
    }
    val second = stringResource(R.string.second_copy)
    return remember(list, used, names, second) {
        list?.map { app ->
            val name = names[app.id] ?: if (app.profile == null) app.name else "${app.name} ($second)"
            app.copy(name = name, original = app.name, used = if (app.profile == null) used[app.pkg] ?: 0 else 0)
        }?.sortedBy { it.name.lowercase() }
    }
}

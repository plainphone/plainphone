// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.plainphone.solo.R
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.ui.*

fun Context.homeAlias() = ComponentName(this, "$packageName.home.CalmHome")

fun Context.syncHome(rules: Rules) {
    val alias = homeAlias()
    val state = if (rules.enabled && rules.home) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    if (packageManager.getComponentEnabledSetting(alias) != state) {
        packageManager.setComponentEnabledSetting(alias, state, PackageManager.DONT_KILL_APP)
    }
}

data class HomeRequest(val fallback: Boolean, val launch: () -> Unit)

@Composable
fun homeRequest(): HomeRequest {
    val context = LocalContext.current
    val manager = context.getSystemService(RoleManager::class.java)
    var fallback by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        fallback = manager?.isRoleHeld(RoleManager.ROLE_HOME) != true
    }
    return HomeRequest(fallback) {
        if (manager?.isRoleHeld(RoleManager.ROLE_HOME) != true) {
            if (manager == null || !manager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                fallback = true
            } else runCatching { launcher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                .onFailure { fallback = true }
        }
    }
}

@Composable
fun HomeSettings(apps: List<App>, r: Rules, save: (Rules) -> Unit, request: HomeRequest = homeRequest(),
                 usage: Boolean = true, explain: () -> Unit = {}, errands: () -> Unit = {}) {
    val context = LocalContext.current
    if (!r.enabled) Text(stringResource(R.string.home_enables))
    Toggle(stringResource(R.string.home), r.enabled && r.home) {
        save(r.copy(enabled = r.enabled || it, home = it))
    }
    if (r.enabled && r.home && context.getSystemService(RoleManager::class.java)
            ?.isRoleHeld(RoleManager.ROLE_HOME) == false) {
        if (request.fallback) Link(stringResource(R.string.home_settings)) {
            context.tryStart(Intent(Settings.ACTION_HOME_SETTINGS))
        } else Link(stringResource(R.string.set_default), request.launch)
    }
    if (HomeGuard.gaveUp(context)) Text(stringResource(R.string.home_gave_up))
    if (r.enabled && r.home) LookSettings(apps)
    Link(stringResource(R.string.errands), errands)
    Toggle(stringResource(R.string.show_time), r.showTime) { save(r.copy(showTime = it)) }
    if (r.showTime && !usage) Link(stringResource(R.string.tap_setup), explain)
    BackupLinks()
    Text(stringResource(R.string.choose_eight))
    val installed = apps.map { it.pkg }.toSet()
    val chosen = r.favourites.filter { it in installed || it.any { c -> c in ":@/" } }
    // Folders, second copies and work apps are added on the home screen itself, but can be taken off here.
    val look = remember(r) { LookStore(context).read() }
    if (apps.isNotEmpty()) chosen.filter { it !in installed }.forEach { id -> key(id) {
        val pkg = id.substringBefore('@').substringBefore('/')
        val name = look.folders.find { it.key == id }?.name ?: look.names[id] ?: apps.find { it.pkg == pkg }?.name ?: pkg
        Toggle(name, true) { save(r.copy(favourites = r.favourites - id)) }
    } }
    var search by rememberSaveable { mutableStateOf("") }
    SearchField(search, { search = it })
    val searching = search.isNotBlank()
    val shown = remember(apps, search) { if (searching) apps.search(search) else apps }
    if (searching && shown.isEmpty() && apps.isNotEmpty()) NoMatch()
    shown.forEach { app ->
        val checked = app.pkg in r.favourites
        val open = checked || chosen.size < 8
        if (open || searching) {
            key(app.pkg) {
                Toggle(app.name, checked, app.pkg.takeIf { searching }, open) {
                    save(r.copy(favourites = if (it) chosen + app.pkg else chosen - app.pkg))
                }
            }
        }
    }
}

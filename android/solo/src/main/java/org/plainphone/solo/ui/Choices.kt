// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.ui

import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.plainphone.solo.R
import org.plainphone.solo.rules.*
import org.plainphone.solo.time.durationText
import org.plainphone.solo.time.recentUse

data class App(val pkg: String, val name: String, val essential: Boolean = false, val calls: Boolean = false,
    val used: Long = 0, val profile: Long? = null, val activity: String? = null, val main: Boolean = true,
    val original: String? = null) {
    /** The package name for an ordinary app, so choices made before there were profiles still fit. */
    val id get() = pkg + (if (main) "" else "/$activity") + (profile?.let { "@$it" } ?: "")
}

@Composable
fun installedApps(forPicker: Boolean = false, refresh: Int = 0): List<App>? {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { revision++ }
        }
        context.watchPackages(receiver)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val list by produceState<List<App>?>(null, revision, forPicker) {
        value = withContext(Dispatchers.IO) { context.apps(forPicker) }
    }
    // Use changes far more often than the installed apps, so it is read again on every return.
    val used by produceState(emptyMap<String, Long>(), refresh, revision) {
        value = withContext(Dispatchers.IO) { context.recentUse() }
    }
    return remember(list, used) { list?.map { it.copy(used = used[it.pkg] ?: 0) } }
}

private fun Context.apps(forPicker: Boolean): List<App> {
    val never = if (forPicker) neverPause() else NeverPause()
    return packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
    ).distinctBy { it.activityInfo.packageName }.map {
        val pkg = it.activityInfo.packageName
        App(pkg, it.loadLabel(packageManager).toString(), pkg in never, forPicker && usedForCalls(pkg))
    }.sortedBy { it.name.lowercase() }
}

@Composable
fun Toggle(text: String, selected: Boolean, icon: String? = null, enabled: Boolean = true,
           change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(selected, enabled, role = Role.Checkbox,
        onValueChange = change), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { AppIcon(it) }
        Text(text, Modifier.weight(1f))
        Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun Link(text: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = click),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun Picker(list: List<App>, r: Rules, save: (Rules) -> Unit) {
    val choices = list.filterNot { it.essential || it.pkg in r.errands }
    var search by rememberSaveable { mutableStateOf("") }
    @Composable fun Choice(app: App, icon: String? = null) {
        Toggle(app.name, app.pkg in r.picked, icon) {
            save(r.copy(picked = if (it) r.picked + app.pkg else r.picked - app.pkg))
        }
        if (app.calls) Text(stringResource(R.string.call_warning), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SearchField(search, { search = it })
    if (search.isNotBlank()) {
        val found = remember(choices, search) { choices.search(search) }
        if (found.isEmpty() && list.isNotEmpty()) NoMatch()
        found.forEach { key(it.pkg) { Choice(it, it.pkg) } }
        return
    }
    for (social in listOf(true, false)) {
        val group = choices.filter { (it.pkg in Social.offered) == social }
        if (group.isEmpty()) continue
        Text(stringResource(if (social) R.string.social else R.string.other), style = MaterialTheme.typography.titleLarge)
        group.forEach { Choice(it) }
    }
}

@Composable
fun LimitChips(limit: Int?, pick: (Int?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(null, 15, 30, 45, 60, 90, 120).forEach { n ->
            FilterChip(limit == n, { pick(n) },
                { Text(if (n == null) stringResource(R.string.no_limit) else "$n ${stringResource(R.string.minutes)}") })
        }
    }
}

@Composable
fun LimitPicker(list: List<App>, r: Rules, save: (Rules) -> Unit) {
    val choices = list.filterNot { it.essential || it.pkg in r.errands }
    var search by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf("") }
    // Fixed while the page is open, so a new limit does not move the app away from the finger.
    val first = remember { r.limits.keys }
    @Composable fun Choice(app: App, icon: String? = null) {
        val limit = r.limits[app.pkg]
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) {
            chosen = if (chosen == app.pkg) "" else app.pkg
        }, verticalAlignment = Alignment.CenterVertically) {
            icon?.let { AppIcon(it) }
            Text(app.name, Modifier.weight(1f).padding(end = 12.dp))
            if (limit != null) Text("$limit ${stringResource(R.string.minutes)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (chosen != app.pkg) return
        LimitChips(limit) { n -> save(r.copy(limits = if (n == null) r.limits - app.pkg else r.limits + (app.pkg to n))) }
        if (app.calls) Text(stringResource(R.string.call_warning), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(stringResource(R.string.limit_info), color = MaterialTheme.colorScheme.onSurfaceVariant)
    SearchField(search, { search = it })
    if (search.isNotBlank()) {
        val found = remember(choices, search) { choices.search(search) }
        if (found.isEmpty() && list.isNotEmpty()) NoMatch()
        found.forEach { key(it.pkg) { Choice(it, it.pkg) } }
        return
    }
    val (limited, rest) = choices.partition { it.pkg in first }
    limited.forEach { key(it.pkg) { Choice(it) } }
    for (social in listOf(true, false)) {
        val group = rest.filter { (it.pkg in Social.offered) == social }
        if (group.isEmpty()) continue
        Text(stringResource(if (social) R.string.social else R.string.other), style = MaterialTheme.typography.titleLarge)
        group.forEach { key(it.pkg) { Choice(it) } }
    }
}

@Composable
fun Schedule(r: Rules, save: (Rules) -> Unit) {
    val context = LocalContext.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Mode.entries.forEach { mode ->
            FilterChip(r.mode == mode, {
                val windows = r.windows.ifEmpty { listOf(Window(540, 1020, DayOfWeek.entries.toSet())) }
                save(r.copy(mode = mode, windows = windows))
            }, { Text(stringResource(if (mode == Mode.ALWAYS) R.string.always else R.string.times)) })
        }
    }
    if (r.mode != Mode.TIMES) return
    if (r.windows.isEmpty()) Text(stringResource(R.string.no_windows))
    r.windows.forEachIndexed { index, w ->
        fun update(new: Window) = save(r.copy(windows = r.windows.toMutableList().apply { set(index, new) }))
        HorizontalDivider()
        for (start in listOf(true, false)) {
            val value = if (start) w.start else w.end
            val label = stringResource(if (start) R.string.start else R.string.end)
            Link("$label  ${LocalTime.ofSecondOfDay(value * 60L)}") {
                TimePickerDialog(context, { _, h, m ->
                    if (start) update(w.copy(start = h * 60 + m)) else update(w.copy(end = h * 60 + m))
                }, value / 60, value % 60, true).show()
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOfWeek.entries.forEach { day ->
                FilterChip(day in w.days, {
                    update(w.copy(days = if (day in w.days) w.days - day else w.days + day))
                }, { Text(day.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0])) })
            }
        }
        if (w.days.isEmpty()) Text(stringResource(R.string.days))
        TextButton({ save(r.copy(windows = r.windows.filterIndexed { i, _ -> i != index })) }) {
            Text(stringResource(R.string.remove))
        }
    }
    Link(stringResource(R.string.add)) {
        save(r.copy(windows = r.windows + Window(540, 1020, DayOfWeek.entries.toSet())))
    }
}

@Composable
fun PauseSettings(r: Rules, save: (Rules) -> Unit) {
    for (wait in listOf(true, false)) {
        Text(stringResource(if (wait) R.string.wait_time else R.string.duration))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val options = if (wait) listOf(5, 10, 20, 30) else listOf(5, 10, 15)
            options.forEach { n ->
                FilterChip((if (wait) r.seconds else r.minutes) == n,
                    { save(if (wait) r.copy(seconds = n) else r.copy(minutes = n)) }, { Text(n.toString()) })
            }
        }
    }
    Toggle(stringResource(R.string.ask), r.ask) { save(r.copy(ask = it)) }
}

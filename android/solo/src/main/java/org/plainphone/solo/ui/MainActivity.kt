// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import java.time.LocalTime
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.plainphone.solo.BuildConfig
import org.plainphone.solo.R
import org.plainphone.solo.rules.*
import org.plainphone.solo.watch.*
import org.plainphone.solo.time.*
import org.plainphone.solo.home.*

fun Context.tryStart(intent: Intent) {
    if (runCatching { startActivity(intent) }.isFailure) {
        Toast.makeText(this, R.string.unavailable, Toast.LENGTH_SHORT).show()
    }
}

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SoloTheme { SettingsScreen(refresh, intent.getBooleanExtra("choose", false), intent.getBooleanExtra("time", false),
            intent.getBooleanExtra("access", false)) } }
    }

    override fun onResume() {
        super.onResume()
        refresh++
        if (Store(this).read().setup) syncSolo()
    }
}

@Composable
fun SettingsScreen(refresh: Int, choose: Boolean = false, time: Boolean = false, access: Boolean = false) {
    val context = LocalContext.current
    val store = remember { Store(context) }
    var rules by remember { mutableStateOf(store.read()) }
    DisposableEffect(store) {
        val stop = store.observe { rules = it }
        onDispose(stop)
    }
    var page by rememberSaveable { mutableIntStateOf(if (choose) R.string.home else if (time) R.string.time else 0) }
    var step by rememberSaveable { mutableIntStateOf(if (rules.setup) -1 else 0) }
    val list = installedApps(forPicker = true, refresh = refresh)
    var usage by remember { mutableStateOf(false) }
    var display by remember { mutableStateOf(false) }
    val home = homeRequest()
    var explanation by rememberSaveable { mutableIntStateOf(when {
        !access || !rules.setup -> 0
        !context.usageAccess() -> R.string.usage
        !Settings.canDrawOverlays(context) -> R.string.overlay
        else -> 0
    }) }
    var attempted by rememberSaveable { mutableIntStateOf(0) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(refresh) {
        rules = store.read()
        usage = context.usageAccess()
        display = Settings.canDrawOverlays(context)
        // Setup may have ended before these were needed, so one leads to the next.
        explanation = when {
            explanation == R.string.usage && usage -> if (rules.watching && !display) R.string.overlay else 0
            explanation == R.string.overlay && display -> if (usage && Build.VERSION.SDK_INT >= 33 &&
                !context.getSystemService(NotificationManager::class.java)!!.areNotificationsEnabled()) R.string.notifications else 0
            else -> explanation
        }
    }
    fun save(new: Rules) {
        if (rules.enabled && new.enabled && !store.read().enabled) {
            rules = store.read()
            return
        }
        val requestHome = new.home && new.enabled && !(rules.home && rules.enabled)
        store.save(new)
        rules = new
        if (new.setup) context.syncSolo(new)
        if (requestHome) home.launch()
    }

    fun explain(needUsage: Boolean) {
        attempted = 0
        explanation = if (needUsage) R.string.usage else R.string.overlay
    }

    fun back() {
        when {
            explanation != 0 -> explanation = 0
            step == 6 && !rules.watching -> step = 1
            step > 0 -> step--
            page == R.string.errands -> page = R.string.home
            else -> page = 0
        }
    }

    BackHandler(page != 0 || step > 0 || explanation != 0) { back() }
    key(page, step, explanation) {
        val steps: (@Composable ColumnScope.() -> Unit)? = if (step < 0 || step in 3..4 || explanation != 0) null else ({
            Primary(stringResource(if (step == 6) R.string.done else R.string.next), list != null) {
                val previous = step
                if (step == 6) {
                    save(rules.copy(setup = true, enabled = true))
                    step = -1
                } else if (step == 1 && !rules.watching) step = 6 else step++
                if (previous == 5 && Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (step == 5) TextButton({ step++ }) { Text(stringResource(R.string.not_now)) }
        })
        Page(steps, writing = page == R.string.message) {
            val permission = when {
                explanation != 0 -> explanation
                step == 3 -> R.string.usage
                step == 4 -> R.string.overlay
                else -> 0
            }
            if (permission == R.string.notifications) {
                PageTitle(stringResource(permission), ::back)
                Text(stringResource(R.string.notification_info))
                Primary(stringResource(R.string.next)) {
                    explanation = 0
                    if (Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                TextButton({ explanation = 0 }) { Text(stringResource(R.string.not_now)) }
            } else if (permission != 0) {
                val needUsage = permission == R.string.usage
                val granted = if (needUsage) usage else display
                PageTitle(stringResource(permission), ::back)
                Text(stringResource(if (needUsage) R.string.usage_info else R.string.overlay_info))
                if (granted || attempted == permission) {
                    Text(stringResource(if (granted) R.string.granted else R.string.denied))
                }
                fun advance() {
                    attempted = 0
                    if (explanation != 0) explanation = 0 else step++
                }
                Primary(stringResource(if (granted) R.string.next else R.string.agree)) {
                    if (granted) advance() else {
                        attempted = permission
                        context.tryStart(if (needUsage) Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                            else Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.fromParts("package", context.packageName, null)))
                    }
                }
                if (!granted) TextButton(::advance) { Text(stringResource(R.string.not_now)) }
            } else if (step >= 0) {
                val titles = listOf(R.string.app_name, R.string.paused, R.string.schedule, R.string.usage,
                    R.string.overlay, R.string.notifications, R.string.done)
                if (step == 0) Title(stringResource(titles[step])) else PageTitle(stringResource(titles[step]), ::back)
                when (step) {
                    0 -> {
                        Text(stringResource(R.string.intro))
                        Text(stringResource(R.string.list_info), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Toggle(stringResource(R.string.home_first), rules.home) { save(rules.copy(home = it)) }
                    }
                    1 -> Picker(list.orEmpty(), rules, ::save)
                    2 -> Schedule(rules, ::save)
                    5 -> Text(stringResource(R.string.notification_info))
                    6 -> Text(stringResource(R.string.ready))
                }
            } else if (page == 0) {
                val optimised = !context.getSystemService(PowerManager::class.java)!!
                    .isIgnoringBatteryOptimizations(context.packageName)
                val report = if (usage) currentReport(refresh) else null
                Dashboard(rules, usage, display, optimised, ::save, { page = it }, ::explain,
                    report?.days?.get(report.today), PauseService.running)
            } else {
                PageTitle(stringResource(page), ::back)
                when (page) {
                    R.string.paused -> Picker(list.orEmpty(), rules, ::save)
                    R.string.schedule -> Schedule(rules, ::save)
                    R.string.pause -> {
                        PauseSettings(rules, ::save)
                        InsteadSettings()
                        Link(stringResource(R.string.notifications)) {
                            context.tryStart(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }
                    }
                    R.string.time_limits -> LimitPicker(list.orEmpty(), rules, ::save)
                    R.string.time -> if (usage) {
                        currentReport(refresh)?.let { TimeScreen(it) }
                    } else Link(stringResource(R.string.tap_setup)) { explain(true) }
                    R.string.home -> HomeSettings(list.orEmpty(), rules, ::save, home, usage, { explain(true) }) { page = R.string.errands }
                    R.string.errands -> ErrandsSettings(list.orEmpty()) {
                        rules = store.read()
                        if (rules.setup) context.syncSolo(rules)
                    }
                    R.string.message -> Message()
                    R.string.about -> {
                        Text(BuildConfig.VERSION_NAME)
                        Text(stringResource(R.string.licence))
                        Link(stringResource(R.string.privacy_policy)) {
                            context.tryStart(Intent(Intent.ACTION_VIEW, "https://plainphone.org/privacy/".toUri()))
                        }
                        Link(stringResource(R.string.source_code)) {
                            context.tryStart(Intent(Intent.ACTION_VIEW, "https://github.com/plainphone/plainphone".toUri()))
                        }
                        Title(stringResource(R.string.limits))
                        Text(stringResource(R.string.details))
                        Text(stringResource(R.string.usage_info))
                    }
                }
            }
        }
    }
}

@Composable
fun Dashboard(
    rules: Rules, usage: Boolean, display: Boolean, optimised: Boolean,
    save: (Rules) -> Unit, visit: (Int) -> Unit, grant: (Boolean) -> Unit,
    day: Day? = null, running: Boolean = true,
) {
    val context = LocalContext.current
    val t = if (androidx.compose.foundation.isSystemInDarkTheme()) PlainTokens.Dark else PlainTokens.Light
    val count = rules.paused.size
    val label = stringResource(R.string.app_name)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(label, color = quiet, style = MaterialTheme.typography.labelLarge)
    Column(Modifier.fillMaxWidth().semantics { contentDescription = label }
        .toggleable(rules.enabled, role = Role.Switch, onValueChange = { save(rules.copy(enabled = it)) })) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (rules.enabled) R.string.on else R.string.off),
                Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            Switch(rules.enabled, null, colors = SwitchDefaults.colors(checkedTrackColor = t.brand,
                checkedThumbColor = t.onBrand, checkedBorderColor = t.ink))
        }
        val active = if (usage && display && running && rules.inSchedule(java.time.ZonedDateTime.now())) count else 0
        Text(when {
            !rules.enabled -> stringResource(R.string.off_summary)
            active == 0 -> stringResource(R.string.on_waiting)
            else -> pluralStringResource(R.plurals.on_summary, active, active)
        }, color = quiet)
    }
    Column(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { visit(R.string.time) }) {
        Text(stringResource(R.string.time))
        if (day == null) Text(stringResource(R.string.no_data), color = quiet)
        else FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(durationText(day.minutes), fontFamily = mono, style = MaterialTheme.typography.titleLarge)
            Text(pluralStringResource(R.plurals.unlock_count, day.unlocks, day.unlocks), fontFamily = mono,
                style = MaterialTheme.typography.titleLarge)
        }
    }
    when {
        rules.watching && (!usage || !display) -> Primary(stringResource(if (!usage) R.string.need_usage else R.string.need_display)) {
            grant(!usage)
        }
        !rules.watching -> Link(stringResource(R.string.empty)) { visit(R.string.paused) }
        rules.enabled && !running -> {
            Text(stringResource(R.string.stopped))
            Primary(stringResource(R.string.retry)) { context.syncSolo() }
        }
    }
    fun clock(minute: Int) = LocalTime.ofSecondOfDay(minute * 60L).toString()
    val schedule = when {
        rules.mode == Mode.ALWAYS -> stringResource(R.string.always)
        rules.windows.isEmpty() -> stringResource(R.string.no_windows)
        else -> rules.windows.joinToString(", ") { "${clock(it.start)}–${clock(it.end)}" }
    }
    val rows = listOf(
        R.string.paused to pluralStringResource(R.plurals.app_count, count, count),
        R.string.schedule to schedule,
        R.string.pause to stringResource(R.string.pause_summary, rules.seconds, rules.minutes),
        R.string.time_limits to pluralStringResource(R.plurals.app_count, rules.limited.size, rules.limited.size),
        R.string.home to stringResource(if (rules.enabled && rules.home) R.string.on else R.string.off),
        R.string.message to null, R.string.about to null,
    )
    for ((id, value) in rows) {
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { visit(id) },
            verticalArrangement = Arrangement.Center) {
            Text(stringResource(id), style = MaterialTheme.typography.labelLarge)
            if (value != null) Text(value, color = quiet)
        }
    }
    if (optimised && !rules.tipDismissed && rules.enabled) {
        HorizontalDivider()
        Text(stringResource(R.string.battery))
        Link(stringResource(R.string.battery_settings)) {
            context.tryStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        Text(stringResource(R.string.background_tip))
        Link(stringResource(R.string.app_settings)) {
            context.tryStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)))
        }
        TextButton({ save(rules.copy(tipDismissed = true)) }) { Text(stringResource(R.string.dismiss)) }
    }
}

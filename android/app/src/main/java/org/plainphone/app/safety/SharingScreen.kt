// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.safety

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.plainphone.app.R
import org.plainphone.app.distribution.AppDataDisclosure
import org.plainphone.app.distribution.Distribution
import org.plainphone.app.light.AppDataConsent
import org.plainphone.app.light.AppDataScreen
import org.plainphone.app.light.CalmScreen
import org.plainphone.app.sync.ServerRules
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.ui.PlainphoneTheme

/**
 * "What can my parents see?": the location mode in plain words, and every time this phone sent
 * its position in the last 30 days (kept only on the phone). Children have a right to know.
 */
class SharingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlainphoneTheme {
                val appData = Distribution.APP_DATA
                var asking by rememberSaveable { mutableStateOf(intent.getBooleanExtra(APP_DATA, false)) }
                var shared by remember { mutableStateOf(AppDataConsent.shared(this)) }
                if (asking && appData != null) {
                    BackHandler { asking = false }
                    AppDataScreen(appData) {
                        shared = AppDataConsent.shared(this)
                        asking = false
                    }
                    return@PlainphoneTheme
                }
                val store = SafetyStore(this)
                val rules = SyncStore(this).rules()
                SharingScreen(
                    mode = store.locationMode ?: ServerRules.LOCATION_OFF,
                    weeklySummary = rules?.profile == "child" && rules.weeklySummaryEnabled,
                    // "Update apps now" works with the nightly window off too: the child is told either way.
                    appUpdates = org.plainphone.app.light.Mode.isStrong(this),
                    appUpdatesNightly = org.plainphone.app.update.AppUpdateWindow.automatic(this),
                    hiddenSos = org.plainphone.app.sos.SosSharing.from(rules),
                    inbox = rules?.takeIf { it.profile == "child" && !it.release }?.inbox ?: org.plainphone.app.sync.InboxRules.OFF,
                    agreement = org.plainphone.app.sync.AgreementRules.forChild(rules),
                    extendedContacts = org.plainphone.app.extended.ExtendedFamily.rules(this).enabled,
                    snapshotMinutes = org.plainphone.app.extended.ExtendedFamily.snapshotRules(this).takeIf { it.enabled }?.minutes,
                    snapshotLog = org.plainphone.app.extended.ExtendedFamily.snapshotLog(this),
                    // Groups only narrow calls on an enforced list with a parent marked (docs/modes.md).
                    activeMode = org.plainphone.app.sync.Modes.shown(
                        rules,
                        org.plainphone.app.contacts.ContactPolicySources.get(this).rules().enforced,
                        org.plainphone.app.time.TrustedClock.of(this).now(),
                    ),
                    alwaysUntilMs = store.alwaysUntilMs,
                    log = store.sharingLog(),
                    format = { Safety.dateTime(this, it) },
                    appData = appData,
                    appDataShared = shared == true,
                    onAppData = {
                        if (shared == true) AppDataConsent.answer(this, share = false) else asking = true
                        shared = AppDataConsent.shared(this)
                    },
                    onClose = { finish() },
                )
            }
        }
    }

    companion object {
        private const val APP_DATA = "appData"

        fun intent(context: Context) = Intent(context, SharingActivity::class.java)

        /** Opens on the question about the list of apps and the minutes (Play edition). */
        fun appData(context: Context): Intent = intent(context).putExtra(APP_DATA, true)
    }
}

@Composable
fun SharingScreen(
    mode: String,
    alwaysUntilMs: Long?,
    log: List<SharingEntry>,
    format: (Long) -> String,
    weeklySummary: Boolean = false,
    appUpdates: Boolean = false,
    appUpdatesNightly: Boolean = true,
    hiddenSos: org.plainphone.app.sos.SosSharing = org.plainphone.app.sos.SosSharing.NONE,
    inbox: org.plainphone.app.sync.InboxRules = org.plainphone.app.sync.InboxRules.OFF,
    agreement: org.plainphone.app.sync.AgreementRules = org.plainphone.app.sync.AgreementRules.NONE,
    activeMode: org.plainphone.app.sync.ActiveMode? = null,
    /** Extended family contacts are on (docs/extended-family.md). */
    extendedContacts: Boolean = false,
    /** Location snapshots are on: how long a snapshot can be seen, in minutes. Null: off. */
    snapshotMinutes: Int? = null,
    /** Snapshots this phone shared, newest first; shown in the same list as the positions it sent. */
    snapshotLog: List<org.plainphone.app.extended.SnapshotLogEntry> = emptyList(),
    /** The list of apps and the minutes: the answer, and the way to change it. Null: this edition does not ask. */
    appData: AppDataDisclosure? = null,
    appDataShared: Boolean = false,
    onAppData: () -> Unit = {},
    onClose: () -> Unit,
) {
    val modeText = when (mode) {
        ServerRules.LOCATION_FIND -> stringResource(R.string.sharing_mode_find)
        ServerRules.LOCATION_CHECKIN -> stringResource(R.string.sharing_mode_checkin)
        ServerRules.LOCATION_ALWAYS -> if (alwaysUntilMs != null) {
            stringResource(R.string.sharing_mode_always, format(alwaysUntilMs))
        } else {
            stringResource(R.string.sharing_mode_always_open)
        }
        else -> stringResource(R.string.sharing_mode_off)
    }
    CalmScreen(
        eyebrow = stringResource(R.string.app_name),
        title = stringResource(R.string.sharing_title),
        body = modeText,
        primary = stringResource(android.R.string.ok),
        onPrimary = onClose,
    ) {
        if (mode != ServerRules.LOCATION_OFF) {
            Text(stringResource(R.string.sharing_only_latest), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Principle 1: the child is told what else the parents see, in plain words.
        if (appData != null) {
            Text(
                stringResource(if (appDataShared) appData.on else appData.off),
                fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onAppData, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (appDataShared) appData.stop else appData.read))
            }
        }
        if (weeklySummary) {
            val text = appData?.weeklySummaryOff?.takeIf { !appDataShared } ?: R.string.sharing_weekly_summary
            Text(stringResource(text), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (appUpdates) {
            val text = if (appUpdatesNightly) R.string.sharing_app_updates else R.string.sharing_app_updates_manual
            Text(stringResource(text), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        activeMode?.let { org.plainphone.app.home.ModeLines(it) }
        // The hidden SOS is hidden from others, never from the child.
        hiddenSos.powerPresses?.let { presses ->
            val text = if (hiddenSos.withPosition) R.plurals.sharing_hidden_power_position else R.plurals.sharing_hidden_power
            Text(pluralStringResource(text, presses, presses), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (hiddenSos.clock) {
            Text(stringResource(R.string.sharing_hidden_clock), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (hiddenSos.codeWords.isNotEmpty()) {
            val words = hiddenSos.codeWords.joinToString(", ") { "«$it»" }
            Text(stringResource(R.string.sharing_code_words, words), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (hiddenSos.callback) {
            Text(stringResource(R.string.sharing_callback), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The family inbox: who reads it, and that a check-in has no position (docs/family-inbox.md).
        if (inbox.enabled) {
            Text(stringResource(R.string.sharing_inbox), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (inbox.checkIns) Text(stringResource(R.string.sharing_inbox_check_in), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (extendedContacts) {
            Text(stringResource(R.string.sharing_extended), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (snapshotMinutes != null) {
            val (amount, hours) = org.plainphone.app.extended.SnapshotConfirm.duration(snapshotMinutes)
            val duration = if (hours) pluralStringResource(R.plurals.ext_for_hours, amount, amount) else pluralStringResource(R.plurals.ext_for_minutes, amount, amount)
            Text(stringResource(R.string.sharing_snapshots, duration), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AgreementSection(agreement)
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.sharing_latest), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (log.isEmpty() && snapshotLog.isEmpty()) {
            Text(stringResource(R.string.sharing_none), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            // Positions sent and snapshots shared, newest first.
            val rows = log.map { it.lastMs to (@Composable { LogRow(it, format) }) } +
                snapshotLog.map { it.atMs to (@Composable { SnapshotRow(it, format) }) }
            Column {
                rows.sortedByDescending { it.first }.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    row.second()
                }
            }
        }
        Text(stringResource(R.string.sharing_log_note), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "You shared your location with Grandma at 16:40, until 17:40": the child sees every snapshot. */
@Composable
private fun SnapshotRow(e: org.plainphone.app.extended.SnapshotLogEntry, format: (Long) -> String) {
    val who = e.names.ifEmpty { stringResource(R.string.ext_your_parents) }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(stringResource(R.string.sharing_snapshot_log, who, format(e.atMs), format(e.untilMs)), fontSize = 16.sp)
    }
}

@Composable
private fun LogRow(e: SharingEntry, format: (Long) -> String) {
    val why = when (e.why) {
        "checkin" -> stringResource(R.string.sharing_why_checkin)
        "always" -> stringResource(R.string.sharing_why_always)
        else -> stringResource(R.string.sharing_why_find)
    }
    val whenText = if (e.firstMs == e.lastMs) format(e.lastMs) else stringResource(R.string.sharing_range, format(e.firstMs), format(e.lastMs))
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(why, fontSize = 16.sp)
        Text(whenText, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * For Plainphone's home screens: a quiet "Your location is shared until 14:05" whenever the parent
 * chose "always", and otherwise a small "What can my parents see?". Both open [SharingActivity].
 */
@Composable
fun LocationSharingLine(
    modifier: Modifier = Modifier,
    shared: Boolean = SafetyStore(LocalContext.current).sharingAlways,
    untilText: String? = SafetyStore(LocalContext.current).alwaysUntilMs?.let { Safety.dateTime(LocalContext.current, it) },
) {
    val context = LocalContext.current
    val open = { context.startActivity(SharingActivity.intent(context)) }
    if (shared) {
        LocationSharingBadge(modifier, shared = true, untilText = untilText, onClick = open)
    } else {
        Text(
            stringResource(R.string.sharing_open),
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = modifier.clickable(onClick = open).padding(vertical = 8.dp),
        )
    }
}

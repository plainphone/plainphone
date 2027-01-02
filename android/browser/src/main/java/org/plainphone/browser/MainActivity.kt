// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.plainphone.shared.fit
import org.plainphone.shared.Fit

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BrowserTheme { Screen(refresh) } }
    }

    override fun onResume() {
        super.onResume()
        refresh++
    }
}

@Composable
fun Screen(refresh: Int = 0) {
    val context = LocalContext.current
    val choices = remember { Choices(context) }
    var consent by remember { mutableStateOf(choices.consent) }
    val solo = remember(refresh) { Solo.read(context) }
    var own by remember(refresh) { mutableStateOf(choices.own) }
    fun answer(value: Boolean?) {
        choices.consent = value
        consent = value
        if (value != true) SiteService.running?.disableSelf()
    }
    if (consent == null) return Consent(::answer)
    Home(solo, own, consent == true, SiteService.running != null, {
        own = it
        choices.own = it
    }, { answer(null) }, { SiteService.running?.disableSelf() }) {
        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }.onFailure {
            Toast.makeText(context, R.string.unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}

/** Its own screen, before anything is read. Leaving it is not an answer. */
@Composable
fun Consent(answer: (Boolean) -> Unit) = Page {
    Title(stringResource(R.string.consent_title))
    ConsentText()
    Primary(stringResource(R.string.consent_yes)) { answer(true) }
    Secondary(stringResource(R.string.consent_no)) { answer(false) }
}

@Composable
private fun ConsentText() {
    Text(stringResource(R.string.consent_what))
    Text(stringResource(R.string.consent_why))
    Text(stringResource(R.string.consent_not))
}

@Composable
fun Home(
    solo: Solo?, own: Set<String>, consent: Boolean, running: Boolean, save: (Set<String>) -> Unit,
    ask: () -> Unit, off: () -> Unit, settings: () -> Unit,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    var guide by rememberSaveable { mutableStateOf(false) }
    BackHandler(guide) { guide = false }
    if (running) guide = false
    var reading by rememberSaveable { mutableStateOf(false) }
    BackHandler(reading) { reading = false }
    if (reading) return Page {
        Title(stringResource(R.string.read_consent))
        ConsentText()
        Secondary(stringResource(R.string.back)) { reading = false }
    }
    if (guide) return Page {
        Title(stringResource(R.string.turn_on))
        Text(stringResource(R.string.guide))
        Text(stringResource(R.string.bank))
        Primary(stringResource(R.string.open_settings), click = settings)
        Secondary(stringResource(R.string.back)) { guide = false }
    }
    Page {
        Text(stringResource(R.string.app_name), color = quiet, style = MaterialTheme.typography.labelLarge)
        Title(stringResource(if (running && consent && solo != null) R.string.on else R.string.off))
        Text(stringResource(when {
            !consent -> R.string.no_consent
            solo == null -> R.string.no_solo
            !running -> R.string.off_info
            !solo.on -> R.string.solo_off
            else -> R.string.on_info
        }), color = quiet)
        when {
            running -> {
                Primary(stringResource(R.string.turn_off), click = off)
                Text(stringResource(R.string.bank), color = quiet)
            }
            !consent -> Primary(stringResource(R.string.ask_again), click = ask)
            else -> Primary(stringResource(R.string.turn_on)) { guide = true }
        }
        HorizontalDivider()
        Sites(solo, own, save)
        HorizontalDivider()
        Section(stringResource(R.string.limits))
        Text(stringResource(R.string.limits_info))
        if (consent) TextButton({ reading = true }) { Text(stringResource(R.string.read_consent)) }
        Text(BuildConfig.VERSION_NAME, color = quiet)
    }
}

@Composable
private fun Sites(solo: Solo?, own: Set<String>, save: (Set<String>) -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    var typed by rememberSaveable { mutableStateOf("") }
    val picked = solo?.picked.orEmpty()
    fun fromSolo(site: Site) = site.apps.any { it in picked }

    @Composable fun Row(site: Site) {
        val locked = fromSolo(site)
        val on = locked || site.domains.any { it in own }
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(on, !locked, Role.Checkbox) {
            save(if (it) own + site.domains.first() else own - site.domains.toSet())
        }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(site.name)
                Text(if (locked) stringResource(R.string.from_solo) else site.domains.first(), color = quiet,
                    style = MaterialTheme.typography.bodyMedium)
            }
            Checkbox(on, null, enabled = !locked)
        }
    }

    Section(stringResource(R.string.sites))
    val address = typedSite(typed)
    val never = host(typed)?.let(Sites::neverPause) == true
    val covered = address?.let { a -> Sites.known.find { it.covers(a) } }
    fun add() {
        val new = covered?.domains?.first() ?: address ?: return
        if (covered == null || !fromSolo(covered)) save(own + new)
        typed = ""
    }
    OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(R.string.search)) },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (address != null) add() else defaultKeyboardAction(ImeAction.Done) }))
    if (typed.isNotBlank()) {
        val hits = Sites.known.mapNotNull { site ->
            (listOf(site.name) + site.domains).mapNotNull { fit(typed, it) }.minOrNull()?.let { site to it }
        }
        val found = (hits.filter { it.second != Fit.TYPO }.ifEmpty { hits }.map { it.first } + listOfNotNull(covered)).distinct()
            .sortedByDescending { it.social }
        found.forEach { key(it.name) { Row(it) } }
        if (address != null && covered == null && address !in own) {
            Secondary(stringResource(R.string.add_site, address), ::add)
        } else if (never || found.isEmpty()) {
            Text(stringResource(if (never) R.string.never else if (address in own) R.string.already else R.string.type_address),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = quiet)
        }
        return
    }
    val others = Sites.paused(emptySet(), own).filter { it !in Sites.known }
    (Sites.known.filter { it.social || fromSolo(it) || it.domains.any { d -> d in own } }).forEach { key(it.name) { Row(it) } }
    others.forEach { key(it.name) { Row(it) } }
}

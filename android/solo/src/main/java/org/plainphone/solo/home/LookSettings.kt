// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import org.plainphone.solo.R
import org.plainphone.solo.rules.Store
import org.plainphone.solo.ui.*

@Composable
fun LookSettings(apps: List<App>) {
    val context = LocalContext.current
    val store = remember { LookStore(context) }
    var look by remember { mutableStateOf(store.read()) }
    DisposableEffect(store) {
        val stop = store.observe { look = it }
        onDispose(stop)
    }
    Link(stringResource(R.string.old_home)) {
        val rules = Store(context)
        val off = rules.read().copy(home = false)
        rules.save(off)
        context.syncHome(off)
    }
    LookChoices(look, apps) { store.save(it(store.read())) }
    val widgets = remember { Widgets(context) }
    var on by remember(look.widgets) { mutableStateOf(!HomeGuard.widgetsOff(context)) }
    WidgetSettings(look, widgets, on, { store.save(it(store.read())) }, {
        HomeGuard.allowWidgets(context)
        on = true
    }) { context.tryStart(Intent(context, WidgetActivity::class.java)) }
}

@Composable
fun <T> Chips(title: Int, options: List<Pair<T, Int>>, selected: T, pick: (T) -> Unit) {
    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        options.forEach { (value, label) -> FilterChip(value == selected, { pick(value) }, { Text(stringResource(label)) }) }
    }
}

@Composable
fun LookChoices(look: Look, apps: List<App>, change: ((Look) -> Look) -> Unit) {
    Text(stringResource(R.string.swipe_info))
    Chips(R.string.look, listOf(Shade.SYSTEM to R.string.shade_system, Shade.LIGHT to R.string.shade_light,
        Shade.DARK to R.string.shade_dark), look.shade) { v -> change { it.copy(shade = v) } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((value, label) in listOf(Palette.GRAPHITE to R.string.palette_graphite, Palette.SAGE to R.string.palette_sage,
            Palette.SAND to R.string.palette_sand)) {
            FilterChip(value == look.palette, { change { it.copy(palette = value) } }, { Text(stringResource(label)) })
        }
    }
    Chips(R.string.text_size, Look.scales.zip(listOf(R.string.scale_normal, R.string.scale_large, R.string.scale_largest)),
        look.scale) { v -> change { it.copy(scale = v) } }
    val gestures = listOf(Gesture.NONE to R.string.nothing, Gesture.PHONE to R.string.phone,
        Gesture.MESSAGES to R.string.messages, Gesture.CAMERA to R.string.camera, Gesture.TIME to R.string.time)
    Chips(R.string.swipe_left, gestures, look.left) { v -> change { it.copy(left = v) } }
    Chips(R.string.swipe_right, gestures, look.right) { v -> change { it.copy(right = v) } }
    Chips(R.string.hand, listOf(Hand.BOTH to R.string.hand_both, Hand.LEFT to R.string.hand_left,
        Hand.RIGHT to R.string.hand_right), look.hand) { v -> change { it.copy(hand = v) } }
    Toggle(stringResource(R.string.show_search), look.search) { on -> change { it.copy(search = on) } }
    Toggle(stringResource(R.string.show_remember), look.remember) { on -> change { it.copy(remember = on) } }
    if (look.hidden.isNotEmpty()) {
        Text(stringResource(R.string.hidden_apps), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
        look.hidden.forEach { id ->
            val name = look.names[id] ?: apps.find { it.id == id || it.pkg == id.substringBefore('@').substringBefore('/') }?.name ?: id
            Link(stringResource(R.string.show_again, name)) { change { it.hide(id, false) } }
        }
    }
}

/** What the pause suggests. There is always one empty field until all are used. */
@Composable
fun InsteadSettings() {
    val context = LocalContext.current
    val store = remember { LookStore(context) }
    var lines by remember { mutableStateOf(store.read().instead) }
    Text(stringResource(R.string.instead_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
    Text(stringResource(R.string.instead_info), color = MaterialTheme.colorScheme.onSurfaceVariant)
    val shown = if (lines.size < Look.SUGGESTIONS) lines + "" else lines
    shown.forEachIndexed { i, line ->
        OutlinedTextField(line, { text ->
            lines = shown.toMutableList().apply { set(i, line.typed(text, Look.SUGGESTION)) }.dropLastWhile { it.isEmpty() }
            store.save(store.read().suggest(lines))
        }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.suggestion, i + 1)) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done))
    }
}

@Composable
fun WidgetSettings(look: Look, widgets: FrontWidgets, on: Boolean, change: ((Look) -> Look) -> Unit, retry: () -> Unit,
                   add: () -> Unit) {
    Text(stringResource(R.string.widgets), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    if (!on && look.widgets.isNotEmpty()) {
        Text(stringResource(R.string.widgets_off))
        Link(stringResource(R.string.try_again), retry)
    }
    look.widgets.forEach { key(it.id) {
        Text(widgets.title(it), Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
        WidgetChoices(it, look, change, widgets::remove)
    } }
    if (look.widgets.size < HomeWidget.MAX) Link(stringResource(R.string.add_widget), add)
    else Text(stringResource(R.string.widgets_full), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

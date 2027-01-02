// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.provider.Settings
import android.content.Intent
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onSizeChanged
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.plainphone.shared.Fit
import org.plainphone.shared.fit
import org.plainphone.solo.R
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.limitLeft
import org.plainphone.solo.rules.usedForCalls
import org.plainphone.solo.watch.usageAccess
import org.plainphone.solo.ui.*

const val FRONT_MAX = 8
private const val APPS = "apps"
private const val APP = "app:"
private const val EDIT = "edit:"
internal var process = UUID.randomUUID().toString()
private const val WIDGET = "widget:"
private const val NOTE = "note"

class HomeActions(
    val launch: (App) -> Unit = {},
    val info: (App) -> Unit = {},
    val rules: ((Rules) -> Rules) -> Unit = {},
    val look: ((Look) -> Look) -> Unit = {},
    val gesture: (Gesture) -> Unit = {},
    val shade: () -> Unit = {},
    val settings: () -> Unit = {},
)

/** The whole home screen: the front, all apps, a folder, or the choices for one app. */
@Composable
fun Launcher(
    apps: List<App>, rules: Rules, look: Look, now: LocalDateTime, summary: String?,
    actions: HomeActions, homePress: Int = 0, start: List<String> = emptyList(),
    used: Map<String, Long> = emptyMap(), loaded: Boolean = true,
    widgets: FrontWidgets? = null, widgetsOn: Boolean = true,
) {
    val query = rememberSaveable(homePress) { mutableStateOf("") }
    val listQuery = rememberSaveable(homePress) { mutableStateOf("") }
    var places by rememberSaveable(homePress) { mutableStateOf(if (homePress == 0) start else emptyList()) }
    var seenIn by rememberSaveable { mutableStateOf(process) }
    if (seenIn != process) {
        places = emptyList()
        query.value = ""
        listQuery.value = ""
        seenIn = process
    }
    fun go(place: String) { places = places + place }
    fun back() {
        if (places.lastOrNull() == APPS) listQuery.value = ""
        places = places.dropLast(1)
    }
    BackHandler { if (query.value.isNotEmpty() && places.isEmpty()) query.value = "" else back() }
    val seen = remember(apps, look.hidden) { apps.filter { it.id !in look.hidden } }
    val place = places.lastOrNull()
    val app = place?.takeIf { it.startsWith(APP) }?.removePrefix(APP)?.let { id -> apps.find { it.id == id } }
    val folder = place?.takeIf { it.startsWith(Folder.PREFIX) || it.startsWith(EDIT) }
        ?.substringAfter(':')?.let { id -> (look.folders + look.errandsFolder()).find { it.id == id } }
    fun left(app: App) = if (app.profile == null) limitLeft(rules.copy(errands = look.free), used, app.pkg) else null
    val widget = place?.takeIf { it.startsWith(WIDGET) }?.removePrefix(WIDGET)?.let { id -> look.widgets.find { "${it.id}" == id } }
    when {
        place == APPS -> AllApps(seen, listQuery, actions.launch, { go(APP + it.id) }, actions.settings, ::back)
        place == NOTE -> Page {
            PageTitle(stringResource(R.string.remember), ::back)
            NoteField(look.note, { text -> actions.look { it.write(text) } }, ::back)
        }
        app != null -> Page {
            PageTitle(app.name, ::back)
            AppChoices(app, apps, rules, look, actions)
        }
        folder != null && place.startsWith(EDIT) -> Page {
            PageTitle(folder.name, ::back)
            FolderChoices(folder, apps, rules, look, actions) { places = places.filterNot { it.endsWith(folder.id) } }
        }
        folder != null -> Page {
            PageTitle(folder.name, ::back)
            if (folder.id == Folder.ERRANDS) ErrandsInfo()
            val inside = folder.apps.mapNotNull { id -> seen.find { it.id == id } }
            if (inside.isEmpty()) Text(stringResource(R.string.folder_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            inside.forEach { key(it.id) { AppRow(it, { actions.launch(it) }, { go(APP + it.id) }, left = left(it)) } }
            Link(stringResource(R.string.change_folder)) { go(EDIT + folder.id) }
        }
        widget != null && widgets != null -> Page {
            PageTitle(widgets.title(widget), ::back)
            WidgetChoices(widget, look, actions.look, widgets::remove)
        }
        else -> Box(Modifier.fillMaxSize().dragHidesKeyboard().swipes(
            up = { if (query.value.isBlank()) go(APPS) }, down = { if (query.value.isBlank()) actions.shade() },
            left = { actions.gesture(look.left) }, right = { actions.gesture(look.right) },
        ).pointerInput(Unit) { detectTapGestures(onLongPress = { actions.settings() }) }) {
            HomeScreen(seen, rules.favourites, now, summary, actions.launch, { go(APP + it.id) }, homePress, look,
                { go(it.key) }, { go(APPS) }, actions.gesture, ::left, loaded, query,
                { go(NOTE) }, { actions.look { it.write("") } }) {
                if (widgets != null) look.widgets.forEach { key(it.id) {
                    FrontWidget(it, widgets, widgetsOn, look.dark()) { go(WIDGET + it.id) }
                } }
            }
        }
    }
}

/** Drags the page itself has no use for. A list that can still scroll keeps its own drag. */
private fun Modifier.swipes(up: () -> Unit, down: () -> Unit, left: () -> Unit, right: () -> Unit): Modifier = composed {
    val far = with(LocalDensity.current) { 56.dp.toPx() }
    val currentUp by rememberUpdatedState(up)
    val currentDown by rememberUpdatedState(down)
    val currentLeft by rememberUpdatedState(left)
    val currentRight by rememberUpdatedState(right)
    val leftover = remember(far) {
        object : NestedScrollConnection {
            var sum = 0f
            var scrolled = false
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // A drag that moved a list belongs to the list, also past its end.
                if (consumed.y != 0f) scrolled = true
                sum += available.y
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                val total = if (scrolled) 0f else sum
                sum = 0f
                scrolled = false
                if (total < -far) currentUp() else if (total > far) currentDown()
                return Velocity.Zero
            }
        }
    }
    nestedScroll(leftover).pointerInput(far) {
        var sum = 0f
        detectHorizontalDragGestures({ sum = 0f }, {
            if (sum < -far) currentLeft() else if (sum > far) currentRight()
        }) { change, by ->
            change.consume()
            sum += by
        }
    }
}

@Composable
fun AppRow(app: App, open: () -> Unit, edit: () -> Unit, icon: Boolean = false, left: Int? = null) =
    HomeRow(app.name, open, edit, left?.let {
        if (it == 0) stringResource(R.string.time_used) else pluralStringResource(R.plurals.minutes_left, it, it)
    }, quiet = left == 0) {
        if (icon) AppIcon(app.pkg, if (LocalHand.current == Hand.RIGHT) PaddingValues(start = 12.dp) else PaddingValues(end = 12.dp))
    }

/** Places a row from the other edge. The order for screen readers follows the code and stays the same. */
private object Flipped : Arrangement.Horizontal {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray) {
        var x = totalSize
        sizes.forEachIndexed { i, size ->
            x -= size
            outPositions[i] = x
        }
    }
}

private fun flip(on: Boolean) = if (on) Flipped else Arrangement.Start
private fun align(right: Boolean) = if (right) TextAlign.Right else TextAlign.Start

@Composable
fun HomeRow(name: String, open: () -> Unit, edit: () -> Unit, note: String? = null, quiet: Boolean = false,
            before: @Composable () -> Unit = {}) {
    val right = LocalHand.current == Hand.RIGHT
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).combinedClickable(
        role = Role.Button, onLongClickLabel = stringResource(R.string.options), onClick = open, onLongClick = edit,
    ), flip(right), Alignment.CenterVertically) {
        before()
        Text(name, Modifier.weight(1f), textAlign = align(right), maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
            color = if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.ui.graphics.Color.Unspecified)
        note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** The line to remember. Ticking it off removes it. */
@Composable
fun NoteRow(note: String, write: () -> Unit, done: () -> Unit) {
    if (note.isBlank()) return HomeRow(stringResource(R.string.remember), write, write, quiet = true)
    val right = LocalHand.current == Hand.RIGHT
    // Two targets on one line are read from the left, so their order is set here.
    Row(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }, flip(right), Alignment.CenterVertically) {
        val label = stringResource(R.string.tick_off)
        Checkbox(false, { done() }, Modifier.semantics {
            contentDescription = label
            traversalIndex = -1f
        })
        Box(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = write),
            contentAlignment = Alignment.CenterStart) {
            Text(note, Modifier.fillMaxWidth(), textAlign = align(right))
        }
    }
}

@Composable
private fun NoteField(note: String, write: (String) -> Unit, close: () -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue(note, TextRange(note.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(text, {
        val next = text.text.typed(it.text, Look.NOTE)
        // A refused change keeps the cursor where it was.
        if (next != text.text || it.text == next) text = it.copy(next)
        write(text.text)
    }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
        label = { Text(stringResource(R.string.one_line)) },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { close() }))
}

private fun App.letter() = name.trim().firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'

@Composable
private fun AllApps(apps: List<App>, query: MutableState<String>, launch: (App) -> Unit, edit: (App) -> Unit,
                    settings: () -> Unit, back: () -> Unit) {
    var search by query
    var listed by rememberSaveable { mutableStateOf(search) }
    val focus = LocalFocusManager.current
    val locale = LocalConfiguration.current.locales[0]
    val sorted = remember(apps, locale) {
        val order = java.text.Collator.getInstance(locale)
        apps.sortedWith { a, b -> (a.letter() != '#').compareTo(b.letter() != '#').takeIf { it != 0 } ?: order.compare(a.name, b.name) }
    }
    val shown = remember(sorted, search) { if (search.isBlank()) sorted else sorted.search(search) }
    val list = rememberLazyListState()
    LaunchedEffect(search) {
        // A turn of the phone is not a new search, so the list stays where it was.
        if (search != listed) list.scrollToItem(0)
        listed = search
    }
    val hand = LocalHand.current
    val left = hand == Hand.LEFT
    // On its side the keyboard leaves room for two lines, so the search shares the first one with the buttons.
    // This is measured without the keyboard, so nothing moves when it comes or goes.
    val low = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
    val title = stringResource(R.string.all_apps)
    val field = @Composable {
        SearchField(search, { search = it }) {
            if (search.isNotBlank()) shown.singleOrNull()?.takeIf { fit(search, it.name) != Fit.TYPO }?.let(launch)
        }
    }
    Column(Modifier.fillMaxSize().semantics { paneTitle = title }.dragHidesKeyboard().padding(start = if (left) 10.dp else 22.dp,
        end = if (left) 22.dp else 10.dp, top = if (low) 0.dp else 8.dp, bottom = if (low) 0.dp else 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (low) BackButton(back)
            Box(Modifier.weight(1f)) { if (low) field() else PageTitle(title, back) }
            TextButton(settings) { Text(stringResource(R.string.adjust)) }
        }
        Row(Modifier.weight(1f), flip(left)) {
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), list) {
                if (shown.isEmpty() && search.isNotBlank()) item { NoMatch() }
                itemsIndexed(shown, { _, app -> app.id }) { index, app ->
                    val letter = app.letter()
                    if (search.isBlank() && (index == 0 || shown[index - 1].letter() != letter)) {
                        Text(letter.toString(), Modifier.fillMaxWidth().padding(top = 14.dp).semantics { heading() },
                            textAlign = align(hand == Hand.RIGHT),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AppRow(app, { launch(app) }, { edit(app) }, icon = search.isNotBlank())
                }
            }
            if (search.isBlank()) Letters(sorted) { index ->
                focus.clearFocus()
                list.scrollToItem(index)
            }
        }
        if (!low) Box(Modifier.padding(start = if (left) 12.dp else 0.dp, end = if (left) 0.dp else 12.dp, top = 8.dp)) { field() }
    }
}

/** The alphabet along the edge, for one thumb. Screen readers use the headings in the list instead. */
@Composable
private fun Letters(apps: List<App>, jump: suspend (Int) -> Unit) {
    val letters = remember(apps) { apps.map { it.letter() }.distinct() }
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(apps)
    fun at(y: Float, height: Int) {
        val letter = letters.getOrNull((y / height * letters.size).toInt().coerceIn(0, maxOf(0, letters.lastIndex))) ?: return
        scope.launch { jump(current.indexOfFirst { it.letter() == letter }.coerceAtLeast(0)) }
    }
    var height by remember { mutableIntStateOf(0) }
    // With the keyboard up or the phone on its side there is not room for every letter. All of them can still be reached.
    val step = with(LocalDensity.current) {
        val room = (height / 18.sp.toPx()).toInt().coerceAtLeast(1)
        if (height == 0) 1 else (letters.size + room - 1) / room
    }
    Column(Modifier.width(36.dp).fillMaxHeight().onSizeChanged { height = it.height }.clearAndSetSemantics { }
        .pointerInput(letters) { detectTapGestures { at(it.y, size.height) } }
        .pointerInput(letters) { detectVerticalDragGestures { change, _ -> at(change.position.y, size.height) } },
        verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
        letters.filterIndexed { i, _ -> i % step == 0 }.forEach {
            Text(it.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

fun <T> List<T>.move(item: T, by: Int): List<T> {
    val from = indexOf(item)
    val to = from + by
    if (from < 0 || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** Favourites that can be shown now. One that is gone keeps its place until someone else needs it. */
private fun Rules.shown(apps: List<App>, look: Look): List<String> {
    val known = apps.mapTo(HashSet()) { it.id } + look.folders.map { it.key }
    return favourites.filter { it in known }
}

private fun Rules.add(id: String, shown: List<String>): Rules {
    if (id in favourites || shown.size >= FRONT_MAX) return this
    val gone = favourites - shown.toSet()
    return copy(favourites = favourites - gone.take(maxOf(0, favourites.size + 1 - FRONT_MAX)).toSet() + id)
}

private fun Rules.move(id: String, by: Int, shown: List<String>): Rules {
    val next = shown.getOrNull(shown.indexOf(id) + by) ?: return this
    val to = favourites.indexOf(next)
    return copy(favourites = (favourites - id).toMutableList().apply { add(to, id) })
}

@Composable
private fun OnFront(id: String, apps: List<App>, rules: Rules, look: Look, actions: HomeActions) {
    val shown = rules.shown(apps, look)
    val on = id in rules.favourites
    Toggle(stringResource(R.string.on_front), on, enabled = on || shown.size < FRONT_MAX) {
        actions.rules { r -> if (it) r.add(id, r.shown(apps, look)) else r.copy(favourites = r.favourites - id) }
    }
    if (!on && shown.size >= FRONT_MAX) {
        Text(stringResource(R.string.front_full), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (on && shown.size > 1) MoveButtons(shown.indexOf(id), shown.lastIndex) { by ->
        actions.rules { it.move(id, by, it.shown(apps, look)) }
    }
}

@Composable
fun MoveButtons(at: Int, last: Int, move: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (by in listOf(-1, 1)) OutlinedButton({ move(by) }, enabled = at + by in 0..last) {
            Text(stringResource(if (by < 0) R.string.move_up else R.string.move_down))
        }
    }
}

/** A pause or a limit chosen here does nothing until the phone allows it, so the question comes right under it. */
@Composable
private fun NeedsAccess() {
    val context = LocalContext.current
    var usage by remember { mutableStateOf(true) }
    var display by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        usage = context.usageAccess()
        display = Settings.canDrawOverlays(context)
        onPauseOrDispose { }
    }
    if (!usage || !display) Link(stringResource(if (!usage) R.string.need_usage else R.string.need_display)) {
        context.tryStart(Intent(context, MainActivity::class.java).putExtra("access", true))
    }
}

@Composable
private fun AppChoices(app: App, apps: List<App>, rules: Rules, look: Look, actions: HomeActions) {
    var name by remember(app.id) { mutableStateOf(look.names[app.id].orEmpty()) }
    OutlinedTextField(name, { text ->
        name = text
        actions.look { it.rename(app.id, text) }
    }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.rename)) },
        placeholder = { Text(app.original ?: app.name) })
    OnFront(app.id, apps, rules, look, actions)
    Toggle(stringResource(R.string.hide), app.id in look.hidden) { on ->
        actions.look { it.hide(app.id, on) }
        if (on) actions.rules { it.copy(favourites = it.favourites - app.id) }
    }
    val context = LocalContext.current
    val calls by produceState(app.calls, app.id) {
        value = withContext(Dispatchers.IO) { app.profile == null && context.usedForCalls(app.pkg) }
    }
    if (calls && !app.essential) {
        Text(stringResource(R.string.call_warning), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val free = app.profile == null && app.pkg in look.free
    if (free) ErrandsInfo()
    if (app.profile == null && !app.essential && !free) Toggle(stringResource(R.string.pause_first), app.pkg in rules.picked) { on ->
        actions.rules { it.copy(picked = if (on) it.picked + app.pkg else it.picked - app.pkg) }
    }
    if (app.profile == null && !app.essential && !free) {
        Text(stringResource(R.string.time_limits), Modifier.padding(top = 10.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge)
        LimitChips(rules.limits[app.pkg]) { n ->
            actions.rules { it.copy(limits = if (n == null) it.limits - app.pkg else it.limits + (app.pkg to n)) }
        }
        if (app.pkg in rules.picked || app.pkg in rules.limits) NeedsAccess()
    }
    Text(stringResource(R.string.folders), Modifier.padding(top = 10.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge)
    (look.folders + look.errandsFolder()).forEach { folder ->
        Toggle(folder.name, app.id in folder.apps) { on -> actions.look { it.hold(folder.id, app.id, on) } }
    }
    var new by remember(app.id) { mutableStateOf("") }
    OutlinedTextField(new, { new = it }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(R.string.new_folder)) })
    if (new.isNotBlank()) OutlinedButton({
        val folder = Folder(UUID.randomUUID().toString(), new.trim(), listOf(app.id))
        new = ""
        actions.look { it.put(folder) }
        actions.rules { it.add(folder.key, it.shown(apps, look)) }
    }) { Text(stringResource(R.string.create_folder)) }
    Link(stringResource(R.string.app_info)) { actions.info(app) }
}

@Composable
private fun FolderChoices(folder: Folder, apps: List<App>, rules: Rules, look: Look, actions: HomeActions, gone: () -> Unit) {
    val change = { app: String, on: Boolean -> actions.look { it.hold(folder.id, app, on) } }
    if (folder.id == Folder.ERRANDS) {
        ErrandsInfo()
        AppToggles(apps, folder.apps, change)
        return
    }
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    OutlinedTextField(name, { text ->
        name = text
        if (text.isNotBlank()) actions.look { l ->
            l.folders.find { it.id == folder.id }?.let { l.put(it.copy(name = text.trim())) } ?: l
        }
    }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.folder_name)) })
    OnFront(folder.key, apps, rules, look, actions)
    Link(stringResource(R.string.delete_folder)) {
        actions.rules { it.copy(favourites = it.favourites - folder.key) }
        actions.look { l -> l.copy(folders = l.folders.filterNot { it.id == folder.id }) }
        gone()
    }
    AppToggles(apps, folder.apps, change)
}

/** All apps, with those already inside first. They stay in place while the page is open. */
@Composable
private fun AppToggles(apps: List<App>, inside: List<String>, change: (String, Boolean) -> Unit) {
    var search by remember { mutableStateOf("") }
    SearchField(search, { search = it })
    val shown = remember(apps, search) {
        if (search.isNotBlank()) apps.search(search)
        else apps.sortedBy { it.id !in inside }
    }
    shown.forEach { app -> key(app.id) { Toggle(app.name, app.id in inside) { on -> change(app.id, on) } } }
}

@Composable
fun Look.errandsFolder() = Folder(Folder.ERRANDS, stringResource(R.string.errands), errands)

@Composable
private fun ErrandsInfo() =
    Text(stringResource(R.string.errands_info), color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The same group from the settings. Its apps are free from pauses without the calm home screen too. */
@Composable
fun ErrandsSettings(apps: List<App>, changed: () -> Unit) {
    val context = LocalContext.current
    val store = remember { LookStore(context) }
    var look by remember { mutableStateOf(store.read()) }
    ErrandsInfo()
    AppToggles(apps, look.errands) { app, on ->
        look = store.read().hold(Folder.ERRANDS, app, on)
        store.save(look)
        changed()
    }
}

@Composable
fun folderNote(folder: Folder, apps: List<App>): String {
    val count = folder.apps.count { id -> apps.any { it.id == id } }
    return pluralStringResource(R.plurals.app_count, count, count)
}

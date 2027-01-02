// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.Intent.*
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Telephony
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import kotlinx.coroutines.delay
import org.plainphone.shared.Fit
import org.plainphone.shared.fit
import org.plainphone.solo.R
import org.plainphone.solo.rules.*
import org.plainphone.solo.time.currentReport
import org.plainphone.solo.watch.syncSolo
import org.plainphone.solo.ui.*

/** How long the home screen must stay up before the start counts as a good one. */
private const val SETTLED = 10_000L

class HomeActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)
    private var homePress by mutableIntStateOf(0)
    private var started = false
    private var widgetsOn by mutableStateOf(true)
    private val widgets by lazy { Widgets(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!HomeGuard.starting(this)) {
            finish()
            return
        }
        started = true
        if (LookStore(this).read().widgets.isNotEmpty()) widgetsOn = HomeGuard.widgets(this)
        enableEdgeToEdge()
        setContent {
            val store = remember { Store(this) }
            val looks = remember { LookStore(this) }
            var rules by remember { mutableStateOf(store.read()) }
            var look by remember { mutableStateOf(looks.read()) }
            DisposableEffect(store) {
                val stopRules = store.observe {
                    rules = it
                    if (!it.enabled || !it.home) finish()
                }
                val stopLook = looks.observe { look = it }
                onDispose {
                    stopRules()
                    stopLook()
                }
            }
            HomeTheme(look) {
                val apps = homeApps(refresh, look.names)
                // The first pictures come before the apps are read, so they prove nothing.
                LaunchedEffect(apps != null) {
                    if (apps == null) return@LaunchedEffect
                    delay(SETTLED)
                    HomeGuard.settled(this@HomeActivity)
                    HomeGuard.clear(this@HomeActivity)
                }
                var now by remember { mutableStateOf(LocalDateTime.now()) }
                LaunchedEffect(Unit) {
                    // Only while the home screen shows, so it costs nothing behind other apps.
                    repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (true) {
                            now = LocalDateTime.now()
                            delay((60L - now.second) * 1000)
                        }
                    }
                }
                val report = if (rules.showTime || rules.limits.isNotEmpty()) currentReport(refresh + now.minute) else null
                val summary = report?.takeIf { rules.showTime }?.days?.get(now.toLocalDate())?.let {
                    pluralStringResource(R.plurals.summary_today, it.unlocks, it.minutes, it.unlocks)
                }
                val actions = remember {
                    HomeActions(::launch, ::showInfo, { change ->
                        change(store.read()).let {
                            store.save(it)
                            syncSolo(it)
                        }
                    }, { change ->
                        val before = looks.read()
                        val after = change(before)
                        looks.save(after)
                        if (after.errands != before.errands) syncSolo()
                    },
                        ::act, ::openShade) {
                        startActivity(Intent(this, MainActivity::class.java).putExtra("choose", true))
                    }
                }
                Listening(widgetsOn && look.widgets.isNotEmpty())
                Launcher(apps.orEmpty(), rules, look, now, summary, actions, homePress, loaded = apps != null,
                    used = report?.apps.orEmpty(),
                    widgets = widgets, widgetsOn = widgetsOn)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePress++
    }

    override fun onResume() {
        super.onResume()
        val rules = Store(this).read()
        if (!rules.enabled || !rules.home) {
            // Otherwise Android would start this home screen again at once.
            syncHome(rules)
            finish()
        }
        refresh++
        widgetsOn = !HomeGuard.widgetsOff(this)
        widgets.tidy()
    }

    override fun onStop() {
        super.onStop()
        if (started) HomeGuard.settled(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        // A turn of the phone before the first picture is no failure.
        if (started && isChangingConfigurations) HomeGuard.settled(this)
    }

    /** Widgets only send their updates while the home screen shows. */
    @Composable
    private fun Listening(on: Boolean) = DisposableEffect(on) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) widgets.listen() else if (event == Lifecycle.Event.ON_STOP) widgets.rest()
        }
        if (on) lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (on) widgets.rest()
        }
    }

    @Composable
    private fun HomeTheme(look: Look, content: @Composable () -> Unit) {
        val dark = look.dark()
        val paper = look.palette.tokens(dark).paper.toArgb()
        LaunchedEffect(dark, paper) {
            val bar = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
            enableEdgeToEdge(bar, bar)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(paper))
        }
        LookTheme(look, content)
    }
}

@Composable
fun Look.dark() = when (shade) {
    Shade.SYSTEM -> isSystemInDarkTheme()
    Shade.LIGHT -> false
    Shade.DARK -> true
}

val LocalHand = staticCompositionLocalOf { Hand.BOTH }

@Composable
fun LookTheme(look: Look, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scaled = remember(density, look.scale) {
        androidx.compose.ui.unit.Density(density.density, density.fontScale * look.scale / 100f)
    }
    CompositionLocalProvider(LocalDensity provides scaled, LocalHand provides look.hand) {
        SoloTheme(look.dark(), look.palette, content)
    }
}

private fun Context.start(intent: Intent) = tryStart(intent.addFlags(FLAG_ACTIVITY_NEW_TASK))

fun Context.act(gesture: Gesture) = when (gesture) {
    Gesture.NONE -> Unit
    Gesture.PHONE -> start(Intent(ACTION_DIAL))
    Gesture.CAMERA -> start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
    Gesture.TIME -> start(Intent(this, MainActivity::class.java).putExtra("time", true))
    Gesture.MESSAGES -> {
        val sms = Telephony.Sms.getDefaultSmsPackage(this)
        start(sms?.let { packageManager.getLaunchIntentForPackage(it) }
            ?: Intent(ACTION_SENDTO, "smsto:".toUri()).setPackage(sms))
    }
}

/** Android has no public call for this. If a phone refuses it, swiping from the top edge still works. */
@SuppressLint("WrongConstant", "PrivateApi")
private fun Context.openShade() {
    runCatching {
        val bar = getSystemService("statusbar")
        bar?.javaClass?.getMethod("expandNotificationsPanel")?.invoke(bar)
    }
}

/** The clock and the date open the phone's own apps. Nothing happens when there is none. */
private fun Context.quietly(intent: Intent) {
    try {
        startActivity(intent.addFlags(FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}

/** Digits of one width, so the clock does not shift every minute. The separator keeps its own. */
private fun evenDigits(time: String) = buildAnnotatedString {
    time.forEach { c ->
        if (c.isDigit()) withStyle(SpanStyle(fontFeatureSettings = "tnum")) { append(c) } else append(c)
    }
}

@Composable
fun HomeScreen(
    apps: List<App>, favourites: List<String>, now: LocalDateTime, summary: String?,
    launch: (App) -> Unit, edit: (App) -> Unit, homePress: Int = 0, look: Look = Look(),
    openFolder: (Folder) -> Unit = {}, allApps: () -> Unit = {}, gesture: ((Gesture) -> Unit)? = null,
    left: (App) -> Int? = { null }, loaded: Boolean = true,
    query: MutableState<String> = remember(homePress) { mutableStateOf("") },
    write: () -> Unit = {}, done: () -> Unit = {},
    widgets: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    var search by query
    val found = remember(apps, search) { apps.search(search) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val act = gesture ?: context::act
    fun open(app: App) {
        search = ""
        launch(app)
    }
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale) }
    val searching = search.isNotBlank()
    val window = LocalWindowInfo.current.containerSize.height
    // On a low window or with large text the results need the room more than the clock does. This is measured
    // without the keyboard, so nothing moves when it goes away.
    val low = with(LocalDensity.current) { window.toDp() / fontScale } < 700.dp
    SpreadPage(fill = searching, top = {
        if (searching && low) return@SpreadPage
        val instant = Date.from(now.atZone(ZoneId.systemDefault()).toInstant())
        Column {
            Text(evenDigits(DateFormat.getTimeFormat(context).format(instant)),
                Modifier.clickable { context.quietly(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 60.sp, lineHeight = 66.sp,
                    letterSpacing = (-1).sp))
            Text(now.format(date), Modifier.clickable {
                context.quietly(Intent(ACTION_VIEW, ContentUris.withAppendedId(
                    CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), instant.time)))
            })
            summary?.let { Text(it, Modifier.clickable { act(Gesture.TIME) }, color = quiet) }
        }
    }, middle = {
        if (search.isBlank() && look.remember) NoteRow(look.note, write, done)
        if (search.isBlank()) widgets()
        val chosen = if (!loaded) favourites else favourites.filter { id -> apps.any { it.id == id } || look.folders.any { it.key == id } }
        if (search.isBlank() && chosen.isEmpty()) {
            Link(stringResource(R.string.empty)) {
                context.start(Intent(context, MainActivity::class.java).putExtra("choose", true))
            }
        }
        val limit = with(LocalDensity.current) { (window * 0.5f).toDp() }
        Column(Modifier.fillMaxWidth().then(if (searching) Modifier.weight(1f) else Modifier.heightIn(max = limit)).verticalScroll(remember(search) { ScrollState(0) })) {
            if (search.isNotBlank()) {
                if (found.isEmpty() && apps.isNotEmpty()) NoMatch()
                found.forEach { app -> key(app.id) { AppRow(app, { open(app) }, { edit(app) }, icon = true) } }
            } else {
                chosen.forEach { id -> key(id) {
                    val folder = look.folders.find { it.key == id }
                    if (folder != null) HomeRow(folder.name, { openFolder(folder) }, { openFolder(folder) }, if (loaded) folderNote(folder, apps) else null)
                    else apps.find { it.id == id }?.let { app -> AppRow(app, { open(app) }, { edit(app) }, left = left(app)) }
                        ?: Spacer(Modifier.height(48.dp))
                } }
                if (look.errands.any { id -> !loaded || apps.any { it.id == id } }) {
                    val errands = look.errandsFolder()
                    HomeRow(errands.name, { openFolder(errands) }, { openFolder(errands) }, quiet = true)
                }
                HomeRow(stringResource(R.string.all_apps), allApps, allApps, quiet = true)
            }
        }
    }, bottom = {
        if (look.search) SearchField(search, { search = it }) {
            // Opening a guess from a misspelling needs a tap.
            if (search.isNotBlank()) found.singleOrNull()?.takeIf { fit(search, it.name) != Fit.TYPO }?.let { open(it) }
        }
        if (!searching || !low) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for ((button, label) in listOf(Gesture.PHONE to R.string.phone, Gesture.MESSAGES to R.string.messages,
                Gesture.CAMERA to R.string.camera)) {
                TextButton({ act(button) }) {
                    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    })
}

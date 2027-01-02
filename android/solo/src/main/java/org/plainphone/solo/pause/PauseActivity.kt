// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.pause

import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.plainphone.solo.R
import org.plainphone.solo.home.LookStore
import org.plainphone.solo.rules.*
import org.plainphone.solo.ui.*
import org.plainphone.solo.watch.*

fun Context.declinePause(pkg: String) {
    PauseService.closed(pkg)
    runCatching {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** A used limit counts at any hour and ends an ordinary opening and its quiet minute, but not the extra minutes. */
fun Store.pauses(rules: Rules, pkg: String, now: ZonedDateTime) =
    (rules.isPaused(pkg, now) && !isOpen(pkg) && !PauseService.justBack(pkg)) ||
        (PauseService.limitUsed(rules, pkg, now) && !isOpen(pkg, extra = true))

/** The extra minutes are always the same and need no reason. */
internal fun Rules.forPause(limit: Int?) = if (limit == null) this else copy(minutes = EXTRA, ask = false)

fun Context.canPause(pkg: String): Boolean = runCatching {
    val store = Store(this)
    awake() && access() && store.pauses(store.read(), pkg, ZonedDateTime.now()) && !PauseService.blocked(audioMode())
}.getOrDefault(false)

internal fun Context.openCount(count: Int) = if (count == 1) getString(R.string.first_time)
    else resources.getQuantityString(R.plurals.opens, count, count)

internal fun Context.opens(pkg: String): Int {
    val now = ZonedDateTime.now()
    val start = now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()
    val events = getSystemService(UsageStatsManager::class.java)?.queryEvents(
        start, now.toInstant().toEpochMilli(),
    ) ?: return 0
    var last: String? = null
    var count = 0
    val e = Event()
    while (events.getNextEvent(e)) {
        if (e.eventType == Event.ACTIVITY_RESUMED && e.className != PauseActivity::class.java.name &&
            e.packageName != last) {
            last = e.packageName
            if (last == pkg) count++
        }
    }
    return count
}

private var turn = 0

/** The next of the user's own suggestions, so two pauses in a row show different ones. */
internal fun Context.suggestion(): String? =
    LookStore(this).read().instead.takeIf { it.isNotEmpty() }?.let { it[turn++ % it.size] }

class WaitState : ViewModel() {
    var instead: String? = null
    var reason by mutableStateOf("")
    var started: Long? = null
}

class PauseActivity : ComponentActivity() {
    private val waitState by viewModels<WaitState>()
    companion object {
        var current: PauseActivity? = null
            private set
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
    }

    override fun onResume() {
        super.onResume()
        val pkg = intent.getStringExtra("target")
        if (pkg == null || pkg != PauseService.requested ||
            !PauseService.valid(intent.getLongExtra("token", -1)) || !canPause(pkg)) {
            finish()
            return
        }
        current = this
        val store = Store(this)
        val limit = PauseService.limit
        val rules = store.read().forPause(limit)
        val motion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        val title = PauseService.title
        // A turn of the phone keeps the suggestion.
        val instead = waitState.instead ?: suggestion().also { waitState.instead = it }
        val leave = { declinePause(pkg); finish() }
        setContent {
            BackHandler(onBack = leave)
            val count by produceState(0, pkg) {
                value = withContext(Dispatchers.IO) { runCatching { opens(pkg) }.getOrDefault(0) }
            }
            SoloTheme {
                Pause(title, rules, count, motion, leave, state = waitState, limit = limit, instead = instead) {
                    if (canPause(pkg)) store.open(pkg, rules.minutes, extra = limit != null)
                    finish()
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (current === this) {
            current = null
            if (!isChangingConfigurations) intent.getStringExtra("target")?.let { PauseService.closed(it) }
        }
        if (!isChangingConfigurations) finish()
    }
}

@Composable
fun Pause(name: String, rules: Rules, count: Int, motion: Boolean, leave: () -> Unit,
          state: WaitState = remember { WaitState() }, limit: Int? = null,
          instead: String? = null, open: () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(rules.seconds) {
        val start = state.started ?: withFrameMillis { it }.also { state.started = it }
        while (progress < 1f) {
            progress = withFrameMillis { ((it - start) / (rules.seconds * 1000f)).coerceIn(0f, 1f) }
        }
    }
    val seconds = kotlin.math.ceil((1 - progress) * rules.seconds).toInt()
    val waiting = stringResource(R.string.open_in, seconds)
    val ready = if (limit != null) stringResource(R.string.five_more)
        else pluralStringResource(R.plurals.open_for, rules.minutes, rules.minutes)
    SpreadPage(top = {}, middle = {
        if (limit != null) {
            Text(stringResource(R.string.limit_used, limit, name), Modifier.fillMaxWidth().semantics { heading() },
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        } else {
            Text(name, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.moment), Modifier.fillMaxWidth().semantics { heading() },
                textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineLarge)
        }
        Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp)
            .clearAndSetSemantics { contentDescription = if (seconds > 0) waiting else ready }, Alignment.Center) {
            if (motion) CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(124.dp))
            val ink = MaterialTheme.colorScheme.onSurface
            if (seconds == 0) Canvas(Modifier.size(38.dp)) {
                val low = Offset(size.width * .38f, size.height * .78f)
                drawLine(ink, Offset(size.width * .1f, center.y), low, 3.dp.toPx(), StrokeCap.Round)
                drawLine(ink, low, Offset(size.width * .9f, size.height * .22f), 3.dp.toPx(), StrokeCap.Round)
            } else Text(seconds.toString(), fontFamily = mono, style = MaterialTheme.typography.headlineLarge)
        }
        if (count > 0) Text(LocalContext.current.openCount(count),
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (instead != null) Text(stringResource(R.string.instead, instead), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        if (rules.ask) {
            OutlinedTextField(state.reason, { state.reason = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.why)) })
        }
    }, bottom = {
        OutlinedButton(open, Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .semantics { if (seconds == 0) liveRegion = LiveRegionMode.Polite },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            enabled = seconds == 0 && (!rules.ask || state.reason.isNotBlank())) {
            Text(if (seconds == 0) ready else waiting)
        }
        Primary(stringResource(R.string.not_now), click = leave)
    })
}

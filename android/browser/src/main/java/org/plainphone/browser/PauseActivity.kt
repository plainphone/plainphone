// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel

class WaitState : ViewModel() {
    var reason by mutableStateOf("")
    var started: Long? = null
}

/** A normal screen, not a layer on top of everything, so calls and notifications always come first. */
class PauseActivity : ComponentActivity() {
    data class Request(val site: String, val solo: Solo)

    companion object {
        var request: Request? = null
        var showing = false
            private set
    }

    private val state by viewModels<WaitState>()
    private var stopListening: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
    }

    override fun onResume() {
        super.onResume()
        val asked = request
        if (asked == null || callBlocks()) return finish()
        showing = true
        stopListening = onCallChange { if (callBlocks()) finish() }
        val motion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        val leave = {
            runCatching {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            finish()
        }
        fun open(millis: Long) {
            Openings.open(asked.site, millis)
            SiteService.running?.plan(millis)
            finish()
        }
        val switch = {
            Openings.switch(asked.site)
            SiteService.running?.plan(Openings.SWITCH_MS)
            finish()
        }.takeIf { Openings.canSwitch(asked.site) }
        setContent {
            BackHandler(onBack = leave)
            BrowserTheme {
                Pause(asked.site, asked.solo, motion, leave, switch, state) { open(asked.solo.minutes * 60_000L) }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        stopListening?.invoke()
        stopListening = null
        showing = false
        if (!isChangingConfigurations) {
            request = null
            finish()
        }
    }
}

@Composable
fun Pause(site: String, solo: Solo, motion: Boolean, leave: () -> Unit, switch: (() -> Unit)?,
          state: WaitState = remember { WaitState() }, open: () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(solo.seconds) {
        val start = state.started ?: withFrameMillis { it }.also { state.started = it }
        while (progress < 1f) {
            progress = withFrameMillis { ((it - start) / (solo.seconds * 1000f)).coerceIn(0f, 1f) }
        }
    }
    val seconds = kotlin.math.ceil((1 - progress) * solo.seconds).toInt()
    val waiting = stringResource(R.string.open_in, seconds)
    val ready = pluralStringResource(R.plurals.open_for, solo.minutes, solo.minutes)
    SpreadPage(top = {}, middle = {
        Text(site, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.moment), Modifier.fillMaxWidth().semantics { heading() },
            textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineLarge)
        Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp)
            .clearAndSetSemantics { contentDescription = if (seconds > 0) waiting else ready }, Alignment.Center) {
            if (motion) CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(124.dp),
                trackColor = MaterialTheme.colorScheme.outlineVariant)
            Text(if (seconds == 0) "✓" else seconds.toString(), style = MaterialTheme.typography.headlineLarge)
        }
        if (solo.ask) OutlinedTextField(state.reason, { state.reason = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.why)) })
    }, bottom = {
        OutlinedButton(open, Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .semantics { if (seconds == 0) liveRegion = LiveRegionMode.Polite },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            enabled = seconds == 0 && (!solo.ask || state.reason.isNotBlank())) {
            Text(if (seconds == 0) ready else waiting)
        }
        Primary(stringResource(R.string.not_now), click = leave)
        if (switch != null) TextButton(switch, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.switch_page)) }
    })
}

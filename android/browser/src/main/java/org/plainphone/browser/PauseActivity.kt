// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.content.Intent
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
        /** Time to pick another page or tab before the same site gets a pause again. */
        const val SWITCH_MS = 20_000L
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
        if (asked == null || inCall()) return finish()
        showing = true
        listenForCalls()
        val motion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        val leave = {
            runCatching {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            finish()
        }
        fun open(millis: Long) {
            Openings.open(asked.site, millis)
            finish()
        }
        setContent {
            BackHandler(onBack = leave)
            BrowserTheme {
                Pause(asked.site, asked.solo, motion, leave, { open(SWITCH_MS) }, state) { open(asked.solo.minutes * 60_000L) }
            }
        }
    }

    private fun listenForCalls() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val playback = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) { if (inCall()) finish() }
        }
        audio.registerAudioPlaybackCallback(playback, Handler(Looper.getMainLooper()))
        val mode = if (Build.VERSION.SDK_INT >= 31) AudioManager.OnModeChangedListener { if (inCall()) finish() }
            .also { audio.addOnModeChangedListener(mainExecutor, it) } else null
        stopListening = {
            audio.unregisterAudioPlaybackCallback(playback)
            if (Build.VERSION.SDK_INT >= 31 && mode != null) audio.removeOnModeChangedListener(mode)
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
fun Pause(site: String, solo: Solo, motion: Boolean, leave: () -> Unit, switch: () -> Unit,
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
        TextButton(switch, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.switch_page)) }
    })
}

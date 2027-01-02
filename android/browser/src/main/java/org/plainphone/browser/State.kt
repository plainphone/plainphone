// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.edit
import androidx.core.net.toUri

/** What Plainphone Solo says right now. Solo keeps the choices, and this app never changes them. */
data class Solo(val on: Boolean, val now: Boolean, val picked: Set<String>, val seconds: Int, val minutes: Int, val ask: Boolean,
                /** Milliseconds until the chosen times begin, or 0. */
                val next: Long = 0) {
    companion object {
        /** Null when Solo is missing, too old or does not recognise this app. */
        fun read(context: Context): Solo? = runCatching {
            val b = context.contentResolver.call("content://org.plainphone.solo.rules".toUri(), "now", null, null)!!
            Solo(b.getBoolean("on"), b.getBoolean("now"), b.getStringArray("picked").orEmpty().toSet(),
                b.getInt("seconds").coerceIn(1, 60), b.getInt("minutes").coerceIn(1, 60), b.getBoolean("ask"),
                b.getLong("next"))
        }.getOrNull()
    }
}

class Choices(context: Context) {
    private val prefs = context.getSharedPreferences("browser", Context.MODE_PRIVATE)

    /** Null until the user has answered. */
    var consent: Boolean?
        get() = if (prefs.contains("consent")) prefs.getBoolean("consent", false) else null
        set(value) = prefs.edit { if (value == null) remove("consent") else putBoolean("consent", value) }

    var own: Set<String>
        get() = prefs.getStringSet("own", null).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("own", value) }
}

/** Sites the user has opened for a while. Kept in memory only. */
object Openings {
    /** Time to pick another page or tab before the same site gets a pause again. */
    const val SWITCH_MS = 20_000L
    private const val SWITCH_AGAIN_MS = 10 * 60_000L
    private val until = mutableMapOf<String, Long>()
    private val switched = mutableMapOf<String, Long>()

    fun open(site: String, millis: Long, now: Long = SystemClock.elapsedRealtime()) { until[site] = now + millis }
    fun left(site: String, now: Long = SystemClock.elapsedRealtime()) = (until[site] ?: 0) - now

    /** Skipping the wait to go elsewhere is not a way to stay, so it is not offered again right away. */
    fun canSwitch(site: String, now: Long = SystemClock.elapsedRealtime()) =
        switched[site]?.let { now - it >= SWITCH_AGAIN_MS } ?: true

    fun switch(site: String, now: Long = SystemClock.elapsedRealtime()) {
        switched[site] = now
        open(site, SWITCH_MS, now)
    }
}

/** A call, or one that is ringing. When in doubt, no pause is shown. */
fun Context.inCall(): Boolean = runCatching {
    val audio = getSystemService(AudioManager::class.java)!!
    audio.mode != AudioManager.MODE_NORMAL || audio.activePlaybackConfigurations.any {
        it.audioAttributes.usage in listOf(AudioAttributes.USAGE_NOTIFICATION_RINGTONE,
            AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING)
    }
}.getOrDefault(true)

/** As in Solo: no pause during a call, nor for five seconds after it. */
object Calls {
    private const val QUIET_MS = 5000L
    private var active = false
    private var quietUntil = 0L

    fun blocked(calling: Boolean, now: Long = SystemClock.elapsedRealtime()): Boolean {
        if (active && !calling) quietUntil = now + QUIET_MS
        active = calling
        return calling || now < quietUntil
    }

    fun quietLeft(now: Long = SystemClock.elapsedRealtime()) = if (active) 0 else quietUntil - now
}

fun Context.callBlocks() = Calls.blocked(inCall())

/** Listens until the returned function is called. */
fun Context.onCallChange(changed: () -> Unit): () -> Unit {
    val audio = getSystemService(AudioManager::class.java) ?: return {}
    val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) = changed()
    }
    audio.registerAudioPlaybackCallback(playback, Handler(Looper.getMainLooper()))
    val mode = if (Build.VERSION.SDK_INT >= 31) AudioManager.OnModeChangedListener { changed() }
        .also { audio.addOnModeChangedListener(mainExecutor, it) } else null
    return {
        audio.unregisterAudioPlaybackCallback(playback)
        if (Build.VERSION.SDK_INT >= 31 && mode != null) audio.removeOnModeChangedListener(mode)
    }
}

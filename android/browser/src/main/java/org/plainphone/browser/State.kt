// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.content.edit
import androidx.core.net.toUri

/** What Plainphone Solo says right now. Solo keeps the choices, and this app never changes them. */
data class Solo(val on: Boolean, val now: Boolean, val picked: Set<String>, val seconds: Int, val minutes: Int, val ask: Boolean) {
    companion object {
        /** Null when Solo is missing, too old or does not recognise this app. */
        fun read(context: Context): Solo? = runCatching {
            val b = context.contentResolver.call("content://org.plainphone.solo.rules".toUri(), "now", null, null)!!
            Solo(b.getBoolean("on"), b.getBoolean("now"), b.getStringArray("picked").orEmpty().toSet(),
                b.getInt("seconds").coerceIn(1, 60), b.getInt("minutes").coerceIn(1, 60), b.getBoolean("ask"))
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
    private val until = mutableMapOf<String, Long>()

    fun open(site: String, millis: Long, now: Long = SystemClock.elapsedRealtime()) { until[site] = now + millis }
    fun isOpen(site: String, now: Long = SystemClock.elapsedRealtime()) = now < (until[site] ?: 0)
}

/** A call, or one that is ringing. When in doubt, no pause is shown. */
fun Context.inCall(): Boolean = runCatching {
    val audio = getSystemService(AudioManager::class.java)!!
    audio.mode != AudioManager.MODE_NORMAL || audio.activePlaybackConfigurations.any {
        it.audioAttributes.usage in listOf(AudioAttributes.USAGE_NOTIFICATION_RINGTONE,
            AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING)
    }
}.getOrDefault(true)

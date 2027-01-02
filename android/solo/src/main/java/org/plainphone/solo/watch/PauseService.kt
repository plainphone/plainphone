// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import android.app.Service
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.*
import android.content.pm.ServiceInfo
import android.os.*
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.time.ZonedDateTime
import java.util.concurrent.Executors
import android.app.NotificationManager
import org.plainphone.solo.pause.*
import org.plainphone.solo.rules.*
import org.plainphone.solo.time.SoloWidget

class PauseService : Service() {
    companion object {
        private var watch = Watch()
        var requested: String? = null
            private set

        var running by mutableStateOf(false)
            private set
        var title = ""
            private set
        private var token = 0L
        fun valid(id: Long) = id == token && requested != null
        fun blocked(mode: Int) = watch.call(mode != 0, SystemClock.elapsedRealtime())

        fun closed(pkg: String, opening: Boolean = false) {
            if (requested != pkg) return
            requested = null
            watch.closed(pkg, System.currentTimeMillis(), opening)
        }
    }

    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            if (blocked(if (configs.hasCall()) -2 else audioMode())) dismiss()
        }
    }

    private var stopAudioListener: (() -> Unit)? = null
    private val store by lazy { Store(this) }
    private val overlay by lazy { PauseOverlay(this) }
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var generation = 0
    private var nextWidget = 0L
    private var lastRead = 0L
    private var locked = false
    private val tick = Runnable { poll() }
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) nextWidget = 0
            restart(intent.action != Intent.ACTION_SCREEN_OFF)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val audio = getSystemService(AudioManager::class.java)!!
        audio.registerAudioPlaybackCallback(playback, main)
        if (Build.VERSION.SDK_INT >= 31) {
            val listener = AudioManager.OnModeChangedListener { mode ->
                if (blocked(if (mode == AudioManager.MODE_NORMAL) audioMode() else mode)) dismiss()
            }
            audio.addOnModeChangedListener(mainExecutor, listener)
            stopAudioListener = { audio.removeOnModeChangedListener(listener) }
        }
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val rules = store.read()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(WATCH_ID, notice(true), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else startForeground(WATCH_ID, notice(true))
        } catch (_: RuntimeException) {
            if (rules.enabled && rules.picked.isNotEmpty()) {
                if (access()) stoppedNotice() else syncSolo(rules)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        if (!rules.enabled || rules.picked.isEmpty() || !access()) {
            syncSolo(rules)
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        getSystemService(NotificationManager::class.java)!!.cancel(2)
        restart(true)
        return START_STICKY
    }

    private fun restart(on: Boolean) {
        generation++
        main.removeCallbacks(tick)
        if (!on) {
            dismiss()
            locked = true
            watch.reset(System.currentTimeMillis())
        } else main.post(tick)
    }

    private fun waitForUnlock() {
        dismiss()
        // Reset once per lock. The front app resumes before the keyguard is gone,
        // so a later reset would drop the event that should bring the pause.
        if (!locked) watch.reset(System.currentTimeMillis())
        locked = true
        if (getSystemService(PowerManager::class.java)!!.isInteractive) {
            main.postDelayed(tick, 1000)
        }
    }

    private fun read(from: Long, until: Long): List<Resume> {
        val stream = getSystemService(UsageStatsManager::class.java)!!.queryEvents(from, until)
            ?: error("No usage stream")
        val e = Event()
        val events = buildList<Resume> {
            while (stream.getNextEvent(e)) {
                if (e.eventType == Event.SCREEN_NON_INTERACTIVE || e.eventType == Event.KEYGUARD_SHOWN ||
                    e.eventType == Event.DEVICE_SHUTDOWN) {
                    add(Resume(e.timeStamp, ""))
                } else if ((e.eventType == Event.ACTIVITY_RESUMED || e.eventType == Event.ACTIVITY_PAUSED) &&
                    e.className != PauseActivity::class.java.name) {
                    add(Resume(e.timeStamp, e.packageName.orEmpty(), e.className.orEmpty(),
                        e.eventType == Event.ACTIVITY_PAUSED))
                }
            }
        }
        // Keep the 24-hour startup scan off the UI thread. Only the last resume
        // and any following pauses can determine which activity is still in front.
        val lastResume = events.indexOfLast { !it.paused }
        return if (until - from > 60_000 && lastResume > 0) events.subList(lastResume, events.size) else events
    }

    private fun poll() {
        val id = generation
        val now = System.currentTimeMillis()
        if (!awake()) return waitForUnlock()
        if (lastRead > now) {
            dismiss()
            watch.reset(now)
            lastRead = 0
        }
        val from = if (lastRead == 0L) now - 86_400_000 else lastRead - 12_000
        worker.execute {
            if (!awake()) {
                main.post { if (id == generation) waitForUnlock() }
                return@execute
            }
            val events = runCatching { if (access()) read(from, now) else null }.getOrNull()
            val audio = audioMode()
            main.post {
                if (id != generation) return@post
                if (!awake()) return@post waitForUnlock()
                locked = false
                if (events != null) lastRead = now
                if (SystemClock.elapsedRealtime() >= nextWidget && events != null) {
                    nextWidget = SystemClock.elapsedRealtime() + 300_000
                    SoloWidget.refresh(applicationContext)
                }
                val rules = store.read()
                val time = ZonedDateTime.now()
                val enabled = rules.enabled && rules.picked.isNotEmpty()
                val granted = access()
                if (PauseActivity.current != null) overlay.hide()
                if (events == null && enabled && granted) {
                    watch.reset(System.currentTimeMillis())
                    dismiss()
                    main.postDelayed(tick, if (rules.inSchedule(time)) 500 else 5000)
                    return@post
                }
                val action = watch.decide(events.orEmpty(), SystemClock.elapsedRealtime(), enabled,
                    granted, true, audio, overlay.visible || PauseActivity.current != null, overlay.visible) { pkg ->
                    rules.isPaused(pkg, time) && !store.isOpen(pkg)
                }
                when (action) {
                    Action.STOP -> {
                        syncSolo(rules)
                        stopSelf()
                    }
                    Action.DISMISS -> dismiss()
                    Action.LAUNCH, Action.OVERLAY -> watch.top?.let { confirm(id, it, action) }
                    Action.NONE -> Unit
                }
                watch.interval(enabled, granted, true, rules.inSchedule(time))?.let {
                    main.postDelayed(tick, it)
                }
            }
        }
    }

    private fun confirm(id: Int, pkg: String, action: Action) {
        val from = lastRead - 12_000
        worker.execute {
            val allowed = awake() && pkg !in neverPause()
            val name = if (allowed) label(pkg) else ""
            val events = runCatching {
                if (allowed && awake() && access()) read(from, System.currentTimeMillis()) else null
            }.getOrNull()
            main.post {
                if (generation != id || PauseActivity.current != null || overlay.visible) return@post
                if (events != null) watch.observe(events)
                if (events == null || !watch.eligible(pkg) || !canPause(pkg)) {
                    dismiss()
                    watch.interrupt()
                    return@post
                }
                title = name
                requested = pkg
                token++
                if (action == Action.OVERLAY) {
                    overlay.show(pkg)
                    if (!overlay.visible) requested = null
                } else runCatching {
                    startActivity(Intent(this, PauseActivity::class.java).putExtra("target", pkg)
                        .putExtra("token", token).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    private fun dismiss() {
        requested?.let { closed(it) }
        overlay.hide()
        PauseActivity.current?.finish()
    }

    override fun onDestroy() {
        restart(false)
        watch = Watch()
        running = false
        getSystemService(AudioManager::class.java)!!.unregisterAudioPlaybackCallback(playback)
        stopAudioListener?.invoke()
        unregisterReceiver(screen)
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}

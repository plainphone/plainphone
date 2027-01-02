// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

data class Resume(val time: Long, val pkg: String, val activity: String = "", val paused: Boolean = false)

enum class Action { NONE, LAUNCH, OVERLAY, DISMISS, STOP }

private val callWord = Regex(
    """(?:^|(?<=[a-z])(?=[A-Z])|(?<=[0-9_$.])|(?<=[A-Z])(?=[A-Z][a-z]))(?i:call|voip|rtc|incoming|ringing)(?=$|[A-Z0-9_$])""",
)

fun callScreen(activity: String) = callWord.containsMatchIn(activity.substringAfterLast('.'))

class Watch {
    val grace = Grace()
    private var resumed: Resume? = null
    val top get() = resumed?.pkg
    private var latest = Long.MIN_VALUE
    private val seen = mutableSetOf<Resume>()
    private val pausedAt = mutableMapOf<Pair<String, String>, Long>()
    private var target: String? = null
    private var takenOver = false
    private var wasVisible = false
    private var attempts = 0
    private var deadline = 0L
    private val closedThrough = mutableMapOf<String, Long>()
    private var inCall = false
    private var quietUntil = 0L

    fun interval(enabled: Boolean, access: Boolean, awake: Boolean, scheduled: Boolean): Long? =
        when {
            !enabled || !access || !awake -> null
            scheduled -> 500L
            else -> 5000L
        }

    fun reset(after: Long = Long.MIN_VALUE) {
        latest = after
        seen.clear()
        pausedAt.clear()
        if (after != Long.MIN_VALUE) closedThrough.clear()
        resumed = null
        interrupt()
    }

    fun closed(pkg: String, time: Long, opening: Boolean = false) {
        // An overlay leaves its app resumed. Keep that evidence only for an opening.
        if (!opening) {
            closedThrough[pkg] = time
            grace.forget(pkg)
            if (top == pkg) resumed = null
        }
        interrupt()
    }

    fun interrupt() {
        target = null
        takenOver = false
        wasVisible = false
        attempts = 0
    }

    fun call(active: Boolean, elapsed: Long): Boolean {
        if (inCall && !active) quietUntil = elapsed + 5000
        if (inCall != active) grace.call(active, elapsed)
        inCall = active
        return active || elapsed < quietUntil
    }

    fun observe(events: List<Resume>) {
        for (event in events.sortedBy { it.time }) {
            if (event.time < latest || !seen.add(event)) continue
            val key = event.pkg to event.activity
            if (event.paused) {
                // A matching resume may arrive later through the overlapping query.
                pausedAt[key] = event.time
                if (event.pkg != top || event.activity != resumed?.activity) continue
                resumed = null
            } else {
                if (target != null && (event.pkg != target || callScreen(event.activity))) takenOver = true
                resumed = event.takeIf {
                    it.pkg.isNotBlank() && it.time > (closedThrough[it.pkg] ?: Long.MIN_VALUE) &&
                        it.time > (pausedAt[key] ?: Long.MIN_VALUE)
                }
            }
            latest = event.time
        }
        seen.removeAll { it.time < latest }
        pausedAt.entries.removeAll { it.value < latest }
        closedThrough.entries.removeAll { it.value < latest }
    }

    fun eligible(pkg: String) = !takenOver && resumed?.let { it.pkg == pkg && !callScreen(it.activity) } == true

    fun decide(
        events: List<Resume>, elapsed: Long, enabled: Boolean, access: Boolean, awake: Boolean,
        audioMode: Int, visible: Boolean, overlay: Boolean = false, paused: (String) -> Boolean,
    ): Action {
        if (!enabled || !access) return Action.STOP
        if (!awake) {
            reset()
            return Action.DISMISS
        }
        if (wasVisible && !visible) target?.let { closed(it, latest) }
        observe(events)
        val pkg = top
        val covered = pkg == null && !takenOver && !overlay && (visible || (attempts in 1..2 && elapsed < deadline))
        val candidate = pkg ?: target?.takeIf { covered }
        if (call(audioMode != 0 || resumed?.let { callScreen(it.activity) } == true, elapsed) || candidate == null ||
            (pkg != null && !eligible(pkg)) || !paused(candidate) ||
            (target != null && target != candidate)) {
            val dismiss = target != null || visible
            interrupt()
            return if (dismiss) Action.DISMISS else Action.NONE
        }
        wasVisible = visible
        if (visible || covered) return Action.NONE
        if (attempts > 0 && elapsed < deadline) return Action.NONE
        if (attempts == 3) attempts = 0
        target = pkg
        attempts++
        deadline = elapsed + if (attempts == 3) 5000 else 1500
        return if (attempts == 3) Action.OVERLAY else Action.LAUNCH
    }
}

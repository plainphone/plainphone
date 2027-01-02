// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import java.time.LocalDate
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.limitLeft
import org.plainphone.solo.time.Report

const val WARNING = 5

/**
 * Keeps today's use between reads. Whether a limit is used is decided by Android's own numbers alone. The time
 * added here only tells when they are worth reading again, so a day of events is not read on every tick.
 */
class Meter {
    private var day: LocalDate? = null
    private var used = emptyMap<String, Long>()
    private val added = mutableMapOf<String, Long>()
    private var readAt = 0L
    private var triedAt: Long? = null
    private var front: String? = null
    private var tickAt = 0L

    /** From the last read. Null without a limit, or before today's first read. */
    fun left(rules: Rules, pkg: String, today: LocalDate): Int? =
        if (day == today) limitLeft(rules, used, pkg) else null

    fun guess(rules: Rules, pkg: String): Int? =
        limitLeft(rules, mapOf(pkg to (used[pkg] ?: 0) + (added[pkg] ?: 0)), pkg)

    fun anyUsed(rules: Rules, today: LocalDate) = rules.limits.keys.any { left(rules, it, today) == 0 }

    fun tick(pkg: String?, elapsed: Long) {
        if (pkg != null && pkg == front) {
            added[pkg] = (added[pkg] ?: 0) + (elapsed - tickAt).coerceIn(0, MAX_GAP)
        }
        front = pkg
        tickAt = elapsed
    }

    /** The screen went off or was locked. */
    fun leave() { front = null }

    fun update(report: Report?, elapsed: Long) {
        triedAt = elapsed
        if (report == null) return
        day = report.today
        used = report.apps
        added.clear()
        readAt = elapsed
    }

    fun stale(rules: Rules, today: LocalDate, elapsed: Long): Boolean {
        if (!rules.enabled || rules.limits.isEmpty()) return false
        if (triedAt?.let { elapsed - it < RETRY } == true) return false
        if (day != today) return true
        val pkg = front ?: return false
        val known = left(rules, pkg, today) ?: return false
        if (known == 0) return false
        val guess = guess(rules, pkg) ?: return false
        return elapsed - readAt >= MAX_AGE || guess == 0 || (guess <= WARNING && known > WARNING)
    }

    private companion object {
        const val MAX_GAP = 10_000L
        const val RETRY = 30_000L
        const val MAX_AGE = 300_000L
    }
}

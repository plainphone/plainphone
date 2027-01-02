// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

/** How long someone can be away, and how long the pause can wait after an opening has run out. */
const val GRACE = 60_000L

/**
 * Lets someone come back from a short trip without a new pause when the opening ran out meanwhile.
 * It only knows apps it has seen in front during an opening, so a restart gives nothing.
 * All times are elapsed time, so changing the clock has no effect.
 */
class Grace {
    private class Visit(val end: Long) {
        var left: Long? = null
        /** The last quiet moment. Set once the opening has run out and the user is back. */
        var until: Long? = null
        var inCall = false

        fun away(elapsed: Long) = left?.let { elapsed - it } ?: 0
        fun quiet(elapsed: Long) = inCall ||
            ((left != null || until != null) && away(elapsed) <= GRACE && elapsed <= (until ?: (end + GRACE)))
    }

    private val visits = mutableMapOf<String, Visit>()

    fun quiet(pkg: String, elapsed: Long) = visits[pkg]?.quiet(elapsed) == true

    /** [end] is when the opening of [front] runs out, or null when none is running. */
    fun tick(front: String?, end: Long?, elapsed: Long) {
        for ((pkg, visit) in visits) if (pkg != front && visit.left == null) visit.left = elapsed
        if (front == null) return
        val visit = visits[front]
        if (end != null) {
            if (visit?.end == end) visit.left = null else visits[front] = Visit(end)
        } else if (visit?.quiet(elapsed) == true) {
            visit.until = visit.until ?: (visit.end + GRACE)
            visit.left = null
        } else visits.remove(front)
    }

    /** A call that starts during an opening does not count as time away. */
    fun call(active: Boolean, elapsed: Long) {
        for (visit in visits.values) {
            if (active) visit.inCall = elapsed < visit.end && visit.away(elapsed) <= GRACE
            else if (visit.inCall) {
                visit.inCall = false
                if (visit.left != null) visit.left = elapsed
                if (elapsed >= visit.end) visit.until = elapsed + GRACE
            }
        }
    }

    fun forget(pkg: String) { visits.remove(pkg) }
}

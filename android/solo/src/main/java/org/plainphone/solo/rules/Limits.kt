// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.rules

/** Minutes a day that a limit can have. */
val LIMITS = 5..480

/** Minutes given each time the user goes on after the limit. */
const val EXTRA = 5

/**
 * Minutes left today for [pkg], rounded up, so 0 means the time is used. Null when no limit applies now.
 * [used] is today's time in front in milliseconds per app, as in Report.apps.
 */
fun limitLeft(rules: Rules, used: Map<String, Long>, pkg: String): Int? {
    val limit = rules.limits[pkg] ?: return null
    if (!rules.enabled || pkg in NeverPause() || pkg in rules.errands) return null
    val left = limit * 60_000L - (used[pkg] ?: 0)
    return ((left.coerceAtLeast(0) + 59_999) / 60_000).toInt()
}

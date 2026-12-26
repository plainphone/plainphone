// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.distribution

/**
 * A separate screen with an explicit yes, shown before a setup step opens Android's own screen or
 * permission dialog (Google Play's prominent disclosure, docs/play/play-edition.md). Only builds
 * whose [Distribution.disclosure] returns one show it. String resources.
 */
data class PermissionDisclosure(
    val title: Int,
    val body: Int,
    val agree: Int,
    val decline: Int,
    /**
     * What "Not now" leaves behind, with a way to read the disclosure again. Null when the step is
     * optional: "Not now" then skips it like the step's own skip button.
     */
    val declined: Int?,
    val readAgain: Int,
    /**
     * Raise it when the text says something new about what is read, collected or shared: a yes to an
     * earlier version then no longer counts.
     */
    val version: Int = 1,
    /** For a phone where the step is done without a yes to this version. Null when it is not asked again. */
    val updated: Updated? = null,
) {
    /** The texts for a phone in use, where Not now changes nothing: the protection stays on. */
    data class Updated(
        /** Today's line, and its button that opens the disclosure. */
        val notice: Int,
        val read: Int,
        /** Shown after Not now, with the way back to Today. */
        val declined: Int,
        val back: Int,
    )
}

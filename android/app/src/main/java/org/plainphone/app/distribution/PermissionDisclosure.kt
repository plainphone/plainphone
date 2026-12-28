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
    /**
     * For a step that is asked again when the text is new, and that Not now switches off until there is a
     * yes. Null when it is not asked again.
     */
    val updated: Updated? = null,
) {
    /** The texts for a phone in use. */
    data class Updated(
        /** Today's line while the new text is unanswered, and after Not now. */
        val notice: Int,
        val off: Int,
        /** The button under both that opens the disclosure. */
        val read: Int,
        /** Shown after Not now: the step is off now. With the way back to Today. */
        val declined: Int,
        val back: Int,
    )
}

/**
 * The separate question about the list of apps and the minutes of use ([Distribution.APP_DATA]). Not a
 * setup step's permission: it decides what the phone sends. String resources.
 */
class AppDataDisclosure(
    val title: Int,
    val body: Int,
    val agree: Int,
    val decline: Int,
    /** Today's line and its button until there is an answer to the current text. */
    val notice: Int,
    val read: Int,
    /** What "What can my parents see?" says after a yes, with the way to take it back, and without one. */
    val on: Int,
    val stop: Int,
    val off: Int,
    /** The weekly summary's line there, without a yes. */
    val weeklySummaryOff: Int,
    /** Without a yes, asking for more time for one app says that its name is sent, and this is the yes to that ask. */
    val moreTimeBody: Int,
    val moreTimeAgree: Int,
    /** Raise it when the text says something new about what is collected or shared. */
    val version: Int = 1,
)

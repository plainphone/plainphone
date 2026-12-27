// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.light

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.plainphone.app.distribution.AppDataDisclosure

/** Asks about the list of apps and the minutes, and nothing else. Both answers lead on. */
@Composable
internal fun AppDataScreen(disclosure: AppDataDisclosure, onAnswered: () -> Unit) {
    val context = LocalContext.current
    fun answer(share: Boolean) {
        AppDataConsent.answer(context, share)
        onAnswered()
    }
    CalmScreen(
        eyebrow = null,
        title = stringResource(disclosure.title),
        body = stringResource(disclosure.body),
        primary = stringResource(disclosure.agree),
        onPrimary = { answer(true) },
        secondary = stringResource(disclosure.decline),
        onSecondary = { answer(false) },
    )
}

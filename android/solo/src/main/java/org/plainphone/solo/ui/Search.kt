// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.ui

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.composed
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.plainphone.shared.Fit
import org.plainphone.shared.fit
import org.plainphone.solo.R
import org.plainphone.solo.rules.Social

/** Names that start with the text come first, and within them social media and the most used apps. */
fun List<App>.search(query: String): List<App> {
    val found = mapNotNull { app -> fit(query, app.name)?.let { app to it } }
    // A close spelling only helps when nothing matches as typed.
    val kept = found.filter { it.second != Fit.TYPO }.ifEmpty { found }
    return kept.sortedWith(compareBy(
        { it.second == Fit.INSIDE }, { it.first.pkg !in Social.offered }, { -it.first.used },
        { it.second }, { it.first.name.lowercase() },
    )).map { it.first }
}

/** A drag through a list puts the keyboard away. What was typed stays. */
fun Modifier.dragHidesKeyboard(): Modifier = composed {
    val focus = LocalFocusManager.current
    nestedScroll(remember(focus) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) focus.clearFocus()
                return Offset.Zero
            }
        }
    })
}

@Composable
fun SearchField(value: String, change: (String) -> Unit, submit: (() -> Unit)? = null) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(R.string.search)) },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            if (submit != null) submit() else defaultKeyboardAction(ImeAction.Done)
        }))
}

@Composable
fun NoMatch() = Text(stringResource(R.string.no_match), Modifier.semantics { liveRegion = LiveRegionMode.Polite })

@Composable
fun AppIcon(pkg: String, gap: PaddingValues = PaddingValues(end = 12.dp)) {
    val context = LocalContext.current
    val size = with(LocalDensity.current) { 32.dp.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, pkg, size) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(size, size).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.padding(gap).size(32.dp)) {
        icon?.let { Image(it, null, Modifier.fillMaxSize()) }
    }
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.ui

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
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.plainphone.solo.R
import org.plainphone.solo.rules.Social

private val marks = Regex("\\p{Mn}+")
private val gaps = Regex("[^\\p{L}\\p{N}]+")

private fun plain(text: String) = Normalizer.normalize(
    text.trim().lowercase().replace("æ", "ae").replace("ø", "o").replace("ß", "ss"), Normalizer.Form.NFD,
).replace(marks, "")

enum class Fit { START, WORD, INSIDE, TYPO }

/** How well a name answers what has been typed so far, or null when it does not. */
fun fit(query: String, name: String): Fit? {
    val q = plain(query)
    if (q.isEmpty()) return null
    val n = plain(name)
    val words = n.split(gaps).filter { it.isNotEmpty() }
    if (n.startsWith(q)) return Fit.START
    if (words.any { it.startsWith(q) }) return Fit.WORD
    val typed = q.replace(gaps, "")
    // One letter inside a name matches almost every app.
    if (typed.length < 2) return null
    val joined = words.joinToString("")
    if (q in n || typed in joined) return Fit.INSIDE
    val allowed = if (typed.length < 4) 0 else if (typed.length < 7) 1 else 2
    return Fit.TYPO.takeIf { allowed > 0 && (words + joined).any { typos(typed, it) <= allowed } }
}

/** Fewest slips that turn [typed] into the beginning of [word]. Two swapped letters count as one. */
private fun typos(typed: String, word: String): Int {
    val d = Array(typed.length + 1) { i -> IntArray(word.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
    for (i in 1..typed.length) for (j in 1..word.length) {
        val same = typed[i - 1] == word[j - 1]
        var best = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (same) 0 else 1)
        if (i > 1 && j > 1 && typed[i - 1] == word[j - 2] && typed[i - 2] == word[j - 1]) {
            best = minOf(best, d[i - 2][j - 2] + 1)
        }
        d[i][j] = best
    }
    return d[typed.length].min()
}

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
fun AppIcon(pkg: String) {
    val context = LocalContext.current
    val size = with(LocalDensity.current) { 32.dp.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, pkg, size) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(size, size).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.padding(end = 12.dp).size(32.dp)) {
        icon?.let { Image(it, null, Modifier.fillMaxSize()) }
    }
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.shared

import java.text.Normalizer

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

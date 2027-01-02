// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.plainphone.solo.R
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.Store
import org.plainphone.solo.watch.syncSolo
import org.plainphone.solo.ui.Link

/** All choices in one readable file the user keeps. It holds no screen time, no history, no
 * widgets and not the line to remember, which belong to this phone. */
object Backup {
    private const val FORMAT = "plainphone"
    private const val LARGEST = 1_000_000

    fun write(rules: Rules, look: Look): String = JSONObject().put(FORMAT, 1)
        .put("rules", Store.json(rules)).put("look", look.copy(widgets = emptyList(), note = "").json()).toString(2)

    /** Null when the file is not a copy. What is switched on now stays as it is, since it needs the user's own yes. */
    fun read(text: String, now: Rules, look: Look = Look()): Pair<Rules, Look>? = runCatching {
        val o = JSONObject(text)
        require(o.getInt(FORMAT) == 1)
        val rules = requireNotNull(Store.parse(o.getJSONObject("rules").toString()))
        require(rules.picked.size <= Look.MOST && rules.limits.size <= Look.MOST && rules.windows.size <= Look.MOST)
        rules.copy(enabled = now.enabled, home = now.home, setup = now.setup, tipDismissed = now.tipDismissed) to
            Look.parse(o.getJSONObject("look").toString(), look).copy(widgets = look.widgets, note = look.note)
    }.getOrNull()

    fun load(context: Context, uri: android.net.Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = ByteArray(LARGEST + 1)
            var size = 0
            while (size < bytes.size) {
                val n = input.read(bytes, size, bytes.size - size)
                if (n < 0) break
                size += n
            }
            if (size > LARGEST) null else String(bytes, 0, size)
        }
    }.getOrNull()
}

@Composable
fun BackupLinks() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by rememberSaveable { mutableIntStateOf(0) }
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val text = Backup.write(Store(context).read(), LookStore(context).read())
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray()) }
                }.isSuccess
            }
            result = if (ok) R.string.copy_saved else R.string.copy_failed
        }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) { Backup.load(context, uri) }
            val copy = text?.let { Backup.read(it, Store(context).read(), LookStore(context).read()) }
            if (copy != null) {
                LookStore(context).save(copy.second)
                Store(context).save(copy.first)
                context.syncSolo(copy.first)
            }
            result = if (copy != null) R.string.copy_restored else R.string.copy_unreadable
        }
    }
    Link(stringResource(R.string.save_copy)) {
        runCatching { save.launch("plainphone.json") }.onFailure { result = R.string.unavailable }
    }
    Link(stringResource(R.string.open_copy)) {
        // Some file apps do not know the type of a .json file.
        runCatching { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            .onFailure { result = R.string.unavailable }
    }
    if (result != 0) Text(stringResource(result), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

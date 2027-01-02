// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.plainphone.shared.Fit
import org.plainphone.shared.fit
import org.plainphone.solo.R
import org.plainphone.solo.ui.*

/** Adds one widget: a choice, Android's own question, and then the widget's setup if it has one. */
class WidgetActivity : ComponentActivity() {
    private val widgets by lazy { Widgets(this) }
    private var id = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) widgets.cancel() else id = savedInstanceState.getInt("id")
        enableEdgeToEdge()
        setContent {
            SoloTheme {
                val choices by produceState<List<WidgetChoice>?>(null) {
                    value = withContext(Dispatchers.IO) { widgets.choices() }
                }
                WidgetPicker(choices, ::finish, ::pick)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("id", id)
    }

    override fun onDestroy() {
        if (isFinishing && id != 0 && id == widgets.pending) widgets.cancel()
        super.onDestroy()
    }

    fun pick(info: AppWidgetProviderInfo) {
        if (id != 0) return
        id = widgets.allocate()
        when {
            id == 0 -> drop(failed = true)
            widgets.bind(id, info) -> configure()
            else -> ask { @Suppress("DEPRECATION") startActivityForResult(widgets.bindIntent(id, info), BIND) }
        }
    }

    private fun ask(start: () -> Unit) {
        if (runCatching(start).isFailure) drop(failed = true)
    }

    private fun configure() {
        val info = widgets.info(id)
        when {
            info == null -> drop(failed = true)
            info.configure == null -> done()
            else -> ask { widgets.configure(this, id, CONFIGURE) }
        }
    }

    // The widget host starts the setup with a plain request code, so both answers arrive here.
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != BIND && requestCode != CONFIGURE) return
        when {
            id == 0 || id != widgets.pending -> id = 0
            resultCode != RESULT_OK -> drop(failed = false)
            requestCode == BIND -> configure()
            else -> done()
        }
    }

    private fun done() {
        if (!widgets.keep(id)) return drop(failed = true)
        id = 0
        finish()
    }

    private fun drop(failed: Boolean) {
        widgets.cancel()
        id = 0
        if (failed) Toast.makeText(this, R.string.widget_not_added, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val BIND = 1
        const val CONFIGURE = 2
    }
}

private fun List<WidgetChoice>.search(query: String): List<WidgetChoice> {
    if (query.isBlank()) return this
    val found = mapNotNull { choice ->
        listOfNotNull(fit(query, choice.app), fit(query, choice.label)).minOrNull()?.let { choice to it }
    }
    return found.filter { it.second != Fit.TYPO }.ifEmpty { found }.map { it.first }
}

@Composable
fun WidgetPicker(choices: List<WidgetChoice>?, back: () -> Unit, pick: (AppWidgetProviderInfo) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]
    val groups = remember(choices, search, locale) {
        val order = Collator.getInstance(locale)
        choices.orEmpty().search(search).sortedWith { a, b -> order.compare(a.label, b.label) }
            .groupBy { it.info.provider.packageName }.values.sortedWith { a, b -> order.compare(a[0].app, b[0].app) }
    }
    Column(Modifier.fillMaxSize().dragHidesKeyboard().padding(horizontal = 22.dp, vertical = 18.dp)) {
        PageTitle(stringResource(R.string.add_widget), back)
        SearchField(search, { search = it })
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (choices != null && groups.isEmpty()) item {
                if (search.isBlank()) Text(stringResource(R.string.no_widgets), Modifier.padding(top = 14.dp)) else NoMatch()
            }
            groups.forEach { group ->
                item { Text(group[0].app, Modifier.padding(top = 14.dp).semantics { heading() },
                    style = MaterialTheme.typography.labelLarge) }
                items(group) { choice -> Link(choice.label) { pick(choice.info) } }
            }
        }
    }
}

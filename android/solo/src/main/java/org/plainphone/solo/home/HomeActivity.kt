// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.content.Intent
import android.content.Intent.*
import android.net.Uri
import androidx.core.net.toUri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import android.text.format.DateFormat
import java.time.ZoneId
import java.util.Date
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import org.plainphone.solo.R
import org.plainphone.solo.rules.*
import org.plainphone.solo.time.currentReport
import org.plainphone.solo.ui.*

class HomeActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)
    private var homePress by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SoloTheme {
                BackHandler { }
                val store = remember { Store(this) }
                DisposableEffect(store) {
                    val stop = store.observe {
                        if (!it.enabled || !it.home) finish()
                        refresh++
                    }
                    onDispose(stop)
                }
                val rules = remember(refresh) { store.read() }
                val list = installedApps().orEmpty()
                var now by remember { mutableStateOf(LocalDateTime.now()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        now = LocalDateTime.now()
                        delay((60L - now.second) * 1000)
                    }
                }
                val report = if (rules.showTime) currentReport(refresh + now.minute) else null
                val day = report?.days?.get(now.toLocalDate())
                val summary = day?.let { androidx.compose.ui.res.pluralStringResource(R.plurals.summary_today, it.unlocks, it.minutes, it.unlocks) }
                HomeScreen(list, rules.favourites, now, summary, { app ->
                    packageManager.getLaunchIntentForPackage(app.pkg)?.let { tryStart(it) }
                }, { pkg ->
                    val current = store.read()
                    store.save(current.copy(favourites = current.favourites - pkg))
                    refresh++
                }, homePress)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePress++
    }

    override fun onResume() {
        super.onResume()
        val rules = Store(this).read()
        if (!rules.enabled || !rules.home) finish()
        refresh++
    }
}

@Composable
fun HomeScreen(
    apps: List<App>, favourites: List<String>, now: LocalDateTime, summary: String?,
    launch: (App) -> Unit, remove: (String) -> Unit, homePress: Int = 0,
) {
    val context = LocalContext.current
    var search by remember(homePress) { mutableStateOf("") }
    val chosen = favourites.mapNotNull { pkg -> apps.find { it.pkg == pkg } }
    val matches = if (search.isBlank()) chosen else apps.filter { it.name.contains(search.trim(), true) }
    fun open(app: App) {
        search = ""
        launch(app)
    }
    fun start(intent: Intent) = context.tryStart(intent.addFlags(FLAG_ACTIVITY_NEW_TASK))
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale) }
    SpreadPage(top = {
        val instant = Date.from(now.atZone(ZoneId.systemDefault()).toInstant())
        Text(DateFormat.getTimeFormat(context).format(instant),
            style = MaterialTheme.typography.headlineLarge, fontFamily = mono)
        Text(now.format(date))
        summary?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }, middle = {
        if (search.isBlank() && chosen.isEmpty()) {
            Link(stringResource(R.string.empty)) {
                start(Intent(context, MainActivity::class.java).putExtra("choose", true))
            }
        }
        val height = LocalWindowInfo.current.containerSize.height
        val limit = with(LocalDensity.current) { (height * 0.45f).toDp() }
        Column(Modifier.fillMaxWidth().heightIn(max = limit).verticalScroll(rememberScrollState())) {
            matches.forEach { app ->
                var menu by remember(app.pkg) { mutableStateOf(false) }
                Box {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).combinedClickable(
                        role = Role.Button, onLongClickLabel = stringResource(R.string.options),
                        onClick = { open(app) }, onLongClick = { menu = true },
                    ), verticalAlignment = Alignment.CenterVertically) {
                        Text(app.name, style = MaterialTheme.typography.titleLarge)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.app_info)) }, {
                            menu = false
                            start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", app.pkg, null)))
                        })
                        if (app.pkg in favourites) DropdownMenuItem({ Text(stringResource(R.string.remove)) }, {
                            menu = false
                            remove(app.pkg)
                        })
                    }
                }
            }
        }
    }, bottom = {
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.search)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (search.isNotBlank()) matches.singleOrNull()?.let { open(it) }
            }))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ start(Intent(ACTION_DIAL)) }) { Text(stringResource(R.string.phone)) }
            TextButton({
                val sms = Telephony.Sms.getDefaultSmsPackage(context)
                val intent = sms?.let { context.packageManager.getLaunchIntentForPackage(it) }
                start(intent ?: Intent(ACTION_SENDTO, "smsto:".toUri()).setPackage(sms))
            }) { Text(stringResource(R.string.messages)) }
            TextButton({ start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }) {
                Text(stringResource(R.string.camera))
            }
        }
    })
}

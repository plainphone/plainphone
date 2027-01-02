// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.plainphone.solo.R

/** What the front needs from its widgets. */
interface FrontWidgets {
    /** Changes when the installed widgets do. */
    val revision: Int
    fun name(id: Int): String?
    /** May throw. [broken] can also be called later, when an update cannot be shown. */
    fun view(context: Context, id: Int, dark: Boolean, broken: () -> Unit): View
    fun remove(id: Int)
}

/**
 * Widgets as Android keeps them. An id is either on the front, or pending while it is being added.
 * Everything else is swept away by [tidy].
 */
class Widgets(context: Context) : FrontWidgets {
    private val app = context.applicationContext
    private val manager: AppWidgetManager? = AppWidgetManager.getInstance(app)
    private val looks = LookStore(app)
    private val notes = app.getSharedPreferences("home_widgets", Context.MODE_PRIVATE)
    private val host = Host()
    private val absent = mutableSetOf<Int>()
    override var revision by mutableIntStateOf(0)
        private set

    /** The id being added, kept on disk because the phone may close Solo during the setup. 0 is none. */
    var pending: Int
        get() = notes.getInt("pending", 0)
        private set(id) = notes.edit { putInt("pending", id) }

    fun allocate(): Int {
        cancel()
        val id = runCatching { host.allocateAppWidgetId() }.getOrDefault(0).coerceAtLeast(0)
        pending = id
        return id
    }

    fun cancel() {
        val id = pending
        pending = 0
        if (id != 0 && looks.read().widgets.none { it.id == id }) delete(id)
    }

    fun keep(id: Int): Boolean {
        val look = looks.read()
        if (look.widgets.size >= HomeWidget.MAX) return false
        looks.save(look.copy(widgets = look.widgets + HomeWidget(id)))
        pending = 0
        HomeGuard.allowWidgets(app)
        return true
    }

    override fun remove(id: Int) {
        val look = looks.read()
        looks.save(look.copy(widgets = look.widgets.filterNot { it.id == id }))
        delete(id)
        HomeGuard.allowWidgets(app)
    }

    private fun delete(id: Int) { runCatching { host.deleteAppWidgetId(id) } }

    /** Deletes ids nobody uses, and forgets widgets whose app is gone. */
    fun tidy() {
        if (!notes.contains("pending")) return
        runCatching {
            val held = host.appWidgetIds
            val look = looks.read()
            held.filter { id -> id != pending && look.widgets.none { it.id == id } }.forEach(::delete)
            // While an app updates, its widget has no info, but Android still holds the id.
            val left = look.widgets.filter { it.id in held || info(it.id) != null }
            if (left != look.widgets) looks.save(look.copy(widgets = left))
        }
    }

    fun info(id: Int): AppWidgetProviderInfo? = runCatching { manager?.getAppWidgetInfo(id) }.getOrNull()

    fun bind(id: Int, info: AppWidgetProviderInfo) =
        runCatching { manager?.bindAppWidgetIdIfAllowed(id, info.provider) }.getOrNull() == true

    fun bindIntent(id: Int, info: AppWidgetProviderInfo): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)

    /** Throws when the widget's own setup cannot be opened. */
    fun configure(activity: Activity, id: Int, request: Int) =
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, request, fromVisibleApp())

    /** Since Android 14 the app that sends the request must say that it may open a screen. */
    private fun fromVisibleApp(): Bundle? = when {
        Build.VERSION.SDK_INT >= 36 -> ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE).toBundle()
        Build.VERSION.SDK_INT >= 34 -> @Suppress("DEPRECATION") ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
        else -> null
    }

    fun choices(): List<WidgetChoice> = runCatching { manager?.installedProviders }.getOrNull().orEmpty()
        .filter { it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0 }
        .mapNotNull { info -> runCatching { WidgetChoice(info, appName(info), info.loadLabel(app.packageManager)) }.getOrNull() }

    private fun appName(info: AppWidgetProviderInfo): String = app.packageManager.run {
        getApplicationLabel(getApplicationInfo(info.provider.packageName, 0)).toString()
    }

    override fun name(id: Int): String? = info(id)?.let { info ->
        runCatching { listOf(appName(info), info.loadLabel(app.packageManager)).distinct().joinToString(" · ") }.getOrNull()
    }

    fun listen() {
        runCatching { host.startListening() }
        // An app that was updating behind another app is back.
        if (absent.any { info(it) != null }) {
            absent.clear()
            revision++
        }
    }

    fun rest() { runCatching { host.stopListening() } }

    override fun view(context: Context, id: Int, dark: Boolean, broken: () -> Unit): View {
        val info = info(id) ?: run {
            absent += id
            error("The app of widget $id is not there")
        }
        val shade = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val themed = ContextThemeWrapper(context, R.style.Theme_Solo).apply {
            // A font scale of 0 keeps the one the phone uses.
            applyOverrideConfiguration(Configuration().apply { fontScale = 0f; uiMode = shade })
        }
        host.dark = dark
        host.broken = broken
        return host.createView(themed, id, info)
    }

    private inner class Host : AppWidgetHost(app, HOST_ID) {
        var dark = false
        var broken: () -> Unit = {}

        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?): AppWidgetHostView =
            HostView(context, broken).apply { setOnLightBackground(!dark) }

        override fun onProvidersChanged() {
            tidy()
            revision++
        }
    }

    private class HostView(context: Context, private val broken: () -> Unit) : AppWidgetHostView(context) {
        override fun updateAppWidget(views: RemoteViews?) {
            try {
                super.updateAppWidget(views)
            } catch (_: Exception) {
                broken()
            }
        }

        override fun getErrorView(): View {
            broken()
            return View(context)
        }
    }

    private companion object { const val HOST_ID = 1 }
}

data class WidgetChoice(val info: AppWidgetProviderInfo, val app: String, val label: String)

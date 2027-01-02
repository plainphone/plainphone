// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.time

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.concurrent.Executors
import org.plainphone.solo.R
import org.plainphone.solo.ui.MainActivity
import org.plainphone.solo.watch.*
import org.plainphone.solo.rules.Store

class SoloWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val rules = Store(context).read()
        if (rules.active && !PauseService.running && context.access()) {
            context.syncSolo(rules)
        }
        val pending = goAsync()
        worker.execute {
            try { update(context) } finally { pending?.finish() }
        }
    }

    companion object {
        private val worker = Executors.newSingleThreadExecutor()

        fun refresh(context: Context) { worker.execute { update(context) } }
        private var archived: java.time.LocalDate? = null

        private fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SoloWidget::class.java))
            if (ids.isEmpty() && archived == java.time.LocalDate.now()) return
            val report = Usage.load(context, fresh = true)
            if (context.usageAccess()) archived = report.today
            if (ids.isEmpty()) return
            val day = report.days[report.today]
            val text = when {
                !context.usageAccess() -> context.getString(R.string.tap_setup)
                day == null -> context.getString(R.string.no_data)
                else -> context.resources.getQuantityString(R.plurals.summary_today, day.unlocks, day.minutes, day.unlocks)
            }
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.summary, text)
            views.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, 1,
                Intent(context, MainActivity::class.java).putExtra("time", !context.usageAccess()),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            manager.updateAppWidget(ids, views)
        }
    }
}

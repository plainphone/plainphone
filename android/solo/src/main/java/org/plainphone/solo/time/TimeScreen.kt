// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.time

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalWindowInfo
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.plainphone.solo.R
import org.plainphone.solo.rules.label
import org.plainphone.solo.ui.mono

@Composable
fun currentReport(refresh: Int): Report? {
    val context = LocalContext.current
    val report by produceState<Report?>(null, refresh) {
        value = withContext(Dispatchers.IO) { Usage.load(context) }
    }
    return report
}

@Composable
fun durationText(minutes: Long) = if (minutes < 60) "$minutes ${stringResource(R.string.minutes)}"
    else stringResource(R.string.hours_minutes, minutes / 60, minutes % 60)

private fun compact(minutes: Long) = if (minutes < 60) minutes.toString()
    else "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

@Composable
fun TimeScreen(report: Report) {
    val context = LocalContext.current
    val noData = stringResource(R.string.no_data)
    val today = report.days[report.today]
    val unlocks = stringResource(R.string.unlocks)
    Text(stringResource(R.string.today), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    if (today == null) Text(noData) else {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(durationText(today.minutes), fontFamily = mono, style = MaterialTheme.typography.titleLarge)
            Text(androidx.compose.ui.res.pluralStringResource(R.plurals.unlock_count, today.unlocks, today.unlocks), fontFamily = mono, style = MaterialTheme.typography.titleLarge)
        }
    }
    Chart(report, stringResource(R.string.time), true) { it.minutes }
    Chart(report, unlocks.replaceFirstChar { it.titlecase() }, false) { it.unlocks.toLong() }
    Text(stringResource(R.string.top), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    report.top.forEach { (pkg, value) ->
        val label by produceState(pkg, pkg) { this.value = withContext(Dispatchers.IO) { context.label(pkg) } }
        if (LocalDensity.current.fontScale > 1.3f) {
            Text(label)
            Text(durationText(value), Modifier.fillMaxWidth(), textAlign = TextAlign.End, fontFamily = mono)
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.weight(1f))
            Text(durationText(value), fontFamily = mono, textAlign = TextAlign.End)
        }
    }
    Text(stringResource(R.string.time_info), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(stringResource(R.string.no_lock), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Chart(report: Report, name: String, duration: Boolean, get: (Day) -> Long) {
    val dates = (6L downTo 0L).map { report.today.minusDays(it) }
    val max = dates.mapNotNull { report.days[it]?.let(get) }.maxOrNull()?.coerceAtLeast(1) ?: 1L
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val axis = MaterialTheme.colorScheme.outlineVariant
    Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    val width = LocalWindowInfo.current.containerSize.width
    if (LocalDensity.current.fontScale <= 1.1f && width >= with(LocalDensity.current) { 340.dp.roundToPx() } && dates.all { it in report.days }) {
        Row(Modifier.fillMaxWidth()) {
            for (date in dates) {
                val value = get(report.days.getValue(date))
                val color = if (date == report.today) ink else muted
                val spoken = if (duration) durationText(value) else value.toString()
                val description = "${date.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))}, $name, $spoken"
                Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (duration) compact(value) else value.toString(), fontFamily = mono, fontSize = 12.sp)
                    Canvas(Modifier.width(18.dp).height(60.dp)) {
                        val height = size.height * value / max
                        drawRect(axis)
                        drawRect(color, Offset(0f, size.height - height), size.copy(height = height))
                    }
                    Text(date.format(DateTimeFormatter.ofPattern("EEEEE")))
                }
            }
        }
        return
    }
    for (date in dates) {
        val value = report.days[date]?.let(get)
        val color = if (date == report.today) ink else muted
        val label = if (value == null) stringResource(R.string.no_data) else if (duration) compact(value) else value.toString()
        val spoken = if (duration && value != null) durationText(value) else label
        val description = "${date.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))}, $name, $spoken"
        Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
            Text("${date.format(DateTimeFormatter.ofPattern("EEE d MMM"))}    $label")
            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                drawRect(axis)
                if (value != null) drawRect(color, size = size.copy(width = size.width * value / max))
            }
        }
    }
}

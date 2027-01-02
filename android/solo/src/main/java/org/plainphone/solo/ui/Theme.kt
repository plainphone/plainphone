// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.plainphone.solo.R

val mono = FontFamily(Font(R.font.ibm_plex_mono_medium, FontWeight.Medium))
private val sans = FontFamily(
    Font(R.font.schibsted_grotesk_regular), Font(R.font.schibsted_grotesk_bold, FontWeight.Bold),
)

@Composable
fun SoloTheme(dark: Boolean = isSystemInDarkTheme(), palette: Palette = Palette.GRAPHITE,
              content: @Composable () -> Unit) {
    val t = palette.tokens(dark)
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        background = t.paper, onBackground = t.ink, surface = t.paper, onSurface = t.ink,
        onSurfaceVariant = t.pencil, primary = t.action, onPrimary = t.onAction,
        secondary = t.action, onSecondary = t.onAction, secondaryContainer = t.tint,
        onSecondaryContainer = t.ink, surfaceVariant = t.sheet, surfaceContainer = t.sheet,
        outline = t.outline, outlineVariant = t.divider, error = t.danger,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(
            headlineLarge = TextStyle(fontFamily = sans, fontSize = 32.sp, fontWeight = FontWeight.Bold),
            titleLarge = TextStyle(fontFamily = sans, fontSize = 22.sp, fontWeight = FontWeight.Bold),
            bodyLarge = TextStyle(fontFamily = sans, fontSize = 17.sp, lineHeight = 24.sp),
            labelLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, fontWeight = FontWeight.Bold),
        ),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.safeDrawingPadding().imePadding()) { content() }
        }
    }
}

@Composable
fun Page(bottom: (@Composable ColumnScope.() -> Unit)? = null, writing: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    // A page for writing keeps the keyboard while the text itself is moved.
    Column(Modifier.fillMaxSize().then(if (writing) Modifier else Modifier.dragHidesKeyboard())) {
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
        )
        // Stays in sight under a long list.
        bottom?.let { Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), content = it) }
    }
}

@Composable
fun Title(value: String) = Text(value, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)

@Composable
fun BackButton(back: () -> Unit) {
    val label = stringResource(R.string.back)
    IconButton(back, Modifier.semantics { contentDescription = label }) {
        val ink = MaterialTheme.colorScheme.onSurface
        Canvas(Modifier.size(24.dp)) {
            val tip = Offset(size.width * .15f, center.y)
            for (end in listOf(Offset(size.width * .85f, center.y), Offset(center.x, size.height * .15f),
                Offset(center.x, size.height * .85f))) drawLine(ink, tip, end, 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
fun PageTitle(value: String, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BackButton(back)
        Text(value, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun SpreadPage(top: @Composable ColumnScope.() -> Unit, middle: @Composable ColumnScope.() -> Unit,
               fill: Boolean = false, bottom: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    // When it fills, the page stands still and the middle takes, and scrolls in, the room that is left.
    Column(Modifier.fillMaxSize().then(if (fill) Modifier else Modifier.verticalScroll(scroll))
        .padding(horizontal = 22.dp, vertical = 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        for (section in listOf(top, middle, bottom)) {
            Column(Modifier.fillMaxWidth().then(if (fill && section === middle) Modifier.weight(1f) else Modifier),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = section)
        }
    }
}

@Composable
fun Primary(value: String, enabled: Boolean = true, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(value)
    }
}

// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val sans = FontFamily(Font(R.font.schibsted_grotesk_regular), Font(R.font.schibsted_grotesk_bold, FontWeight.Bold))

/** The same colours as Plainphone Solo, see docs/design-tokens.md. */
@Composable
fun BrowserTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    fun tone(light: Long, night: Long) = Color(if (dark) night else light)
    val paper = tone(0xFFF5F5F3, 0xFF0F0F0F)
    val ink = tone(0xFF141414, 0xFFF2F2EF)
    val onInk = tone(0xFFFFFFFF, 0xFF141414)
    val quiet = tone(0xFF525252, 0xFFB5B5B1)
    val sheet = tone(0xFFFFFFFF, 0xFF1C1C1B)
    MaterialTheme(
        colorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
            background = paper, onBackground = ink, surface = paper, onSurface = ink, onSurfaceVariant = quiet,
            primary = ink, onPrimary = onInk, secondary = ink, onSecondary = onInk, surfaceVariant = sheet,
            surfaceContainer = sheet, outline = tone(0xFF767676, 0xFF8C8C88), outlineVariant = tone(0xFFE3E3E0, 0xFF333331),
        ),
        typography = Typography(
            headlineLarge = TextStyle(fontFamily = sans, fontSize = 32.sp, fontWeight = FontWeight.Bold),
            titleLarge = TextStyle(fontFamily = sans, fontSize = 22.sp, fontWeight = FontWeight.Bold),
            bodyLarge = TextStyle(fontFamily = sans, fontSize = 17.sp, lineHeight = 24.sp),
            labelLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, fontWeight = FontWeight.Bold),
        ),
    ) {
        Surface(Modifier.fillMaxSize()) { Box(Modifier.safeDrawingPadding().imePadding()) { content() } }
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

@Composable
fun SpreadPage(top: @Composable ColumnScope.() -> Unit, middle: @Composable ColumnScope.() -> Unit,
               bottom: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        for (section in listOf(top, middle, bottom)) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = section)
        }
    }
}

@Composable
fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)

@Composable
fun Section(text: String) = Text(text, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)

@Composable
fun Primary(text: String, enabled: Boolean = true, click: () -> Unit) {
    Button(click, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled) { Text(text) }
}

@Composable
fun Secondary(text: String, click: () -> Unit) {
    OutlinedButton(click, Modifier.fillMaxWidth().heightIn(min = 52.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant)) { Text(text) }
}

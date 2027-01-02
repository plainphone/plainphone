// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import java.io.File
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.HomeScreen
import org.plainphone.solo.pause.Pause
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.time.*
import org.plainphone.solo.ui.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Test @Config(qualifiers = "en-w393dp-h852dp-xhdpi")
    fun english() = capture("en", "On")

    @Test @Config(qualifiers = "da-rDK-w393dp-h852dp-xhdpi")
    fun danish() = capture("da", "Til")

    private fun capture(lang: String, on: String) {
        val now = LocalDateTime.of(2026, 11, 17, 7, 45)
        val day = now.toLocalDate()
        val rules = Rules(true, setOf("news"), setup = true)
        val apps = listOf(App("maps", "Maps"), App("notes", "Notes"), App("music", "Music"))
        val report = Report(day, (0L..6).associate { day.minusDays(it) to Day(32 + it * 9, 8 + it.toInt()) },
            listOf("Maps" to 18L, "Notes" to 14L))
        var screen by mutableStateOf("setup")
        var dark by mutableStateOf(false)
        var scale by mutableFloatStateOf(1f)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                SoloTheme(dark) {
                    when (screen) {
                        "setup" -> SettingsScreen(0)
                        "main" -> Page { Dashboard(rules, true, true, false, {}, {}, {}, report.days[report.today]) }
                        "pause" -> Pause("News", rules, 3, true, {}) {}
                        "limit" -> Pause("News", rules, 3, true, {}, limit = 30) {}
                        "limits" -> Page {
                            PageTitle(stringResource(R.string.time_limits)) {}
                            LimitPicker(apps, rules.copy(limits = mapOf("maps" to 30)), {})
                        }
                        "time" -> Page {
                            PageTitle(stringResource(R.string.time)) {}
                            TimeScreen(report)
                        }
                        "home" -> HomeScreen(apps, apps.map { it.pkg }, now,
                            pluralStringResource(R.plurals.summary_today, 8, 32, 8), {}, {})
                    }
                }
            }
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        for (theme in listOf("light", "dark", "large")) {
            for (name in listOf("setup", "main", "pause", "limit", "limits", "time", "home")) {
                compose.runOnIdle {
                    dark = theme == "dark"
                    scale = if (theme == "large") 2f else 1f
                    screen = name
                }
                if (name == "setup") {
                    compose.waitUntil(15000) {
                        compose.onAllNodes(hasText(if (lang == "da") "Fortsæt" else "Continue") and isEnabled())
                            .fetchSemanticsNodes().isNotEmpty()
                    }
                }
                compose.waitForIdle()
                if (name == "main") compose.onNodeWithText(on).assertIsDisplayed()
                val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
                File(dir, "$name-$lang-$theme.png").outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
    }
}
